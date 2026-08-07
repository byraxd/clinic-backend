package com.clinic.visittracker.controller;

import com.clinic.visittracker.controller.dto.CreateVisitRequest;
import com.clinic.visittracker.controller.dto.UpdateVisitStatusRequest;
import com.clinic.visittracker.controller.dto.VisitPageResponse;
import com.clinic.visittracker.controller.dto.VisitResponse;
import com.clinic.visittracker.entity.VisitStatus;
import com.clinic.visittracker.mapper.VisitResponseMapper;
import com.clinic.visittracker.service.VisitService;
import com.clinic.visittracker.service.dto.VisitListQuery;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
public class VisitController {

    private final VisitService visitService;
    private final VisitResponseMapper visitResponseMapper;

    @PostMapping(ApiPaths.VisitPaths.VISITS)
    @ResponseStatus(HttpStatus.CREATED)
    public VisitResponse createVisit(@Valid @RequestBody CreateVisitRequest request) {
        log.debug("Creating visit for patient {}", request.patientId());
        return visitResponseMapper.toResponse(visitService.createVisit(visitResponseMapper.toCommand(request)));
    }

    @PatchMapping(ApiPaths.VisitPaths.VISIT_STATUS)
    public VisitResponse updateStatus(@PathVariable long id,
                                      @Valid @RequestBody UpdateVisitStatusRequest request) {
        log.debug("Updating status of visit {} to {}", id, request.status());
        return visitResponseMapper.toResponse(visitService.updateStatus(id, request.status()));
    }

    @GetMapping(ApiPaths.VisitPaths.VISIT)
    public VisitResponse getVisit(@PathVariable long id) {
        return visitResponseMapper.toResponse(visitService.getVisit(id));
    }

    @GetMapping(ApiPaths.VisitPaths.VISITS)
    public VisitPageResponse listVisits(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) VisitStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        VisitListQuery query = new VisitListQuery(page, size, patientId, status,
                visitResponseMapper.toInstant(from), visitResponseMapper.toInstant(to));
        return visitResponseMapper.toPageResponse(visitService.listVisits(query));
    }
}
