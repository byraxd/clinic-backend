package com.clinic.doctorservice.mapper;

import com.clinic.doctorservice.entity.Doctor;
import com.clinic.doctorservice.service.dto.DoctorDto;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Entity ⇄ service DTO mapping (service layer).
 */
@Mapper(componentModel = "spring")
public interface DoctorMapper {

    DoctorDto toDto(Doctor doctor);

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    Doctor toEntity(DoctorDto dto);
}
