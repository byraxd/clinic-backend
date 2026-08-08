package com.clinic.visittracker.client

import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Guards the isolation properties of the pool: bounded, named, daemon, and fail-fast
 * on saturation instead of queueing past the 2s time limiter.
 */
class PatientClientExecutorSpec extends Specification {

    PatientClientExecutor patientClientExecutor

    def cleanup() {
        patientClientExecutor?.destroy()
    }

    def 'runs tasks on bounded daemon threads of its own, not on the ForkJoin common pool'() {
        given:
        patientClientExecutor = new PatientClientExecutor(2, 4)

        when:
        def thread = new java.util.concurrent.CompletableFuture<Thread>()
        patientClientExecutor.executor().execute { thread.complete(Thread.currentThread()) }
        def worker = thread.get(5, TimeUnit.SECONDS)

        then: 'a dedicated, recognisable pool'
        worker.name.startsWith('patient-client-')
        worker.daemon
        !worker.name.contains('ForkJoinPool.commonPool')

        and: 'bounds come from configuration'
        def pool = patientClientExecutor.executor() as ThreadPoolExecutor
        pool.corePoolSize == 2
        pool.maximumPoolSize == 2
        pool.queue.remainingCapacity() == 4
    }

    def 'rejects instead of queueing without limit once pool and queue are full'() {
        given: 'a pool that can hold exactly 1 running + 1 queued task'
        patientClientExecutor = new PatientClientExecutor(1, 1)
        def block = new CountDownLatch(1)
        def started = new CountDownLatch(1)

        when: 'both slots are occupied by tasks that never finish on their own'
        patientClientExecutor.executor().execute { started.countDown(); block.await() }
        started.await(5, TimeUnit.SECONDS)
        patientClientExecutor.executor().execute { block.await() }

        and: 'one more arrives'
        patientClientExecutor.executor().execute { block.await() }

        then: 'it fails fast — PatientGatewayImpl maps this to a 503'
        thrown(RejectedExecutionException)

        cleanup:
        block.countDown()
    }

    def 'shuts the pool down when the context closes'() {
        given:
        patientClientExecutor = new PatientClientExecutor(1, 1)

        when:
        patientClientExecutor.destroy()

        then:
        (patientClientExecutor.executor() as ThreadPoolExecutor).isTerminated()
    }
}
