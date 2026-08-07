package com.clinic.visittracker.aop

import spock.lang.Specification

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

class PerformanceStatsRegistrySpec extends Specification {

    def registry = new PerformanceStatsRegistry()

    def 'stats accumulate count, total, avg and max across calls'() {
        when:
        registry.record('VisitServiceImpl.createVisit', 10)
        registry.record('VisitServiceImpl.createVisit', 30)
        registry.record('VisitServiceImpl.createVisit', 20)
        registry.record('VisitDaoJdbc.findById', 5)

        then:
        def stats = registry.snapshot()
        stats.size() == 2

        and:
        def create = stats.find { it.method() == 'VisitServiceImpl.createVisit' }
        create.count() == 3
        create.totalMs() == 60
        create.avgMs() == 20.0d
        create.maxMs() == 30

        and:
        def find = stats.find { it.method() == 'VisitDaoJdbc.findById' }
        find.count() == 1
        find.totalMs() == 5
        find.maxMs() == 5
    }

    def 'concurrent recording from many threads loses no samples'() {
        given:
        int threads = 10
        int perThread = 200
        def start = new CountDownLatch(1)

        when:
        def executor = Executors.newFixedThreadPool(threads)
        try {
            def futures = (1..threads).collect {
                executor.submit {
                    start.await()
                    perThread.times { registry.record('hot.method', 7) }
                }
            }
            start.countDown()
            futures*.get()
        } finally {
            executor.shutdown()
        }

        then:
        def stats = registry.snapshot().find { it.method() == 'hot.method' }
        stats.count() == threads * perThread
        stats.totalMs() == 7L * threads * perThread
        stats.maxMs() == 7
    }

    def 'reset clears all accumulated stats'() {
        given:
        registry.record('a.b', 1)
        registry.record('c.d', 2)

        when:
        registry.reset()

        then:
        registry.snapshot().isEmpty()
    }
}
