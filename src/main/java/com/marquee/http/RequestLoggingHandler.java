package com.marquee.http;

import com.marquee.logging.AppLogger;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Access-log wrapper around the application handler.
 * Emits one {@code http.request} event after the response has been written.
 * Domain events (film.*, genre.*, ...) stay in the service layer.
 */
public final class RequestLoggingHandler implements HttpHandler {

    private final AppLogger log;
    private final HttpHandler next;

    public RequestLoggingHandler(AppLogger log, HttpHandler next) {
        this.log = Objects.requireNonNull(log, "log");
        this.next = Objects.requireNonNull(next, "next");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        long started = System.nanoTime();
        try {
            next.handle(exchange);
        } finally {
            logRequest(exchange, started);
        }
    }

    private void logRequest(HttpExchange exchange, long startedNanos) {
        int status = exchange.getResponseCode();
        long durationMs = (System.nanoTime() - startedNanos) / 1_000_000L;

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("method", exchange.getRequestMethod());
        context.put("path", exchange.getRequestURI().getRawPath());
        context.put("duration_ms", durationMs);
        if (status >= 0) {
            context.put("status", status);
        }

        if (status >= 500) {
            log.error(null, "http.request", context, null);
        } else if (status >= 400 || status < 0) {
            log.warn(null, "http.request", context);
        } else {
            log.info(null, "http.request", context);
        }
    }
}
