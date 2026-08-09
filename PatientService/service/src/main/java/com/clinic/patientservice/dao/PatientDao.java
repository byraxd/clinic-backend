package com.clinic.patientservice.dao;

import com.clinic.patientservice.entity.Patient;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PatientDao {

    /**
     * Inserts the patient and returns the stored row (id and timestamps filled by the DB).
     *
     * @throws org.springframework.dao.DuplicateKeyException on unique-email violation
     */
    Patient create(Patient patient);

    Optional<Patient> findById(Long id);

    /**
     * One page of patients matching the filters, ordered by id.
     * Shares its WHERE builder with {@link #count(String, String)}.
     *
     * <p>{@code offset} is a long: {@code page * size} exceeds int range for high page
     * numbers, and an int offset would wrap to a negative or wrong value.
     */
    List<Patient> findPage(String name, String email, int limit, long offset);

    /**
     * Total number of patients matching the same filters as {@link #findPage}.
     */
    long count(String name, String email);

    /**
     * Full update; returns the fresh row, empty if the id does not exist.
     *
     * @throws org.springframework.dao.DuplicateKeyException on unique-email violation
     */
    Optional<Patient> update(Patient patient);

    /**
     * @return true if a row was deleted
     */
    boolean delete(Long id);

    /**
     * Sets {@code last_visit_date} to the greatest of the current and given value
     * (out-of-order events can never move the date backwards).
     *
     * @return number of updated rows (0 if the patient does not exist)
     */
    int updateLastVisitDate(Long patientId, LocalDate visitDate);
}
