package com.clinic.visittracker.exception;

import com.clinic.visittracker.entity.VisitStatus;

public class IllegalStatusTransitionException extends RuntimeException {

    public IllegalStatusTransitionException(long visitId, VisitStatus from, VisitStatus to) {
        super("Visit %d cannot transition from %s to %s; allowed: SCHEDULED -> COMPLETED | CANCELLED"
                .formatted(visitId, from, to));
    }
}
