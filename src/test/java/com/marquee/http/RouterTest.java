package com.marquee.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.marquee.exceptions.FilmNotFoundException;
import com.marquee.exceptions.ValidationException;
import com.marquee.logging.RecordingLogger;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Route registration, path matching and dispatch, without sockets. */
class RouterTest {

    private Router router;
    private RecordingLogger log;
    private List<Map<String, String>> seenParameters;

    @BeforeEach
    void setUp() {
        log = new RecordingLogger();
        router = new Router(log);
        seenParameters = new ArrayList<>();
    }

    private Router.Endpoint ok() {
        return (exchange, parameters) -> {
            seenParameters.add(parameters);
            Responses.json(exchange, 200, Map.of("ok", true));
        };
    }

    private StubExchange dispatch(String method, String uri) throws IOException {
        StubExchange exchange = new StubExchange(method, uri, "");
        router.handle(exchange);
        return exchange;
    }

    // --- registration -----------------------------------------------------

    @Test
    void rejectsNullMethod() {
        assertThrows(IllegalArgumentException.class, () -> router.add(null, "/a", ok()));
    }

    @Test
    void rejectsBlankMethod() {
        assertThrows(IllegalArgumentException.class, () -> router.add("  ", "/a", ok()));
    }

    @Test
    void rejectsNullEndpoint() {
        assertThrows(IllegalArgumentException.class, () -> router.add("GET", "/a", null));
    }

    @Test
    void rejectsDuplicateRoute() {
        router.add("GET", "/films/{filmId}", ok());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> router.add("GET", "/films/{filmId}", ok()));

