package com.clinic.doctorservice.controller;

import com.clinic.doctorservice.controller.dto.DoctorRequest;
import com.clinic.doctorservice.controller.dto.DoctorResponse;
import com.clinic.doctorservice.controller.dto.PageResponse;
import com.clinic.doctorservice.mapper.DoctorResponseMapper;
import com.clinic.doctorservice.service.DoctorService;
import com.clinic.doctorservice.service.dto.DoctorPage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@Validated
@RestController
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService doctorService;
    private final DoctorResponseMapper responseMapper;

    @PostMapping(ApiPaths.DoctorPaths.DOCTORS)
    @ResponseStatus(HttpStatus.CREATED)
    public DoctorResponse create(@Valid @RequestBody DoctorRequest request) {
        log.debug("POST {} email={}", ApiPaths.DoctorPaths.DOCTORS, request.email());
        return responseMapper.toResponse(doctorService.create(responseMapper.toDto(request)));
    }

    @GetMapping(ApiPaths.DoctorPaths.DOCTOR)
    public DoctorResponse getById(@PathVariable Long id) {
        return responseMapper.toResponse(doctorService.getById(id));
    }

    @GetMapping(ApiPaths.DoctorPaths.DOCTORS)
    public PageResponse<DoctorResponse> getDoctors(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String specialization) {
        DoctorPage result = doctorService.getDoctors(page, size, name, specialization);
        return new PageResponse<>(
                result.content().stream().map(responseMapper::toResponse).toList(),
                result.page(), result.size(), result.totalElements());
    }

    @PutMapping(ApiPaths.DoctorPaths.DOCTOR)
    public DoctorResponse update(@PathVariable Long id, @Valid @RequestBody DoctorRequest request) {
        log.debug("PUT {}/{}", ApiPaths.DoctorPaths.DOCTORS, id);
        return responseMapper.toResponse(doctorService.update(id, responseMapper.toDto(request)));
    }

    @DeleteMapping(ApiPaths.DoctorPaths.DOCTOR)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        log.debug("DELETE {}/{}", ApiPaths.DoctorPaths.DOCTORS, id);
        doctorService.delete(id);
    }
}
