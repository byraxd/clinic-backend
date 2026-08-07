package com.clinic.visittracker.entity;

import java.util.Set;

public enum VisitStatus {
    SCHEDULED,
    COMPLETED,
    CANCELLED;

    private static final Set<VisitStatus> TERMINAL = Set.of(COMPLETED, CANCELLED);

    /** Allowed transitions: SCHEDULED → COMPLETED | CANCELLED, nothing else. */
    public boolean canTransitionTo(VisitStatus target) {
        return this == SCHEDULED && TERMINAL.contains(target);
    }
}
