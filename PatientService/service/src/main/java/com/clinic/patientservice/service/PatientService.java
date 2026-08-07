package com.clinic.patientservice.service;

import com.clinic.patientservice.service.dto.PatientDto;
import com.clinic.patientservice.service.dto.PatientPage;

import java.time.Instant;
import java.util.UUID;

public interface PatientService {

    /**
     * Creates a patient.
     *
     * @throws com.clinic.patientservice.exception.EmailConflictException if the email is taken
     */
    PatientDto create(PatientDto patient);

    /**
     * Returns the patient by id (cache-aside via Redis).
     *
     * @throws com.clinic.patientservice.exception.PatientNotFoundException if missing
     */
    PatientDto getById(Long id);

    /**
     * Paginated listing with optional name-substring and exact-email filters.
     */
    PatientPage getPatients(int page, int size, String name, String email);

    /**
     * Full update of a patient; evicts the cache entry.
     */
    PatientDto update(Long id, PatientDto patient);

    /**
     * Deletes the patient; evicts the cache entry.
     */
    void delete(Long id);

    /**
     * Applies a {@code visit.completed} event: idempotent via the processed-event table
     * (keyed by {@code eventId}); updates {@code last_visit_date} at most once per event.
     */
    void applyVisitCompleted(UUID eventId, Long patientId, Instant completedAt);
}
