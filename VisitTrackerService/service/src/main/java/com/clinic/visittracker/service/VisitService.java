package com.clinic.visittracker.service;

import com.clinic.visittracker.entity.VisitStatus;
import com.clinic.visittracker.service.dto.CreateVisitCommand;
import com.clinic.visittracker.service.dto.VisitDto;
import com.clinic.visittracker.service.dto.VisitListQuery;
import com.clinic.visittracker.service.dto.VisitPageDto;

public interface VisitService {

    VisitDto createVisit(CreateVisitCommand command);

    VisitDto updateStatus(long visitId, VisitStatus newStatus);

    VisitDto getVisit(long visitId);

    VisitPageDto listVisits(VisitListQuery query);
}
