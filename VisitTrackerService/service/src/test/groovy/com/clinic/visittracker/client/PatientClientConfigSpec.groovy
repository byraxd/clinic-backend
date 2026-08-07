package com.clinic.visittracker.client

import org.springframework.cloud.openfeign.FeignClient
import spock.lang.Specification

/**
 * Guards the CONTRACTS.md wiring of the Feign client: the discovery name is
 * {@code patient-service}, and the url attribute defaults to empty so an unset
 * {@code clients.patient-service.url} falls back to Consul + LoadBalancer
 * resolution, while a non-empty value (tests, WireMock) bypasses discovery.
 */
class PatientClientConfigSpec extends Specification {

    def 'feign client resolves patient-service by name with an optional direct-url override'() {
        given:
        def annotation = PatientClient.getAnnotation(FeignClient)

        expect: 'discovery name per CONTRACTS.md'
        annotation.name() == 'patient-service'

        and: 'empty default: no url property -> load-balanced Consul resolution; set property -> direct URL'
        annotation.url() == '${clients.patient-service.url:}'
    }
}