        assertEquals("Duplicate route: GET /films/{filmId}", exception.getMessage());
    }

    @Test
    void duplicateDetectionIgnoresMethodCaseAndSlashes() {
        router.add("get", "/films/", ok());

        assertThrows(IllegalArgumentException.class, () -> router.add("GET", "films", ok()));
    }

    @Test
    void allowsSamePathWithDifferentMethods() {
        router.add("GET", "/films", ok());

        router.add("POST", "/films", ok());
    }

    @Test
    void allowsSameMethodWithDifferentPaths() {
        router.add("GET", "/films", ok());

        router.add("GET", "/genres", ok());
    }

    // --- dispatch ---------------------------------------------------------

    @Test
    void dispatchesToTheMatchingRoute() throws Exception {
        router.add("GET", "/films", ok());

        StubExchange exchange = dispatch("GET", "/films");

        assertEquals(200, exchange.status);
        assertEquals(1, seenParameters.size());
    }

    @Test
    void methodMatchingIsCaseInsensitive() throws Exception {
        router.add("get", "/films", ok());

        assertEquals(200, dispatch("get", "/films").status);
    }

    @Test
    void trailingSlashOnRequestStillMatches() throws Exception {
        router.add("GET", "/films", ok());

        assertEquals(200, dispatch("GET", "/films/").status);
    }

    @Test
    void routeRegisteredWithoutLeadingSlashMatches() throws Exception {
        router.add("GET", "films", ok());

        assertEquals(200, dispatch("GET", "/films").status);
    }

    @Test
    void rootPathMatchesNullEmptyAndSlashPatterns() throws Exception {
        router.add("GET", "/", ok());
        router.add("POST", "", ok());
        router.add("PUT", null, ok());

        assertEquals(200, dispatch("GET", "/").status);
        assertEquals(200, dispatch("POST", "/").status);
        assertEquals(200, dispatch("PUT", "/").status);
    }

    @Test
    void doubleSlashIsTreatedAsTheRoot() throws Exception {
        router.add("GET", "/", ok());

        // Absolute-form URI: its raw path is "//", which normalises to the root.
        assertEquals(200, dispatch("GET", "http://localhost//").status);
    }

    @Test
    void unknownRouteIs404() throws Exception {
        router.add("GET", "/films", ok());

        StubExchange exchange = dispatch("GET", "/nope");

        assertEquals(404, exchange.status);
        assertEquals("Route not found", exchange.json().getAsJsonObject("error").get("message").getAsString());
    }

    @Test
    void pathWithDifferentSegmentCountDoesNotMatch() throws Exception {
        router.add("GET", "/films/{filmId}", ok());

        assertEquals(404, dispatch("GET", "/films").status);
        assertEquals(404, dispatch("GET", "/films/1/genres").status);
    }

    @Test
    void wrongMethodIs405WithSortedDeduplicatedAllowHeader() throws Exception {
        router.add("POST", "/films", ok());
        router.add("GET", "/films", ok());
        router.add("GET", "/films/{filmId}", ok());

        StubExchange exchange = dispatch("DELETE", "/films");

        assertEquals(405, exchange.status);
        assertEquals("GET, POST", exchange.header("Allow"));
        assertEquals("Method not allowed", exchange.json().getAsJsonObject("error").get("message").getAsString());
    }

    @Test
    void picksTheRouteWhoseMethodMatchesAmongSeveralPathMatches() throws Exception {
        router.add("GET", "/films/{filmId}", ok());
        router.add("DELETE", "/films/{filmId}", (exchange, parameters) -> Responses.noContent(exchange));

        assertEquals(204, dispatch("DELETE", "/films/5").status);
    }

    // --- path parameters --------------------------------------------------

    @Test
    void capturesPathParameters() throws Exception {
        router.add("GET", "/films/{filmId}/genres/{genreId}", ok());

        dispatch("GET", "/films/12/genres/3");

        assertEquals(Map.of("filmId", "12", "genreId", "3"), seenParameters.get(0));
    }

    @Test
    void decodesPercentEscapesInPathParameters() throws Exception {
        router.add("GET", "/venues/{name}", ok());

        dispatch("GET", "/venues/Main%20Hall");

        assertEquals("Main Hall", seenParameters.get(0).get("name"));
    }

    @Test
    void keepsLiteralPlusSignsInPathParameters() throws Exception {
        router.add("GET", "/venues/{name}", ok());

        dispatch("GET", "/venues/a+b");

        assertEquals("a+b", seenParameters.get(0).get("name"));
    }

    @Test
    void malformedPercentEncodingInPathParameterDoesNotMatch() {
        // A real URI cannot carry this (the JDK server answers 400 first), so test the matcher directly.
        assertNull(Router.matchPath(List.of("films", "{filmId}"), "/films/%zz"));
        assertNull(Router.matchPath(List.of("films", "{filmId}"), "/films/%2"));
    }

    @Test
    void matchPathDecodesAndCapturesValidParameters() {
        assertEquals(Map.of("filmId", "a b"), Router.matchPath(List.of("films", "{filmId}"), "/films/a%20b"));
    }

    @Test
    void emptyPathParameterDoesNotMatch() throws Exception {
        router.add("GET", "/films/{filmId}/genres", ok());

        assertEquals(404, dispatch("GET", "/films//genres").status);
    }

    @Test
    void blankParameterNameNeverMatches() throws Exception {
        router.add("GET", "/films/{}", ok());

        assertEquals(404, dispatch("GET", "/films/1").status);
    }

    @Test
    void segmentThatOnlyStartsWithABraceIsALiteral() throws Exception {
        router.add("GET", "/films/{open", ok());

        assertEquals(404, dispatch("GET", "/films/1").status);
        assertTrue(seenParameters.isEmpty());
    }

    @Test
    void literalSegmentsMustMatchExactly() throws Exception {
        router.add("GET", "/films/all", ok());

        assertEquals(404, dispatch("GET", "/films/some").status);
        assertEquals(200, dispatch("GET", "/films/all").status);
    }

    @Test
    void matchedParametersAreImmutable() throws Exception {
        router.add("GET", "/films/{filmId}", ok());

        dispatch("GET", "/films/1");

        assertThrows(UnsupportedOperationException.class, () -> seenParameters.get(0).put("x", "y"));
    }

    // --- error translation ------------------------------------------------

    @Test
    void apiExceptionBecomesItsStatusAndDetails() throws Exception {
        router.add("GET", "/x", (exchange, parameters) -> {
            throw new ApiException(418, "teapot", List.of("short and stout"));
        });

        StubExchange exchange = dispatch("GET", "/x");

        assertEquals(418, exchange.status);
        assertEquals("short and stout",
                exchange.json().getAsJsonObject("error").getAsJsonArray("details").get(0).getAsString());
    }

    @Test
    void serviceExceptionsAreTranslated() throws Exception {
        router.add("GET", "/missing", (exchange, parameters) -> { throw new FilmNotFoundException(1); });
        router.add("GET", "/invalid", (exchange, parameters) -> {
            throw new ValidationException(List.of("bad"));
        });

        assertEquals(404, dispatch("GET", "/missing").status);
        assertEquals(400, dispatch("GET", "/invalid").status);
    }

    @Test
    void ioExceptionFromAnEndpointPropagatesToTheServer() {
        router.add("GET", "/x", (exchange, parameters) -> { throw new IOException("socket closed"); });

        assertThrows(IOException.class, () -> dispatch("GET", "/x"));
    }

    @Test
    void unexpectedRuntimeExceptionIsLoggedAsHttpUnhandled() throws Exception {
        router.add("GET", "/x", (exchange, parameters) -> {
            throw new IllegalStateException("boom");
        });

        StubExchange exchange = dispatch("GET", "/x");

        assertEquals(500, exchange.status);
        RecordingLogger.Event event = log.only("http.unhandled");
        assertEquals("ERROR", event.level());
        assertEquals("GET", event.context().get("method"));
        assertEquals("/x", event.context().get("path"));
        assertEquals("IllegalStateException", event.context().get("error_type"));
    }

    @Test
    void firstUnmatchedRouteLeavesNoResponseWhenNothingRegistered() throws Exception {
        StubExchange exchange = dispatch("GET", "/anything");

        assertEquals(404, exchange.status);
        assertNull(exchange.header("Allow"));
    }
}
