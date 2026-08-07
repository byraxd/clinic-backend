package com.clinic.patientservice.messaging;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * RabbitMQ topology names — fixed by CONTRACTS.md, shared with VisitTrackerService.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MessagingConstants {

    public static final String VISIT_EVENTS_EXCHANGE = "visit.events";
    public static final String VISIT_COMPLETED_ROUTING_KEY = "visit.completed";
    public static final String VISIT_COMPLETED_QUEUE = "patient-service.visit-completed";
    public static final String DEAD_LETTER_EXCHANGE = "visit.events.dlx";
    public static final String DEAD_LETTER_QUEUE = "patient-service.visit-completed.dlq";
}
