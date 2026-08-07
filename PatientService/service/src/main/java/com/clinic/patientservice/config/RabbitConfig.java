package com.clinic.patientservice.config;

import com.clinic.patientservice.messaging.MessagingConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validator;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.RabbitListenerConfigurer;
import org.springframework.amqp.rabbit.config.ContainerCustomizer;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.ConditionalRejectingErrorHandler;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.interceptor.RetryOperationsInterceptor;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.util.ErrorHandler;
import org.springframework.validation.beanvalidation.SpringValidatorAdapter;

import java.util.List;

/**
 * Consumer side of the visit.events topology (CONTRACTS.md). All declarations are
 * idempotent — RabbitAdmin re-declares them on startup.
 *
 * <p>Error handling policy (CONTRACTS.md): fatal errors (JSON conversion, payload
 * validation, IllegalArgumentException) are never retried — the retry policy classifies
 * them non-retryable, so the recoverer republishes them to the DLX immediately. Transient
 * errors are retried 3 times with exponential backoff (500ms, x2, capped at 5s) and only
 * then republished. The RepublishMessageRecoverer adds x-exception-message /
 * x-exception-stacktrace headers on both paths.
 */
@Configuration
public class RabbitConfig {

    private static final int MAX_ATTEMPTS = 3;
    private static final long INITIAL_BACKOFF_MS = 500;
    private static final double BACKOFF_MULTIPLIER = 2.0;
    private static final long MAX_BACKOFF_MS = 5000;

    // --- topology ---

    @Bean
    public TopicExchange visitEventsExchange() {
        return new TopicExchange(MessagingConstants.VISIT_EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange deadLetterExchange() {
        return new TopicExchange(MessagingConstants.DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    public Queue visitCompletedQueue() {
        return QueueBuilder.durable(MessagingConstants.VISIT_COMPLETED_QUEUE)
                .deadLetterExchange(MessagingConstants.DEAD_LETTER_EXCHANGE)
                .build();
    }

    @Bean
    public Queue visitCompletedDlq() {
        return QueueBuilder.durable(MessagingConstants.DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding visitCompletedBinding() {
        return BindingBuilder.bind(visitCompletedQueue())
                .to(visitEventsExchange())
                .with(MessagingConstants.VISIT_COMPLETED_ROUTING_KEY);
    }

    @Bean
    public Binding deadLetterBinding() {
        // '#' also catches the RepublishMessageRecoverer's default 'error.'-prefixed routing key
        return BindingBuilder.bind(visitCompletedDlq())
                .to(deadLetterExchange())
                .with("#");
    }

    // --- conversion & validation ---

    @Bean
    public Jackson2JsonMessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        // Boot wires this converter into both RabbitTemplate and the listener container factory
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitListenerConfigurer rabbitListenerConfigurer(Validator validator) {
        // enables @Valid @Payload on @RabbitListener methods
        return registrar -> registrar.setValidator(new SpringValidatorAdapter(validator));
    }

    // --- error handling ---

    @Bean
    public RetryOperationsInterceptor visitEventRetryInterceptor(RabbitTemplate rabbitTemplate) {
        RetryTemplate retryTemplate = new RetryTemplate();
        retryTemplate.setRetryPolicy(new FatalSkippingRetryPolicy(MAX_ATTEMPTS));

        ExponentialBackOffPolicy backOff = new ExponentialBackOffPolicy();
        backOff.setInitialInterval(INITIAL_BACKOFF_MS);
        backOff.setMultiplier(BACKOFF_MULTIPLIER);
        backOff.setMaxInterval(MAX_BACKOFF_MS);
        retryTemplate.setBackOffPolicy(backOff);

        return RetryInterceptorBuilder.stateless()
                .retryOperations(retryTemplate)
                .recoverer(new RepublishMessageRecoverer(rabbitTemplate, MessagingConstants.DEAD_LETTER_EXCHANGE))
                .build();
    }

    @Bean
    public ContainerCustomizer<SimpleMessageListenerContainer> listenerContainerCustomizer(
            RetryOperationsInterceptor visitEventRetryInterceptor, ErrorHandler rabbitErrorHandler) {
        return container -> {
            container.setAdviceChain(visitEventRetryInterceptor);
            container.setErrorHandler(rabbitErrorHandler);
        };
    }

    @Bean
    public ErrorHandler rabbitErrorHandler() {
        return new ConditionalRejectingErrorHandler(new VisitEventFatalExceptionStrategy());
    }

    /**
     * Extends the default fatal set (conversion + validation exceptions) with
     * IllegalArgumentException: a message our own code deems structurally invalid must
     * never be requeued. Backstop for anything escaping the retry advice.
     */
    static class VisitEventFatalExceptionStrategy extends ConditionalRejectingErrorHandler.DefaultExceptionStrategy {

        @Override
        protected boolean isUserCauseFatal(Throwable cause) {
            return cause instanceof IllegalArgumentException;
        }
    }

    /**
     * Retry policy that never retries fatal failures. The container wraps everything in
     * ListenerExecutionFailedException, so the whole cause chain is inspected explicitly —
     * SimpleRetryPolicy's classifier-based cause traversal proved unreliable for the
     * "retry everything except these" shape (verified by test), hence this policy.
     */
    static class FatalSkippingRetryPolicy extends SimpleRetryPolicy {

        private static final List<Class<? extends Throwable>> FATAL_CAUSES = List.of(
                MessageConversionException.class,
                org.springframework.messaging.converter.MessageConversionException.class,
                MethodArgumentNotValidException.class,
                IllegalArgumentException.class);

        FatalSkippingRetryPolicy(int maxAttempts) {
            super(maxAttempts);
        }

        @Override
        public boolean canRetry(org.springframework.retry.RetryContext context) {
            return super.canRetry(context) && !hasFatalCause(context.getLastThrowable());
        }

        private static boolean hasFatalCause(Throwable throwable) {
            for (Throwable current = throwable; current != null;
                    current = current.getCause() == current ? null : current.getCause()) {
                for (Class<? extends Throwable> fatal : FATAL_CAUSES) {
                    if (fatal.isInstance(current)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }
}
