package com.clinic.patientservice.messaging;

import com.clinic.patientservice.service.PatientService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

/**
 * Consumes {@code visit.completed}. JSON conversion is done by the container's
 * Jackson2JsonMessageConverter and the payload is bean-validated before this method runs;
 * conversion/validation failures are fatal and dead-lettered without retries, transient
 * processing failures are retried with backoff and then republished to the DLQ with
 * exception headers (see RabbitConfig). Idempotency itself lives in the service layer
 * (processed-event table keyed by eventId).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VisitCompletedListener {

    private final PatientService patientService;

    @RabbitListener(queues = MessagingConstants.VISIT_COMPLETED_QUEUE)
    public void onVisitCompleted(@Valid @Payload VisitCompletedEvent event) {
        log.debug("Received visit.completed event {} for patient {}", event.eventId(), event.patientId());
        patientService.applyVisitCompleted(event.eventId(), event.patientId(), event.completedAt());
    }
}
