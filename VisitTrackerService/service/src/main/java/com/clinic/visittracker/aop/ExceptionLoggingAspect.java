package com.clinic.visittracker.aop;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Logs every exception escaping the service boundary: method, short args summary,
 * exception class and message. Business classes stay free of logging boilerplate.
 */
@Slf4j
@Aspect
@Component
public class ExceptionLoggingAspect {

    private static final int MAX_ARG_LENGTH = 100;

    @AfterThrowing(pointcut = "execution(* com.clinic.visittracker.service.impl..*(..))", throwing = "exception")
    public void logServiceException(JoinPoint joinPoint, Throwable exception) {
        String typeName = joinPoint.getSignature().getDeclaringTypeName();
        String method = typeName.substring(typeName.lastIndexOf('.') + 1)
                + "." + joinPoint.getSignature().getName();
        log.warn("Exception in {}({}): {}: {}", method, summarizeArgs(joinPoint.getArgs()),
                exception.getClass().getSimpleName(), exception.getMessage());
    }

    private static String summarizeArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return "";
        }
        return Arrays.stream(args)
                .map(ExceptionLoggingAspect::summarize)
                .collect(Collectors.joining(", "));
    }

    private static String summarize(Object arg) {
        if (arg == null) {
            return "null";
        }
        String text = String.valueOf(arg);
        return text.length() <= MAX_ARG_LENGTH ? text : text.substring(0, MAX_ARG_LENGTH) + "...";
    }
}
