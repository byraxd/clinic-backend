package com.clinic.visittracker.aop

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.Signature
import org.slf4j.LoggerFactory
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

class TimingAspectSpec extends Specification {

    def registry = new PerformanceStatsRegistry()
    def aspect = new TimingAspect(registry)

    ListAppender<ILoggingEvent> logAppender = new ListAppender<>()

    def setup() {
        def logger = (Logger) LoggerFactory.getLogger(TimingAspect)
        logger.level = Level.DEBUG
        logAppender.start()
        logger.addAppender(logAppender)
    }

    def cleanup() {
        ((Logger) LoggerFactory.getLogger(TimingAspect)).detachAppender(logAppender)
    }

    def 'records each invocation into the registry and returns the target result'() {
        given:
        ReflectionTestUtils.setField(aspect, 'slowCallThresholdMs', 10_000L)
        def joinPoint = joinPointFor('VisitServiceImpl', 'getVisit')
        joinPoint.proceed() >> 'result'

        when:
        def first = aspect.time(joinPoint)
        def second = aspect.time(joinPoint)

        then:
        first == 'result'
        second == 'result'
        registry.snapshot().find { it.method() == 'VisitServiceImpl.getVisit' }.count() == 2

        and: 'fast calls log at DEBUG, not WARN'
        logAppender.list.every { it.level == Level.DEBUG }
    }

    def 'logs a WARN when a call exceeds the slow-call threshold'() {
        given: 'a zero threshold so every call counts as slow'
        ReflectionTestUtils.setField(aspect, 'slowCallThresholdMs', 0L)
        def joinPoint = joinPointFor('VisitDaoJdbc', 'findPage')
        joinPoint.proceed() >> []

        when:
        aspect.time(joinPoint)

        then:
        def warns = logAppender.list.findAll { it.level == Level.WARN }
        warns.size() == 1
        warns[0].formattedMessage.contains('Slow call: VisitDaoJdbc.findPage')
    }

    def 'still records timing when the target throws'() {
        given:
        ReflectionTestUtils.setField(aspect, 'slowCallThresholdMs', 10_000L)
        def joinPoint = joinPointFor('VisitServiceImpl', 'updateStatus')
        joinPoint.proceed() >> { throw new IllegalStateException('boom') }

        when:
        aspect.time(joinPoint)

        then:
        thrown(IllegalStateException)
        registry.snapshot().find { it.method() == 'VisitServiceImpl.updateStatus' }.count() == 1
    }

    private ProceedingJoinPoint joinPointFor(String type, String method) {
        def signature = Stub(Signature) {
            getDeclaringTypeName() >> "com.clinic.visittracker.$type"
            getName() >> method
        }
        def joinPoint = Mock(ProceedingJoinPoint)
        joinPoint.getSignature() >> signature
        return joinPoint
    }
}
