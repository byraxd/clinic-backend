package com.clinic.gateway.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.web.reactive.error.DefaultErrorAttributes;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;

/**
 * Renders gateway errors in the shared error-body shape from CONTRACTS.md:
 * {timestamp, status, error, message, path}.
 *
 * Covers the two cases the gateway produces itself: 404 (no route matches the
 * request path) and 503 (route matched but no healthy instance is available in
 * Consul / the downstream connection fails).
 */
@Slf4j
@Component
public class GatewayErrorAttributes extends DefaultErrorAttributes {

    @Override
    public Map<String, Object> getErrorAttributes(ServerRequest request, ErrorAttributeOptions options) {
        Map<String, Object> defaults = super.getErrorAttributes(
                request, options.including(ErrorAttributeOptions.Include.MESSAGE));

        int status = (int) defaults.getOrDefault("status", 500);
        Object message = defaults.get("message");
        if (status == 500 && isConnectionFailure(getError(request))) {
            // a matched route whose instance refuses/drops the connection is a 503,
            // same as "no instance registered"; the raw refused-address must not leak
            status = HttpStatus.SERVICE_UNAVAILABLE.value();
            defaults.put("error", HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase());
            message = defaultMessage(status, request.path());
        }
        if (message == null || String.valueOf(message).isBlank()) {
            message = defaultMessage(status, request.path());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("timestamp", Instant.now().toString());
        body.put("status", status);
        body.put("error", defaults.getOrDefault("error", HttpStatus.valueOf(status).getReasonPhrase()));
        body.put("message", message);
        body.put("path", request.path());
        return body;
    }

    private boolean isConnectionFailure(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof java.net.ConnectException) {
                return true;
            }
        }
        return false;
    }

    private String defaultMessage(int status, String path) {
        return switch (status) {
            case 404 -> "No route matches path " + path;
            case 503 -> "No available instance for the downstream service";
            default -> "Gateway error";
        };
    }
}
