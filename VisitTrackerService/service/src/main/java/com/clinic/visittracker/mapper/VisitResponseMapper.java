package com.clinic.visittracker.mapper;

import com.clinic.visittracker.controller.dto.CreateVisitRequest;
import com.clinic.visittracker.controller.dto.VisitPageResponse;
import com.clinic.visittracker.controller.dto.VisitResponse;
import com.clinic.visittracker.service.dto.CreateVisitCommand;
import com.clinic.visittracker.service.dto.VisitDto;
import com.clinic.visittracker.service.dto.VisitPageDto;
import org.mapstruct.Mapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * API-boundary mapping: request offsets are normalized to UTC instants on the way
 * in; instants are rendered as ISO-8601 with UTC offset on the way out.
 */
@Mapper(componentModel = "spring")
public interface VisitResponseMapper {

    CreateVisitCommand toCommand(CreateVisitRequest request);

    VisitResponse toResponse(VisitDto dto);

    VisitPageResponse toPageResponse(VisitPageDto page);

    default Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    default OffsetDateTime toUtcOffset(Instant value) {
        return value == null ? null : OffsetDateTime.ofInstant(value, ZoneOffset.UTC);
    }
}
