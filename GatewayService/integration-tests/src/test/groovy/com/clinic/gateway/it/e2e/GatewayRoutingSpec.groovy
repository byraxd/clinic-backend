package com.clinic.gateway.it.e2e

import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import groovy.json.JsonSlurper
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpStatus
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import spock.lang.Specification

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse
import static com.github.tomakehurst.wiremock.client.WireMock.get
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo

/**
 * Starts the real gateway (Consul disabled) with the two contract routes
 * redefined to point at a local WireMock server instead of lb:// URIs,
 * and proves requests are proxied through with status/body intact.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = [
                "spring.cloud.consul.enabled=false",
                "spring.cloud.consul.discovery.enabled=false"
        ])
class GatewayRoutingSpec extends Specification {

    static WireMockServer downstream = new WireMockServer(WireMockConfiguration.options().dynamicPort())

    /** A port that was free a moment ago and has nothing listening on it — connections are refused. */
    static int deadPort = freePort()

    @DynamicPropertySource
    static void gatewayRoutes(DynamicPropertyRegistry registry) {
        if (!downstream.isRunning()) {
            downstream.start()
        }
        // Redefine both routes wholesale (list properties are replaced, not merged):
        // same ids and predicates as production, direct http:// URIs instead of lb://.
        def base = "spring.cloud.gateway.server.webflux.routes"
        registry.add("${base}[0].id") { "patient-service" }
        registry.add("${base}[0].uri") { "http://localhost:${downstream.port()}".toString() }
        registry.add("${base}[0].predicates[0]") { "Path=/api/v1/patients/**" }
        registry.add("${base}[1].id") { "visit-tracker-service" }
        registry.add("${base}[1].uri") { "http://localhost:${downstream.port()}".toString() }
        registry.add("${base}[1].predicates[0]") { "Path=/api/v1/visits/**" }
        registry.add("${base}[2].id") { "doctor-service" }
        registry.add("${base}[2].uri") { "http://localhost:${downstream.port()}".toString() }
        registry.add("${base}[2].predicates[0]") { "Path=/api/v1/doctors/**" }
        // test-only route whose downstream is unreachable, for the 5xx contract case
        registry.add("${base}[3].id") { "dead-service" }
        registry.add("${base}[3].uri") { "http://localhost:${deadPort}".toString() }
        registry.add("${base}[3].predicates[0]") { "Path=/api/v1/dead/**" }
    }

    private static int freePort() {
        new ServerSocket(0).withCloseable { it.localPort }
    }

    def cleanupSpec() {
        downstream.stop()
    }

    def setup() {
        downstream.resetAll()
    }

    @Autowired
    TestRestTemplate restTemplate

    def "request to /api/v1/patients/1 reaches the downstream stub and the response passes through intact"() {
        given:
        def patientJson = '{"id":1,"firstName":"John","lastName":"Doe","email":"john.doe@example.com"}'
        downstream.stubFor(get(urlEqualTo("/api/v1/patients/1"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(patientJson)))

        when:
        def response = restTemplate.getForEntity("/api/v1/patients/1", String)

        then:
        response.statusCode == HttpStatus.OK
        response.headers.getContentType().toString().startsWith("application/json")
        response.body == patientJson

        and: "the stub actually received the proxied request"
        downstream.verify(getRequestedFor(urlEqualTo("/api/v1/patients/1")))
    }

    def "request to /api/v1/visits/5 is routed to the visit-tracker route"() {
        given:
        downstream.stubFor(get(urlEqualTo("/api/v1/visits/5"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody('{"id":5,"status":"SCHEDULED"}')))

        when:
        def response = restTemplate.getForEntity("/api/v1/visits/5", String)

        then:
        response.statusCode == HttpStatus.OK
        new JsonSlurper().parseText(response.body).id == 5
    }

    def "request to /api/v1/doctors/9 is routed to the doctor route"() {
        given:
        downstream.stubFor(get(urlEqualTo("/api/v1/doctors/9"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody('{"id":9,"specialization":"Cardiology"}')))

        when:
        def response = restTemplate.getForEntity("/api/v1/doctors/9", String)

        then:
        response.statusCode == HttpStatus.OK
        new JsonSlurper().parseText(response.body).id == 9

        and: "the stub actually received the proxied request"
        downstream.verify(getRequestedFor(urlEqualTo("/api/v1/doctors/9")))
    }

    def "downstream error status passes through unchanged"() {
        given:
        downstream.stubFor(get(urlEqualTo("/api/v1/patients/999"))
                .willReturn(aResponse()
                        .withStatus(404)
                        .withHeader("Content-Type", "application/json")
                        .withBody('{"status":404,"error":"Not Found","message":"Patient 999 not found"}')))

        when:
        def response = restTemplate.getForEntity("/api/v1/patients/999", String)

        then:
        response.statusCode == HttpStatus.NOT_FOUND
        new JsonSlurper().parseText(response.body).message == "Patient 999 not found"
    }

    def "unknown path is answered by the gateway itself with a 404 contract error body"() {
        when:
        def response = restTemplate.getForEntity("/api/v1/unknown", String)

        then:
        response.statusCode == HttpStatus.NOT_FOUND

        and: "error body follows the shared contract shape"
        def body = new JsonSlurper().parseText(response.body)
        body.status == 404
        body.error == "Not Found"
        body.path == "/api/v1/unknown"
        body.timestamp != null
        body.message != null

        and: "nothing leaked downstream"
        downstream.findAll(getRequestedFor(urlEqualTo("/api/v1/unknown"))).isEmpty()
    }

    def "unreachable downstream is answered by the gateway with a 503 contract error body"() {
        when: "a route matches but its downstream refuses the connection"
        def response = restTemplate.getForEntity("/api/v1/dead/1", String)

        then:
        response.statusCode == HttpStatus.SERVICE_UNAVAILABLE

        and: "error body follows the shared contract shape"
        def body = new JsonSlurper().parseText(response.body)
        body.status == 503
        body.error == "Service Unavailable"
        body.message != null
        body.path == "/api/v1/dead/1"
        body.timestamp != null
    }
}
