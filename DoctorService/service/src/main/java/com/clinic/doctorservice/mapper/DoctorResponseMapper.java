package com.clinic.doctorservice.mapper;

import com.clinic.doctorservice.controller.dto.DoctorRequest;
import com.clinic.doctorservice.controller.dto.DoctorResponse;
import com.clinic.doctorservice.service.dto.DoctorDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Controller-boundary mapping: request → service DTO, service DTO → response.
 */
@Mapper(componentModel = "spring")
public interface DoctorResponseMapper {

    DoctorResponse toResponse(DoctorDto dto);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    DoctorDto toDto(DoctorRequest request);
}
