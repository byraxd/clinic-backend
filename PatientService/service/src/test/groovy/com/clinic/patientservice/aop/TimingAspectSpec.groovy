package com.clinic.patientservice.aop

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.clinic.patientservice.messaging.VisitCompletedEvent
import com.clinic.patientservice.messaging.VisitCompletedListener
import com.clinic.patientservice.service.PatientService
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.Signature
import org.slf4j.LoggerFactory
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

import java.time.Instant

class TimingAspectSpec extends Specification {

    MethodStatsRegistry registry = new MethodStatsRegistry()
    TimingAspect aspect = new TimingAspect(registry)

    Logger aspectLogger = (Logger) LoggerFactory.getLogger(TimingAspect)
    ListAppender<ILoggingEvent> appender = new ListAppender<>()

    def setup() {
        slowCallThresholdMs(500)
        appender.start()
        aspectLogger.addAppender(appender)
        aspectLogger.level = Level.DEBUG
    }

    def cleanup() {
        aspectLogger.detachAppender(appender)
    }

    def "each invocation feeds the stats registry and returns the target's result"() {
        given:
        def joinPoint = joinPointFor("PatientService.getById(..)") { "result" }

        when:
        def first = aspect.time(joinPoint)
        def second = aspect.time(joinPoint)

        then:
        first == "result"
        second == "result"
        with(registry.snapshot().find { it.method() == "PatientService.getById(..)" }) {
            count() == 2
            maxMs() >= 0
        }
    }

    def "a call above the slow threshold logs a WARN"() {
        given: "threshold 0 so every call counts as slow"
        slowCallThresholdMs(0)
        def joinPoint = joinPointFor("PatientDao.findPage(..)") { "ok" }

        when:
        aspect.time(joinPoint)

        then:
        def warn = appender.list.find { it.level == Level.WARN }
        warn != null
        warn.formattedMessage.contains("Slow call")
        warn.formattedMessage.contains("PatientDao.findPage(..)")
    }

    def "a fast call logs at DEBUG, not WARN"() {
        given:
        def joinPoint = joinPointFor("PatientDao.findById(..)") { "ok" }

        when:
        aspect.time(joinPoint)

        then:
        appender.list.every { it.level != Level.WARN }
        appender.list.any { it.level == Level.DEBUG }
    }

    def "a failing invocation is still timed and the exception propagates"() {
        given:
        def joinPoint = joinPointFor("PatientService.delete(..)") { throw new IllegalStateException("boom") }

        when:
        aspect.time(joinPoint)

        then:
        thrown(IllegalStateException)
        registry.snapshot().find { it.method() == "PatientService.delete(..)" }.count() == 1
    }

    def "messaging-package listener methods are matched by the timing pointcut"() {
        given: "the real aspect woven around the real listener via the declared pointcuts"
        def listener = new VisitCompletedListener(Stub(PatientService))
        def proxyFactory = new AspectJProxyFactory(listener)
        proxyFactory.addAspect(aspect)
        VisitCompletedListener proxy = proxyFactory.getProxy()

        when:
        proxy.onVisitCompleted(new VisitCompletedEvent(UUID.randomUUID(), 123L, 45L, Instant.now()))

        then:
        registry.snapshot().any { it.method().contains("VisitCompletedListener.onVisitCompleted") }
    }

    // --- fixtures ---

    private void slowCallThresholdMs(long threshold) {
        ReflectionTestUtils.setField(aspect, "slowCallThresholdMs", threshold)
    }

    private ProceedingJoinPoint joinPointFor(String shortName, Closure<?> body) {
        Signature signature = Mock(Signature) { toShortString() >> shortName }
        return Mock(ProceedingJoinPoint) {
            proceed() >> { body.call() }
            getSignature() >> signature
        }
    }
}
