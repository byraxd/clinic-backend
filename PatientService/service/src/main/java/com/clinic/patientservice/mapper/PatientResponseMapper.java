package com.clinic.patientservice.mapper;

import com.clinic.patientservice.controller.dto.PatientRequest;
import com.clinic.patientservice.controller.dto.PatientResponse;
import com.clinic.patientservice.service.dto.PatientDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Controller-boundary mapping: request → service DTO, service DTO → response.
 */
@Mapper(componentModel = "spring")
public interface PatientResponseMapper {

    PatientResponse toResponse(PatientDto dto);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "lastVisitDate", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    PatientDto toDto(PatientRequest request);
}
