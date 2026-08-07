package com.clinic.visittracker.service.impl;

import com.clinic.visittracker.client.PatientGateway;
import com.clinic.visittracker.dao.OutboxEventDao;
import com.clinic.visittracker.dao.VisitDao;
import com.clinic.visittracker.dao.VisitSearchCriteria;
import com.clinic.visittracker.entity.OutboxEvent;
import com.clinic.visittracker.entity.Visit;
import com.clinic.visittracker.entity.VisitStatus;
import com.clinic.visittracker.exception.IllegalStatusTransitionException;
import com.clinic.visittracker.exception.InvalidVisitTimeException;
import com.clinic.visittracker.exception.VisitNotFoundException;
import com.clinic.visittracker.exception.VisitOverlapException;
import com.clinic.visittracker.mapper.VisitDtoMapper;
import com.clinic.visittracker.messaging.VisitCompletedEvent;
import com.clinic.visittracker.messaging.VisitEventsTopology;
import com.clinic.visittracker.service.VisitService;
import com.clinic.visittracker.service.dto.CreateVisitCommand;
import com.clinic.visittracker.service.dto.VisitDto;
import com.clinic.visittracker.service.dto.VisitListQuery;
import com.clinic.visittracker.service.dto.VisitPageDto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VisitServiceImpl implements VisitService {

    private final VisitDao visitDao;
    private final OutboxEventDao outboxEventDao;
    private final PatientGateway patientGateway;
    private final VisitDtoMapper visitDtoMapper;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public VisitDto createVisit(CreateVisitCommand command) {
        if (!command.endTime().isAfter(command.startTime())) {
            throw new InvalidVisitTimeException("endTime must be after startTime");
        }
        // Remote existence check runs before the transaction so a slow/unreachable
        // PatientService never holds a DB connection or locks.
        patientGateway.ensurePatientExists(command.patientId());

        Visit created = transactionTemplate.execute(status -> {
            // Serialize concurrent bookings per patient (advisory lock covers the
            // "no rows to lock yet" phantom case), then lock overlap candidates.
            visitDao.acquirePatientBookingLock(command.patientId());
            if (visitDao.hasOverlappingVisitForUpdate(command.patientId(), command.startTime(), command.endTime())) {
                throw new VisitOverlapException(command.patientId(), command.startTime(), command.endTime());
            }
            Instant now = Instant.now();
            Visit visit = Visit.builder()
                    .patientId(command.patientId())
                    .doctorName(command.doctorName())
                    .startTime(command.startTime())
                    .endTime(command.endTime())
                    .status(VisitStatus.SCHEDULED)
                    .reason(command.reason())
                    .createdAt(now)
                    .updatedAt(now)
                    .build();
            return visitDao.insert(visit);
        });
        log.info("Created visit {} for patient {}", created.getId(), created.getPatientId());
        return visitDtoMapper.toDto(created);
    }

    @Override
    public VisitDto updateStatus(long visitId, VisitStatus newStatus) {
        Visit updated = transactionTemplate.execute(status -> {
            Visit visit = visitDao.findByIdForUpdate(visitId)
                    .orElseThrow(() -> new VisitNotFoundException(visitId));
            if (!visit.getStatus().canTransitionTo(newStatus)) {
                throw new IllegalStatusTransitionException(visitId, visit.getStatus(), newStatus);
            }
            Instant now = Instant.now();
            visitDao.updateStatus(visitId, newStatus, now);
            visit.setStatus(newStatus);
            visit.setUpdatedAt(now);
            if (newStatus == VisitStatus.COMPLETED) {
                // Same transaction as the status update: the event exists iff the
                // transition committed (transactional outbox).
                outboxEventDao.insert(buildCompletedOutboxEvent(visit, now));
            }
            return visit;
        });
        log.info("Visit {} transitioned to {}", visitId, newStatus);
        return visitDtoMapper.toDto(updated);
    }

    @Override
    public VisitDto getVisit(long visitId) {
        return visitDao.findById(visitId)
                .map(visitDtoMapper::toDto)
                .orElseThrow(() -> new VisitNotFoundException(visitId));
    }

    @Override
    public VisitPageDto listVisits(VisitListQuery query) {
        VisitSearchCriteria criteria = new VisitSearchCriteria(
                query.patientId(), query.status(), query.fromTime(), query.toTime());
        long total = visitDao.count(criteria);
        List<VisitDto> items = total == 0
                ? List.of()
                : visitDao.findPage(criteria, query.page(), query.size()).stream().map(visitDtoMapper::toDto).toList();
        return new VisitPageDto(items, query.page(), query.size(), total);
    }

    private OutboxEvent buildCompletedOutboxEvent(Visit visit, Instant now) {
        VisitCompletedEvent event = new VisitCompletedEvent(
                UUID.randomUUID(), visit.getId(), visit.getPatientId(), visit.getEndTime());
        return OutboxEvent.builder()
                .eventId(event.eventId())
                .exchange(VisitEventsTopology.EXCHANGE)
                .routingKey(VisitEventsTopology.ROUTING_KEY_VISIT_COMPLETED)
                .payload(toJson(event))
                .createdAt(now)
                .build();
    }

    private String toJson(VisitCompletedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize visit.completed event", e);
        }
    }
}
