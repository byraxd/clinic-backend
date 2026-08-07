package com.clinic.visittracker.dao;

import com.clinic.visittracker.entity.VisitStatus;

import java.time.Instant;

/** Optional filters for the visit list query; any field may be null. */
public record VisitSearchCriteria(
        Long patientId,
        VisitStatus status,
        Instant fromTime,
        Instant toTime) {
}
