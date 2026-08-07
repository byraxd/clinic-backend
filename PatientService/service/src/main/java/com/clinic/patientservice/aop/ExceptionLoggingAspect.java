package com.clinic.patientservice.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Logs every exception escaping the service boundary: method, short args summary,
 * exception class and message. Keeps business classes free of catch-and-log noise.
 */
@Slf4j
@Aspect
@Component
public class ExceptionLoggingAspect {

    private static final int MAX_ARG_LENGTH = 60;

    @AfterThrowing(pointcut = "execution(* com.clinic.patientservice.service.impl..*(..))", throwing = "ex")
    public void logServiceException(JoinPoint joinPoint, Throwable ex) {
        log.warn("{} threw {}: {} (args: {})",
                joinPoint.getSignature().toShortString(),
                ex.getClass().getSimpleName(),
                ex.getMessage(),
                summarizeArgs(joinPoint.getArgs()));
    }

    private static String summarizeArgs(Object[] args) {
        return Arrays.stream(args)
                .map(ExceptionLoggingAspect::summarize)
                .collect(Collectors.joining(", ", "[", "]"));
    }

    private static String summarize(Object arg) {
        if (arg == null) {
            return "null";
        }
        String text = String.valueOf(arg);
        return text.length() <= MAX_ARG_LENGTH ? text : text.substring(0, MAX_ARG_LENGTH) + "...";
    }
}
