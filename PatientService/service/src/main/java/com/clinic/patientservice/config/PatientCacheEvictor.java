package com.clinic.patientservice.config;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Evicts {@link CacheConfig#PATIENTS_CACHE} entries only once the surrounding
 * transaction has committed.
 *
 * <p>{@code @CacheEvict} fires when the annotated method returns, which is still inside
 * the transaction — the transaction advice is the outer proxy. A concurrent get-by-id
 * landing between that eviction and the commit misses the cache, reads the pre-commit
 * row, and re-populates the entry with stale data that then survives the full TTL.
 * Deferring the eviction to {@code afterCommit} closes the window: the new state is
 * always visible in the database before the cached copy disappears.
 *
 * <p>With no transaction in progress the eviction happens immediately, so non-transactional
 * callers keep the previous behaviour. Eviction is deliberately skipped on rollback —
 * nothing changed, so the cached value is still correct.
 */
@Component
@RequiredArgsConstructor
public class PatientCacheEvictor {

    private final CacheManager cacheManager;

    public void evictAfterCommit(Long patientId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(patientId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(patientId);
            }
        });
    }

    private void evict(Long patientId) {
        Cache cache = cacheManager.getCache(CacheConfig.PATIENTS_CACHE);
        if (cache != null) {
            cache.evict(patientId);
        }
    }
}
