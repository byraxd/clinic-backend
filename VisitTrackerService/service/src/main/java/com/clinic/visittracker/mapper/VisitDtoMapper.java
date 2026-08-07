package com.clinic.visittracker.mapper;

import com.clinic.visittracker.entity.Visit;
import com.clinic.visittracker.service.dto.VisitDto;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface VisitDtoMapper {

    VisitDto toDto(Visit visit);
}
