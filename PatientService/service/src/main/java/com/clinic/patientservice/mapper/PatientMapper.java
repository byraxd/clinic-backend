package com.clinic.patientservice.mapper;

import com.clinic.patientservice.entity.Patient;
import com.clinic.patientservice.service.dto.PatientDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Entity ⇄ service DTO mapping (service layer).
 */
@Mapper(componentModel = "spring")
public interface PatientMapper {

    PatientDto toDto(Patient patient);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "lastVisitDate", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Patient toEntity(PatientDto dto);
}
