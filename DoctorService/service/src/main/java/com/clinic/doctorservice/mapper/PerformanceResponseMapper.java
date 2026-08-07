package com.clinic.doctorservice.mapper;

import com.clinic.doctorservice.controller.dto.MethodStatsResponse;
import com.clinic.doctorservice.service.dto.MethodStatsDto;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface PerformanceResponseMapper {

    MethodStatsResponse toResponse(MethodStatsDto dto);

    List<MethodStatsResponse> toResponses(List<MethodStatsDto> dtos);
}
