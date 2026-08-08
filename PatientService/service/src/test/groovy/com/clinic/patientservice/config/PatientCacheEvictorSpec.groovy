package com.clinic.patientservice.config

import org.springframework.cache.Cache
import org.springframework.cache.CacheManager
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import spock.lang.Specification

class PatientCacheEvictorSpec extends Specification {

    Cache cache = Mock()
    CacheManager cacheManager = Mock()

    PatientCacheEvictor evictor = new PatientCacheEvictor(cacheManager)

    def cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization()
        }
    }

    def "evicts immediately when no transaction is active"() {
        when:
        evictor.evictAfterCommit(7L)

        then:
        1 * cacheManager.getCache(CacheConfig.PATIENTS_CACHE) >> cache
        1 * cache.evict(7L)
    }

    def "inside a transaction the eviction is registered, not performed"() {
        given:
        TransactionSynchronizationManager.initSynchronization()

        when:
        evictor.evictAfterCommit(7L)

        then: "nothing is evicted while the transaction is still open"
        0 * cache.evict(_)
        TransactionSynchronizationManager.synchronizations.size() == 1

        when: "the transaction commits"
        TransactionSynchronizationManager.synchronizations*.afterCommit()

        then:
        1 * cacheManager.getCache(CacheConfig.PATIENTS_CACHE) >> cache
        1 * cache.evict(7L)
    }

    def "a rolled back transaction never evicts: the cached value is still correct"() {
        given:
        TransactionSynchronizationManager.initSynchronization()

        when:
        evictor.evictAfterCommit(7L)
        TransactionSynchronizationManager.synchronizations*.afterCompletion(
                TransactionSynchronization.STATUS_ROLLED_BACK)

        then:
        0 * cache.evict(_)
    }

    def "an undefined cache is tolerated rather than failing the caller"() {
        given:
        cacheManager.getCache(CacheConfig.PATIENTS_CACHE) >> null

        when:
        evictor.evictAfterCommit(7L)

        then:
        noExceptionThrown()
    }
}
