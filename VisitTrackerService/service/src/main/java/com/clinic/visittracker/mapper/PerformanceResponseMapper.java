package com.clinic.visittracker.mapper;

import com.clinic.visittracker.controller.dto.MethodPerformanceResponse;
import com.clinic.visittracker.service.dto.MethodPerformanceDto;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface PerformanceResponseMapper {

    List<MethodPerformanceResponse> toResponses(List<MethodPerformanceDto> stats);
}
