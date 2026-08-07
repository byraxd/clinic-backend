package com.clinic.doctorservice.aop

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.clinic.doctorservice.dao.DoctorDao
import com.clinic.doctorservice.mapper.DoctorMapperImpl
import com.clinic.doctorservice.service.impl.DoctorServiceImpl
import org.aspectj.lang.ProceedingJoinPoint
import org.aspectj.lang.Signature
import org.slf4j.LoggerFactory
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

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
        def joinPoint = joinPointFor("DoctorService.getById(..)") { "result" }

        when:
        def first = aspect.time(joinPoint)
        def second = aspect.time(joinPoint)

        then:
        first == "result"
        second == "result"
        with(registry.snapshot().find { it.method() == "DoctorService.getById(..)" }) {
            count() == 2
            maxMs() >= 0
        }
    }

    def "a call above the slow threshold logs a WARN"() {
        given: "threshold 0 so every call counts as slow"
        slowCallThresholdMs(0)
        def joinPoint = joinPointFor("DoctorDao.findPage(..)") { "ok" }

        when:
        aspect.time(joinPoint)

        then:
        def warn = appender.list.find { it.level == Level.WARN }
        warn != null
        warn.formattedMessage.contains("Slow call")
        warn.formattedMessage.contains("DoctorDao.findPage(..)")
    }

    def "a fast call logs at DEBUG, not WARN"() {
        given:
        def joinPoint = joinPointFor("DoctorDao.findById(..)") { "ok" }

        when:
        aspect.time(joinPoint)

        then:
        appender.list.every { it.level != Level.WARN }
        appender.list.any { it.level == Level.DEBUG }
    }

    def "a failing invocation is still timed and the exception propagates"() {
        given:
        def joinPoint = joinPointFor("DoctorService.delete(..)") { throw new IllegalStateException("boom") }

        when:
        aspect.time(joinPoint)

        then:
        thrown(IllegalStateException)
        registry.snapshot().find { it.method() == "DoctorService.delete(..)" }.count() == 1
    }

    def "service-impl methods are matched by the timing pointcut"() {
        given: "the real aspect woven around the real service impl via the declared pointcuts"
        def doctorDao = Stub(DoctorDao) { delete(7L) >> true }
        def service = new DoctorServiceImpl(doctorDao, new DoctorMapperImpl())
        def proxyFactory = new AspectJProxyFactory(service)
        proxyFactory.proxyTargetClass = true
        proxyFactory.addAspect(aspect)
        DoctorServiceImpl proxy = proxyFactory.getProxy()

        when:
        proxy.delete(7L)

        then:
        registry.snapshot().any { it.method().contains("DoctorServiceImpl.delete") }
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
