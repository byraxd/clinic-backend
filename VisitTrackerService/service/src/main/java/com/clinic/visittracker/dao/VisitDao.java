package com.clinic.visittracker.dao;

import com.clinic.visittracker.entity.Visit;
import com.clinic.visittracker.entity.VisitStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface VisitDao {

    Visit insert(Visit visit);

    Optional<Visit> findById(long id);

    /** Locks the visit row ({@code SELECT ... FOR UPDATE}); call inside a transaction. */
    Optional<Visit> findByIdForUpdate(long id);

    /**
     * Serializes concurrent bookings for one patient via a transaction-scoped
     * advisory lock; call inside a transaction, before the overlap check.
     */
    void acquirePatientBookingLock(long patientId);

    /**
     * True when a non-cancelled visit of the patient overlaps [startTime, endTime).
     * Locks the candidate rows ({@code FOR UPDATE}); call inside a transaction.
     */
    boolean hasOverlappingVisitForUpdate(long patientId, Instant startTime, Instant endTime);

    void updateStatus(long id, VisitStatus status, Instant updatedAt);

    long count(VisitSearchCriteria criteria);

    List<Visit> findPage(VisitSearchCriteria criteria, int page, int size);
}
