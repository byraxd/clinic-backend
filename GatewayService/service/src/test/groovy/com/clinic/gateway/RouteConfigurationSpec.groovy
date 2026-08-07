package com.clinic.gateway

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.cloud.gateway.route.Route
import org.springframework.cloud.gateway.route.RouteLocator
import spock.lang.Specification

@SpringBootTest(properties = [
        "spring.cloud.consul.enabled=false",
        "spring.cloud.consul.discovery.enabled=false"
])
class RouteConfigurationSpec extends Specification {

    @Autowired
    RouteLocator routeLocator

    List<Route> routes() {
        routeLocator.getRoutes().collectList().block()
    }

    def "exactly the three contract routes are defined"() {
        expect:
        routes()*.id.sort() == ["doctor-service", "patient-service", "visit-tracker-service"]
    }

    def "patients route forwards /api/v1/patients/** to lb://patient-service"() {
        given:
        def route = routes().find { it.id == "patient-service" }

        expect:
        route.uri.toString() == "lb://patient-service"
        route.predicate.toString().contains("/api/v1/patients/**")
    }

    def "visits route forwards /api/v1/visits/** to lb://visit-tracker-service"() {
        given:
        def route = routes().find { it.id == "visit-tracker-service" }

        expect:
        route.uri.toString() == "lb://visit-tracker-service"
        route.predicate.toString().contains("/api/v1/visits/**")
    }

    def "doctors route forwards /api/v1/doctors/** to lb://doctor-service"() {
        given:
        def route = routes().find { it.id == "doctor-service" }

        expect:
        route.uri.toString() == "lb://doctor-service"
        route.predicate.toString().contains("/api/v1/doctors/**")
    }

    def "performance endpoint is not routed through the gateway"() {
        expect:
        // /api/v1/performance is intentionally per-service diagnostics (CONTRACTS.md)
        routes().every { !it.predicate.toString().contains("/api/v1/performance") }
    }
}
