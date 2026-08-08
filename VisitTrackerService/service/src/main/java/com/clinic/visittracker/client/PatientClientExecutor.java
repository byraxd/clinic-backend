package com.clinic.visittracker.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded pool that owns every blocking call to PatientService, so a slowdown there
 * cannot spill over into unrelated work in this JVM.
 *
 * <p>Deliberately <em>not</em> exposed as an {@link Executor} bean: Spring Boot's
 * {@code applicationTaskExecutor} auto-configuration backs off on any user-declared
 * {@code Executor}, which would silently hand this pool to {@code @Async} / MVC async
 * later on — the very coupling this class exists to remove. Callers take the component
 * and ask for {@link #executor()}.
 *
 * <p>Saturation is a fail-fast: the queue is bounded and rejection raises
 * {@link RejectedExecutionException}, which the resilience annotations count as a
 * failure and {@code PatientGatewayImpl} turns into a 503. Queueing longer than the
 * 2s time limiter would only produce timeouts, so the queue is kept short.
 */
@Slf4j
@Component
public class PatientClientExecutor implements DisposableBean {

    private static final String THREAD_NAME_PREFIX = "patient-client-";
    private static final long KEEP_ALIVE_SECONDS = 60L;
    private static final long SHUTDOWN_TIMEOUT_SECONDS = 5L;

    private final ThreadPoolExecutor delegate;

    public PatientClientExecutor(
            @Value("${clients.patient-service.executor.pool-size:16}") int poolSize,
            @Value("${clients.patient-service.executor.queue-capacity:32}") int queueCapacity) {
        this.delegate = new ThreadPoolExecutor(
                poolSize, poolSize,
                KEEP_ALIVE_SECONDS, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                new PrefixedThreadFactory(),
                new ThreadPoolExecutor.AbortPolicy());
        this.delegate.allowCoreThreadTimeOut(true);
        log.info("Patient client executor started with pool size {} and queue capacity {}",
                poolSize, queueCapacity);
    }

    public Executor executor() {
        return delegate;
    }

    @Override
    public void destroy() throws InterruptedException {
        delegate.shutdown();
        if (!delegate.awaitTermination(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            delegate.shutdownNow();
        }
    }

    private static final class PrefixedThreadFactory implements ThreadFactory {

        private final AtomicInteger counter = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, THREAD_NAME_PREFIX + counter.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}
