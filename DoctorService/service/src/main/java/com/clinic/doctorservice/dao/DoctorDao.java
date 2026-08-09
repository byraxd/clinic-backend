package com.clinic.doctorservice.dao;

import com.clinic.doctorservice.entity.Doctor;

import java.util.List;
import java.util.Optional;

public interface DoctorDao {

    /**
     * Inserts the doctor and returns the stored row (id and timestamps filled by the DB).
     *
     * @throws org.springframework.dao.DuplicateKeyException on unique-email violation
     */
    Doctor create(Doctor doctor);

    Optional<Doctor> findById(Long id);

    /**
     * One page of doctors matching the filters, ordered by id.
     * Shares its WHERE builder with {@link #count(String, String)}.
     *
     * <p>{@code offset} is a long: {@code page * size} exceeds int range for high page
     * numbers, and an int offset would wrap to a negative or wrong value.
     */
    List<Doctor> findPage(String name, String specialization, int limit, long offset);

    /**
     * Total number of doctors matching the same filters as {@link #findPage}.
     */
    long count(String name, String specialization);

    /**
     * Full update; returns the fresh row, empty if the id does not exist.
     *
     * @throws org.springframework.dao.DuplicateKeyException on unique-email violation
     */
    Optional<Doctor> update(Doctor doctor);

    /**
     * @return true if a row was deleted
     */
    boolean delete(Long id);
}
