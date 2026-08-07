package com.clinic.visittracker.client;

import com.clinic.visittracker.client.dto.PatientResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * Resolved through Consul + Spring Cloud LoadBalancer by service name. When the
 * {@code clients.patient-service.url} property is non-empty (tests, WireMock), Feign
 * targets that URL directly and discovery is bypassed; when empty (the default),
 * the empty {@code url} falls back to load-balanced resolution — see CONTRACTS.md.
 */
@FeignClient(name = "patient-service", url = "${clients.patient-service.url:}")
public interface PatientClient {

    @GetMapping("/api/v1/patients/{id}")
    PatientResponse getPatient(@PathVariable("id") long id);
}
