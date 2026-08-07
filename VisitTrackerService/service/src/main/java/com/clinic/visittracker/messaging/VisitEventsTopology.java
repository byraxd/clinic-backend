package com.clinic.visittracker.messaging;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** RabbitMQ names shared with PatientService — see CONTRACTS.md. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class VisitEventsTopology {

    public static final String EXCHANGE = "visit.events";
    public static final String ROUTING_KEY_VISIT_COMPLETED = "visit.completed";
}
