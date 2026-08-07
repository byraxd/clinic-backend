package com.clinic.patientservice.mapper;

import com.clinic.patientservice.controller.dto.MethodStatsResponse;
import com.clinic.patientservice.service.dto.MethodStatsDto;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface PerformanceResponseMapper {

    MethodStatsResponse toResponse(MethodStatsDto dto);

    List<MethodStatsResponse> toResponses(List<MethodStatsDto> dtos);
}
