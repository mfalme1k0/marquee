package com.marquee.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marquee.exceptions.DuplicateGenreException;
import com.marquee.exceptions.FilmNotFoundException;
import com.marquee.exceptions.GenreNotFoundException;
import com.marquee.exceptions.RepositoryException;
import com.marquee.exceptions.ScreeningNotFoundException;
import com.marquee.exceptions.ValidationException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResponsesTest {

    private final Logger julLogger = Logger.getLogger(Responses.class.getName());
    private final List<LogRecord> records = new ArrayList<>();
    private Handler capturing;
    private boolean previousUseParentHandlers;
    private StubExchange exchange;

    @BeforeEach
    void setUp() {
        exchange = new StubExchange("GET", "/x", "");
        capturing = new Handler() {
            @Override public void publish(LogRecord record) { records.add(record); }
            @Override public void flush() { }
            @Override public void close() { }
        };
        previousUseParentHandlers = julLogger.getUseParentHandlers();
        julLogger.setUseParentHandlers(false);   // keep expected stack traces out of the test output
        julLogger.addHandler(capturing);
    }

    @AfterEach
    void tearDown() {
        julLogger.removeHandler(capturing);
        julLogger.setUseParentHandlers(previousUseParentHandlers);
    }

    // --- json / noContent -------------------------------------------------

    @Test
    void jsonWritesStatusHeadersAndBody() {
        assertDoesNotThrowIo(() -> Responses.json(exchange, 201, java.util.Map.of("a", 1)));

        assertEquals(201, exchange.status);
        assertEquals("{\"a\":1}", exchange.bodyText());
        assertEquals(exchange.bodyText().getBytes(StandardCharsets.UTF_8).length, exchange.responseLength);
        assertEquals("application/json; charset=utf-8", exchange.header("Content-Type"));
        assertEquals("nosniff", exchange.header("X-Content-Type-Options"));
    }

    @Test
    void contentLengthCountsBytesNotCharacters() {
        assertDoesNotThrowIo(() -> Responses.json(exchange, 200, java.util.Map.of("t", "é")));

        assertEquals(exchange.bodyText().getBytes(StandardCharsets.UTF_8).length, exchange.responseLength);
        assertTrue(exchange.responseLength > exchange.bodyText().length());
    }

    @Test
    void noContentSends204WithoutBodyAndClosesTheExchange() {
        assertDoesNotThrowIo(() -> Responses.noContent(exchange));

        assertEquals(204, exchange.status);
        assertEquals(-1, exchange.responseLength);
        assertTrue(exchange.closed);
        assertEquals("", exchange.bodyText());
    }

    // --- error envelope ---------------------------------------------------

    @Test
    void errorWithDetailsIncludesThem() {
        assertDoesNotThrowIo(() -> Responses.error(exchange, 400, "Validation failed", List.of("a", "b")));

        var error = exchange.json().getAsJsonObject("error");
        assertEquals(400, exchange.status);
        assertEquals(400, error.get("code").getAsInt());
        assertEquals("Validation failed", error.get("message").getAsString());
        assertEquals(2, error.getAsJsonArray("details").size());
    }

    @Test
    void errorWithNullDetailsOmitsTheField() {
        assertDoesNotThrowIo(() -> Responses.error(exchange, 404, "Nope", null));

        assertFalse(exchange.json().getAsJsonObject("error").has("details"));
    }

    @Test
    void errorWithEmptyDetailsOmitsTheField() {
        assertDoesNotThrowIo(() -> Responses.error(exchange, 404, "Nope", List.of()));

        assertFalse(exchange.json().getAsJsonObject("error").has("details"));
    }

    // --- serviceError mapping ---------------------------------------------

    @Test
    void validationFailureIs400WithDetails() {
        assertDoesNotThrowIo(() -> Responses.serviceError(exchange,
                new ValidationException(List.of("Title is required", "Year is invalid"))));

        assertEquals(400, exchange.status);
        var error = exchange.json().getAsJsonObject("error");
        assertEquals("Validation failed", error.get("message").getAsString());
        assertEquals("Title is required", error.getAsJsonArray("details").get(0).getAsString());
        assertTrue(records.isEmpty());
    }

    @Test
    void duplicateGenreIs409() {
        assertDoesNotThrowIo(() -> Responses.serviceError(exchange, new DuplicateGenreException("Drama")));

        assertEquals(409, exchange.status);
        assertFalse(exchange.json().getAsJsonObject("error").has("details"));
        assertTrue(records.isEmpty());
    }

    @Test
    void filmNotFoundIs404() {
        assertDoesNotThrowIo(() -> Responses.serviceError(exchange, new FilmNotFoundException(7)));

        assertEquals(404, exchange.status);
    }

    @Test
    void genreNotFoundIs404() {
        assertDoesNotThrowIo(() -> Responses.serviceError(exchange, new GenreNotFoundException(7)));

        assertEquals(404, exchange.status);
    }

    @Test
    void screeningNotFoundIs404() {
        assertDoesNotThrowIo(() -> Responses.serviceError(exchange, new ScreeningNotFoundException(7)));

        assertEquals(404, exchange.status);
        assertTrue(records.isEmpty());
    }

    @Test
    void repositoryFailureIs500WithGenericMessageAndIsLogged() {
        RepositoryException failure = new RepositoryException("jdbc:sqlite:/secret/marquee.db is locked");

        assertDoesNotThrowIo(() -> Responses.serviceError(exchange, failure));

        assertEquals(500, exchange.status);
        assertEquals("Internal server error", exchange.json().getAsJsonObject("error").get("message").getAsString());
        assertFalse(exchange.bodyText().contains("secret"));
        assertEquals(1, records.size());
        assertEquals(Level.SEVERE, records.get(0).getLevel());
        assertEquals("Repository operation failed", records.get(0).getMessage());
        assertSame(failure, records.get(0).getThrown());
    }

    @Test
    void unexpectedFailureIs500WithGenericMessageAndIsLogged() {
        IllegalStateException failure = new IllegalStateException("boom");

        assertDoesNotThrowIo(() -> Responses.serviceError(exchange, failure));

        assertEquals(500, exchange.status);
        assertEquals("Internal server error", exchange.json().getAsJsonObject("error").get("message").getAsString());
        assertFalse(exchange.bodyText().contains("boom"));
        assertEquals(1, records.size());
        assertEquals("Unexpected request failure", records.get(0).getMessage());
        assertSame(failure, records.get(0).getThrown());
    }

    private interface IoAction { void run() throws java.io.IOException; }

    private static void assertDoesNotThrowIo(IoAction action) {
        try {
            action.run();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }
}
