package com.clinic.gateway.exception

import org.springframework.boot.web.error.ErrorAttributeOptions
import org.springframework.http.HttpStatus
import org.springframework.mock.http.server.reactive.MockServerHttpRequest
import org.springframework.mock.web.server.MockServerWebExchange
import org.springframework.web.reactive.function.server.HandlerStrategies
import org.springframework.web.reactive.function.server.ServerRequest
import org.springframework.web.server.ResponseStatusException
import spock.lang.Specification

import java.time.Instant

class GatewayErrorAttributesSpec extends Specification {

    GatewayErrorAttributes errorAttributes = new GatewayErrorAttributes()

    Map<String, Object> attributesFor(Throwable error, String path = "/api/v1/patients/1") {
        def exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build())
        errorAttributes.storeErrorInformation(error, exchange)
        def request = ServerRequest.create(exchange, HandlerStrategies.withDefaults().messageReaders())
        errorAttributes.getErrorAttributes(request, ErrorAttributeOptions.defaults())
    }

    def "body always has exactly the contract keys in contract order"() {
        when:
        def body = attributesFor(error)

        then:
        body.keySet() as List == ["timestamp", "status", "error", "message", "path"]
        Instant.parse(body.timestamp as String) != null

        where:
        error << [
                new ResponseStatusException(HttpStatus.NOT_FOUND),
                new java.net.ConnectException("Connection refused: /10.0.0.5:8080"),
                new IllegalStateException("boom")
        ]
    }

    def "404 with a blank message gets the no-route default message"() {
        when:
        // ResponseStatusException without a reason yields a blank default message
        def body = attributesFor(new ResponseStatusException(HttpStatus.NOT_FOUND), "/api/v1/unknown")

        then:
        body.status == 404
        body.error == "Not Found"
        body.message == "No route matches path /api/v1/unknown"
        body.path == "/api/v1/unknown"
    }

    def "500 caused by a connection failure (#label) is remapped to 503 without leaking the address"() {
        when:
        def body = attributesFor(error)

        then:
        body.status == 503
        body.error == "Service Unavailable"
        body.message == "No available instance for the downstream service"

        and: "the raw connection-refused message does not leak anywhere in the body"
        body.values().every { !String.valueOf(it).contains("Connection refused") }

        where:
        label                                   | error
        "direct ConnectException"               | new java.net.ConnectException("Connection refused: /10.0.0.5:8080")
        "ConnectException nested in the cause"  | new RuntimeException("downstream call failed",
                new java.net.ConnectException("Connection refused: /10.0.0.5:8080"))
    }

    def "500 with a non-connection error stays 500"() {
        when:
        def body = attributesFor(new IllegalStateException("boom"))

        then:
        body.status == 500
        body.error == "Internal Server Error"
        body.message == "boom"
    }

    def "503 with a blank message gets the no-available-instance default message"() {
        when:
        def body = attributesFor(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE))

        then:
        body.status == 503
        body.error == "Service Unavailable"
        body.message == "No available instance for the downstream service"
    }
}
