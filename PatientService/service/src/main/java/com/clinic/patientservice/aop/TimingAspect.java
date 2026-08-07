package com.clinic.patientservice.aop;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Times every controller, service-impl, DAO and messaging-listener invocation: DEBUG per call, WARN above the
 * configurable slow-call threshold, and feeds the in-memory {@link MethodStatsRegistry}
 * exposed at /api/v1/performance. The performance endpoint's own beans are excluded so
 * reading the stats does not pollute them.
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class TimingAspect {

    private final MethodStatsRegistry statsRegistry;

    @Value("${app.aop.slow-call-threshold-ms:500}")
    private long slowCallThresholdMs;

    @Pointcut("execution(* com.clinic.patientservice.controller..*(..))"
            + " || execution(* com.clinic.patientservice.service.impl..*(..))"
            + " || execution(* com.clinic.patientservice.dao.jdbc..*(..))"
            + " || execution(* com.clinic.patientservice.messaging..*(..))")
    void timedLayers() {
    }

    @Pointcut("within(com.clinic.patientservice.controller.PerformanceController)"
            + " || within(com.clinic.patientservice.service.impl.PerformanceStatsServiceImpl)")
    void performanceEndpoint() {
    }

    @Around("timedLayers() && !performanceEndpoint()")
    public Object time(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.nanoTime();
        try {
            return joinPoint.proceed();
        } finally {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            String method = joinPoint.getSignature().toShortString();
            statsRegistry.record(method, elapsedMs);
            if (elapsedMs >= slowCallThresholdMs) {
                log.warn("Slow call: {} took {} ms (threshold {} ms)", method, elapsedMs, slowCallThresholdMs);
            } else {
                log.debug("{} took {} ms", method, elapsedMs);
            }
        }
    }
}
