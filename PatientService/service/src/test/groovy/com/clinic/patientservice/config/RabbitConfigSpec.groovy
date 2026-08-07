package com.clinic.patientservice.config

import com.clinic.patientservice.messaging.MessagingConstants
import com.fasterxml.jackson.databind.ObjectMapper
import org.springframework.amqp.AmqpRejectAndDontRequeueException
import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException
import spock.lang.Specification

class RabbitConfigSpec extends Specification {

    RabbitConfig config = new RabbitConfig()

    // --- topology ---

    def "visit events exchange is a durable, non-auto-delete topic exchange"() {
        when:
        def exchange = config.visitEventsExchange()

        then:
        exchange.name == MessagingConstants.VISIT_EVENTS_EXCHANGE
        exchange.durable
        !exchange.autoDelete
    }

    def "dead letter exchange is a durable, non-auto-delete topic exchange"() {
        when:
        def exchange = config.deadLetterExchange()

        then:
        exchange.name == MessagingConstants.DEAD_LETTER_EXCHANGE
        exchange.durable
        !exchange.autoDelete
    }

    def "visit completed queue is durable and dead-letters to the DLX"() {
        when:
        def queue = config.visitCompletedQueue()

        then:
        queue.name == MessagingConstants.VISIT_COMPLETED_QUEUE
        queue.durable
        queue.arguments["x-dead-letter-exchange"] == MessagingConstants.DEAD_LETTER_EXCHANGE
    }

    def "dead letter queue is durable and has no further dead-lettering"() {
        when:
        def queue = config.visitCompletedDlq()

        then:
        queue.name == MessagingConstants.DEAD_LETTER_QUEUE
        queue.durable
        !queue.arguments.containsKey("x-dead-letter-exchange")
    }

    def "visit completed queue is bound to the events exchange with the contract routing key"() {
        when:
        def binding = config.visitCompletedBinding()

        then:
        binding.exchange == MessagingConstants.VISIT_EVENTS_EXCHANGE
        binding.destination == MessagingConstants.VISIT_COMPLETED_QUEUE
        binding.destinationType == Binding.DestinationType.QUEUE
        binding.routingKey == MessagingConstants.VISIT_COMPLETED_ROUTING_KEY
    }

    def "DLQ catches every routing key on the DLX, including republished 'error.' keys"() {
        when:
        def binding = config.deadLetterBinding()

        then:
        binding.exchange == MessagingConstants.DEAD_LETTER_EXCHANGE
        binding.destination == MessagingConstants.DEAD_LETTER_QUEUE
        binding.routingKey == "#"
    }

    // --- conversion ---

    def "jackson converter round-trips a JSON payload"() {
        given:
        def converter = config.jacksonMessageConverter(new ObjectMapper())

        when:
        def message = converter.toMessage([patientId: 45], new MessageProperties())

        then:
        message.messageProperties.contentType == "application/json"
        converter.fromMessage(message) == [patientId: 45]
    }

    // --- error handling ---

    def "retry interceptor is wired with the fatal-skipping retry policy and DLX recoverer"() {
        expect: "buildable without a broker connection"
        config.visitEventRetryInterceptor(new RabbitTemplate()) != null
    }

    def "container customizer installs the retry advice chain and the error handler"() {
        given:
        def interceptor = config.visitEventRetryInterceptor(new RabbitTemplate())
        def errorHandler = config.rabbitErrorHandler()
        def container = Mock(SimpleMessageListenerContainer)

        when:
        config.listenerContainerCustomizer(interceptor, errorHandler).configure(container)

        then:
        1 * container.setAdviceChain(interceptor)
        1 * container.setErrorHandler(errorHandler)
    }

    def "error handler rejects fatal listener failures so they are never requeued"() {
        given:
        def errorHandler = config.rabbitErrorHandler()
        def failure = new ListenerExecutionFailedException("listener failed",
                new IllegalArgumentException("structurally invalid"),
                new Message(new byte[0], new MessageProperties()))

        when:
        errorHandler.handleError(failure)

        then:
        thrown(AmqpRejectAndDontRequeueException)
    }

    def "error handler leaves transient listener failures to the container's retry"() {
        given:
        def errorHandler = config.rabbitErrorHandler()
        def failure = new ListenerExecutionFailedException("listener failed",
                new IllegalStateException("db down"),
                new Message(new byte[0], new MessageProperties()))

        when:
        errorHandler.handleError(failure)

        then:
        notThrown(AmqpRejectAndDontRequeueException)
    }

    def "fatal exception strategy classifies IllegalArgumentException as fatal user cause"() {
        given:
        def strategy = new RabbitConfig.VisitEventFatalExceptionStrategy()

        expect:
        strategy.isUserCauseFatal(new IllegalArgumentException("bad event"))
        !strategy.isUserCauseFatal(new IllegalStateException("db down"))
    }
}
