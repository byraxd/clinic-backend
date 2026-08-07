package com.clinic.visittracker.aop

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.Level
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.aspectj.lang.JoinPoint
import org.aspectj.lang.Signature
import org.slf4j.LoggerFactory
import spock.lang.Specification

class ExceptionLoggingAspectSpec extends Specification {

    def aspect = new ExceptionLoggingAspect()

    ListAppender<ILoggingEvent> logAppender = new ListAppender<>()

    def setup() {
        logAppender.start()
        ((Logger) LoggerFactory.getLogger(ExceptionLoggingAspect)).addAppender(logAppender)
    }

    def cleanup() {
        ((Logger) LoggerFactory.getLogger(ExceptionLoggingAspect)).detachAppender(logAppender)
    }

    def 'logs method, args summary and exception class with message'() {
        given:
        def joinPoint = joinPointFor('VisitServiceImpl', 'updateStatus', [123L, 'COMPLETED'] as Object[])

        when:
        aspect.logServiceException(joinPoint, new IllegalStateException('boom'))

        then:
        def warns = logAppender.list.findAll { it.level == Level.WARN }
        warns.size() == 1
        with(warns[0].formattedMessage) {
            it.contains('VisitServiceImpl.updateStatus')
            it.contains('123, COMPLETED')
            it.contains('IllegalStateException')
            it.contains('boom')
        }
    }

    def 'truncates long arguments and renders nulls'() {
        given:
        def longArg = 'x' * 500
        def joinPoint = joinPointFor('VisitServiceImpl', 'createVisit', [longArg, null] as Object[])

        when:
        aspect.logServiceException(joinPoint, new RuntimeException('fail'))

        then:
        def message = logAppender.list[0].formattedMessage
        message.contains('x' * 100 + '...')
        !message.contains('x' * 101)
        message.contains('null')
    }

    private JoinPoint joinPointFor(String type, String method, Object[] args) {
        def signature = Stub(Signature) {
            getDeclaringTypeName() >> "com.clinic.visittracker.$type"
            getName() >> method
        }
        def joinPoint = Stub(JoinPoint) {
            getSignature() >> signature
            getArgs() >> args
        }
        return joinPoint
    }
}
