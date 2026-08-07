package com.clinic.patientservice.controller;

import com.clinic.patientservice.controller.dto.PageResponse;
import com.clinic.patientservice.controller.dto.PatientRequest;
import com.clinic.patientservice.controller.dto.PatientResponse;
import com.clinic.patientservice.mapper.PatientResponseMapper;
import com.clinic.patientservice.service.PatientService;
import com.clinic.patientservice.service.dto.PatientPage;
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
public class PatientController {

    private final PatientService patientService;
    private final PatientResponseMapper responseMapper;

    @PostMapping(ApiPaths.PatientPaths.PATIENTS)
    @ResponseStatus(HttpStatus.CREATED)
    public PatientResponse create(@Valid @RequestBody PatientRequest request) {
        log.debug("POST {} email={}", ApiPaths.PatientPaths.PATIENTS, request.email());
        return responseMapper.toResponse(patientService.create(responseMapper.toDto(request)));
    }

    @GetMapping(ApiPaths.PatientPaths.PATIENT)
    public PatientResponse getById(@PathVariable Long id) {
        return responseMapper.toResponse(patientService.getById(id));
    }

    @GetMapping(ApiPaths.PatientPaths.PATIENTS)
    public PageResponse<PatientResponse> getPatients(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String email) {
        PatientPage result = patientService.getPatients(page, size, name, email);
        return new PageResponse<>(
                result.content().stream().map(responseMapper::toResponse).toList(),
                result.page(), result.size(), result.totalElements());
    }

    @PutMapping(ApiPaths.PatientPaths.PATIENT)
    public PatientResponse update(@PathVariable Long id, @Valid @RequestBody PatientRequest request) {
        log.debug("PUT {}/{}", ApiPaths.PatientPaths.PATIENTS, id);
        return responseMapper.toResponse(patientService.update(id, responseMapper.toDto(request)));
    }

    @DeleteMapping(ApiPaths.PatientPaths.PATIENT)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        log.debug("DELETE {}/{}", ApiPaths.PatientPaths.PATIENTS, id);
        patientService.delete(id);
    }
}
