package com.clinic.doctorservice.service;

import com.clinic.doctorservice.service.dto.DoctorDto;
import com.clinic.doctorservice.service.dto.DoctorPage;

public interface DoctorService {

    /**
     * Creates a doctor.
     *
     * @throws com.clinic.doctorservice.exception.EmailConflictException if the email is taken
     */
    DoctorDto create(DoctorDto doctor);

    /**
     * Returns the doctor by id (cache-aside via Redis).
     *
     * @throws com.clinic.doctorservice.exception.DoctorNotFoundException if missing
     */
    DoctorDto getById(Long id);

    /**
     * Paginated listing with optional name-substring and exact-specialization filters.
     */
    DoctorPage getDoctors(int page, int size, String name, String specialization);

    /**
     * Full update of a doctor; evicts the cache entry.
     */
    DoctorDto update(Long id, DoctorDto doctor);

    /**
     * Deletes the doctor; evicts the cache entry.
     */
    void delete(Long id);
}
