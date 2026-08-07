package com.clinic.patientservice.config

import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException
import org.springframework.amqp.support.converter.MessageConversionException
import org.springframework.retry.RetryContext
import spock.lang.Specification

class FatalSkippingRetryPolicySpec extends Specification {

    RabbitConfig.FatalSkippingRetryPolicy policy = new RabbitConfig.FatalSkippingRetryPolicy(3)

    def "fatal causes anywhere in the chain stop retrying immediately"() {
        given: "the container always wraps the real failure in ListenerExecutionFailedException"
        def context = contextAfterFailure(wrapped(cause))

        expect:
        !policy.canRetry(context)

        where:
        cause << [
                new MessageConversionException("bad json", new RuntimeException("parse")),
                new org.springframework.messaging.converter.MessageConversionException("bad payload"),
                new IllegalArgumentException("structurally invalid"),
        ]
    }

    def "transient failures are retried up to 3 attempts"() {
        given:
        def context = policy.open(null)

        expect: "before any failure"
        policy.canRetry(context)

        when: "three consecutive transient failures"
        3.times { policy.registerThrowable(context, wrapped(new IllegalStateException("db down"))) }

        then: "attempts are exhausted only after maxAttempts"
        !policy.canRetry(context)
    }

    def "a single transient failure is still retryable"() {
        expect:
        policy.canRetry(contextAfterFailure(wrapped(new IllegalStateException("db down"))))
    }

    private RetryContext contextAfterFailure(Throwable throwable) {
        def context = policy.open(null)
        policy.registerThrowable(context, throwable)
        return context
    }

    private static ListenerExecutionFailedException wrapped(Throwable cause) {
        new ListenerExecutionFailedException("listener failed", cause,
                new Message(new byte[0], new MessageProperties()))
    }
}
