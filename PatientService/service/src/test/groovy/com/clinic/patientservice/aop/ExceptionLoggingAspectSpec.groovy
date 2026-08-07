package com.clinic.patientservice.aop

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.Signature
import org.slf4j.LoggerFactory
import spock.lang.Specification

class ExceptionLoggingAspectSpec extends Specification {

    ExceptionLoggingAspect aspect = new ExceptionLoggingAspect()

    Logger aspectLogger = (Logger) LoggerFactory.getLogger(ExceptionLoggingAspect)
    ListAppender<ILoggingEvent> appender = new ListAppender<>()

    def setup() {
        appender.start()
        aspectLogger.addAppender(appender)
    }

    def cleanup() {
        aspectLogger.detachAppender(appender)
    }

    def "logs method, args summary and exception class and message at WARN"() {
        when:
        aspect.logServiceException(
                joinPointFor("PatientServiceImpl.getById(..)", [99L] as Object[]),
                new IllegalStateException("boom"))

        then:
        def event = appender.list.find { it.level == Level.WARN }
        event.formattedMessage.contains("PatientServiceImpl.getById(..)")
        event.formattedMessage.contains("IllegalStateException")
        event.formattedMessage.contains("boom")
        event.formattedMessage.contains("[99]")
    }

    def "long arguments are truncated and nulls rendered safely"() {
        when:
        aspect.logServiceException(
                joinPointFor("PatientServiceImpl.create(..)", ["x" * 200, null] as Object[]),
                new RuntimeException("fail"))

        then:
        def message = appender.list.first().formattedMessage
        message.contains("...")
        message.contains("null")
        !message.contains("x" * 200)
    }

    private JoinPoint joinPointFor(String shortName, Object[] args) {
        Signature signature = Mock(Signature) { toShortString() >> shortName }
        return Mock(JoinPoint) {
            getSignature() >> signature
            getArgs() >> args
        }
    }
}
