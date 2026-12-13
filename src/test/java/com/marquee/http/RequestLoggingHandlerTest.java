package com.marquee.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marquee.logging.RecordingLogger;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RequestLoggingHandlerTest {

    @Test
    void logsSuccessfulRequestAtInfo() throws Exception {
        RecordingLogger log = new RecordingLogger();
        RequestLoggingHandler handler = new RequestLoggingHandler(log, (exchange) ->
                Responses.json(exchange, 200, Map.of("ok", true)));

        StubExchange exchange = StubExchange.get("/films");
        handler.handle(exchange);

        RecordingLogger.Event event = log.only("http.request");
        assertEquals("INFO", event.level());
        assertEquals("GET", event.context().get("method"));
        assertEquals("/films", event.context().get("path"));
        assertEquals(200, event.context().get("status"));
        assertTrue(((Number) event.context().get("duration_ms")).longValue() >= 0);
    }

    @Test
    void logsClientErrorAtWarn() throws Exception {
        RecordingLogger log = new RecordingLogger();
        RequestLoggingHandler handler = new RequestLoggingHandler(log, (exchange) ->
                Responses.error(exchange, 404, "Route not found", List.of()));

        StubExchange exchange = StubExchange.get("/missing");
        handler.handle(exchange);

        RecordingLogger.Event event = log.only("http.request");
        assertEquals("WARN", event.level());
        assertEquals(404, event.context().get("status"));
    }

    @Test
    void logsServerErrorAtError() throws Exception {
        RecordingLogger log = new RecordingLogger();
        RequestLoggingHandler handler = new RequestLoggingHandler(log, (exchange) ->
                Responses.error(exchange, 500, "Internal server error", List.of()));

        StubExchange exchange = StubExchange.get("/boom");
        handler.handle(exchange);

        RecordingLogger.Event event = log.only("http.request");
        assertEquals("ERROR", event.level());
        assertEquals(500, event.context().get("status"));
    }

    @Test
    void stillLogsWhenDelegateThrowsAfterWriting() throws Exception {
        RecordingLogger log = new RecordingLogger();
        RequestLoggingHandler handler = new RequestLoggingHandler(log, (exchange) -> {
            Responses.json(exchange, 200, Map.of("ok", true));
            throw new java.io.IOException("connection reset");
        });

        StubExchange exchange = StubExchange.get("/films");
        try {
            handler.handle(exchange);
        } catch (java.io.IOException ignored) {
            // expected: IOException still propagates
        }

        assertEquals(200, log.only("http.request").context().get("status"));
    }
}
