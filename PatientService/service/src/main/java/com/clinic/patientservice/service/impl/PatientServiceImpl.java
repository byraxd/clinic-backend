package com.clinic.patientservice.service.impl;

import com.clinic.patientservice.config.CacheConfig;
import com.clinic.patientservice.config.PatientCacheEvictor;
import com.clinic.patientservice.dao.PatientDao;
import com.clinic.patientservice.dao.ProcessedEventDao;
import com.clinic.patientservice.entity.Patient;
import com.clinic.patientservice.exception.EmailConflictException;
import com.clinic.patientservice.exception.PatientNotFoundException;
import com.clinic.patientservice.mapper.PatientMapper;
import com.clinic.patientservice.service.PatientService;
import com.clinic.patientservice.service.dto.PatientDto;
import com.clinic.patientservice.service.dto.PatientPage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PatientServiceImpl implements PatientService {

    private final PatientDao patientDao;
    private final ProcessedEventDao processedEventDao;
    private final PatientMapper patientMapper;
    private final PatientCacheEvictor patientCacheEvictor;

    @Override
    public PatientDto create(PatientDto patient) {
        try {
            Patient created = patientDao.create(patientMapper.toEntity(patient));
            log.info("Created patient {}", created.getId());
            return patientMapper.toDto(created);
        } catch (DuplicateKeyException ex) {
            throw new EmailConflictException(patient.email());
        }
    }

    @Override
    @Cacheable(cacheNames = CacheConfig.PATIENTS_CACHE, key = "#id")
    public PatientDto getById(Long id) {
        return patientDao.findById(id)
                .map(patientMapper::toDto)
                .orElseThrow(() -> new PatientNotFoundException(id));
    }

    @Override
    public PatientPage getPatients(int page, int size, String name, String email) {
        long total = patientDao.count(name, email);
        List<PatientDto> content = total == 0
                ? List.of()
                // (long) cast before the multiply: page is only bounded by @Min(0), so an int
                // product wraps past ~21.5M pages and yields a negative or wrong offset
                : patientDao.findPage(name, email, size, (long) page * size).stream()
                        .map(patientMapper::toDto)
                        .toList();
        return new PatientPage(content, page, size, total);
    }

    @Override
    @CacheEvict(cacheNames = CacheConfig.PATIENTS_CACHE, key = "#id")
    public PatientDto update(Long id, PatientDto patient) {
        Patient entity = patientMapper.toEntity(patient);
        entity.setId(id);
        try {
            return patientDao.update(entity)
                    .map(patientMapper::toDto)
                    .orElseThrow(() -> new PatientNotFoundException(id));
        } catch (DuplicateKeyException ex) {
            throw new EmailConflictException(patient.email());
        }
    }

    @Override
    @CacheEvict(cacheNames = CacheConfig.PATIENTS_CACHE, key = "#id")
    public void delete(Long id) {
        if (!patientDao.delete(id)) {
            throw new PatientNotFoundException(id);
        }
        log.info("Deleted patient {}", id);
    }

    /**
     * Idempotency: the processed-event insert and the last_visit_date update share one
     * transaction. A redelivered eventId fails to claim the processed_event row and is
     * skipped; a failure after claiming rolls both back, so a later redelivery retries cleanly.
     *
     * <p>The cache eviction is deferred to after the commit rather than declared with
     * {@code @CacheEvict}: the annotation fires inside the transaction, letting a concurrent
     * read re-cache the pre-commit row for the full TTL (see {@link PatientCacheEvictor}).
     */
    @Override
    @Transactional
    public void applyVisitCompleted(UUID eventId, Long patientId, Instant completedAt) {
        if (!processedEventDao.markProcessed(eventId)) {
            log.info("Duplicate visit.completed event {} ignored", eventId);
            return;
        }
        LocalDate visitDate = completedAt.atZone(ZoneOffset.UTC).toLocalDate();
        if (patientDao.updateLastVisitDate(patientId, visitDate) == 0) {
            throw new PatientNotFoundException(patientId);
        }
        patientCacheEvictor.evictAfterCommit(patientId);
        log.info("Applied visit.completed event {}: patient {} last_visit_date -> {}",
                eventId, patientId, visitDate);
    }
}
