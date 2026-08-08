package com.clinic.visittracker.client;

import com.clinic.visittracker.client.dto.PatientResponse;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Resilience wrapper around the raw Feign client (instance name {@code patientService}:
 * retry → circuit breaker → time limiter). Kept as a separate bean so the
 * annotations are applied through the AOP proxy (no self-invocation).
 *
 * <p>A 404 is a legitimate business answer, so it is mapped to {@code Optional.empty()}
 * inside the call and never counted as a failure by the breaker or retried.
 *
 * <p>The blocking Feign call runs on {@link PatientClientExecutor}, never on the
 * ForkJoin common pool: {@code cancel-running-future} cannot free a thread that is
 * already blocked in the call, so the pool must be one this integration owns alone.
 */
@Component
@RequiredArgsConstructor
public class ResilientPatientClient {

    public static final String RESILIENCE_INSTANCE = "patientService";

    private final PatientClient patientClient;
    private final PatientClientExecutor patientClientExecutor;

    @Retry(name = RESILIENCE_INSTANCE)
    @CircuitBreaker(name = RESILIENCE_INSTANCE)
    @TimeLimiter(name = RESILIENCE_INSTANCE)
    public CompletableFuture<Optional<PatientResponse>> findPatient(long patientId) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return Optional.of(patientClient.getPatient(patientId));
            } catch (FeignException.NotFound e) {
                return Optional.empty();
            }
        }, patientClientExecutor.executor());
    }
}
