package com.clinic.visittracker.aop;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Times every controller / service-impl / DAO invocation: DEBUG per call, WARN above
 * the configurable slow-call threshold, and aggregates into {@link PerformanceStatsRegistry}.
 * The performance-monitoring classes themselves are excluded so reading or resetting
 * the stats does not pollute them.
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class TimingAspect {

    private final PerformanceStatsRegistry statsRegistry;

    @Value("${performance.slow-call-threshold-ms:500}")
    private long slowCallThresholdMs;

    @Pointcut("""
            (execution(* com.clinic.visittracker.controller..*(..))
             || execution(* com.clinic.visittracker.service.impl..*(..))
             || execution(* com.clinic.visittracker.dao.jdbc..*(..)))
            && !within(com.clinic.visittracker.controller.PerformanceController)
            && !within(com.clinic.visittracker.service.impl.PerformanceServiceImpl)
            """)
    public void timedLayers() {
    }

    @Around("timedLayers()")
    public Object time(ProceedingJoinPoint joinPoint) throws Throwable {
        long start = System.nanoTime();
        try {
            return joinPoint.proceed();
        } finally {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            String typeName = joinPoint.getSignature().getDeclaringTypeName();
            String method = typeName.substring(typeName.lastIndexOf('.') + 1)
                    + "." + joinPoint.getSignature().getName();
            statsRegistry.record(method, elapsedMs);
            if (elapsedMs >= slowCallThresholdMs) {
                log.warn("Slow call: {} took {} ms (threshold {} ms)", method, elapsedMs, slowCallThresholdMs);
            } else {
                log.debug("{} took {} ms", method, elapsedMs);
            }
        }
    }
}
