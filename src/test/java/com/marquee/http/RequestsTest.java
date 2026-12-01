package com.marquee.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RequestsTest {

    private static Map<String, String> query(String uri) {
        return Requests.queryParameters(StubExchange.get(uri));
    }

    private static void assertBadRequest(String expectedMessage, Runnable action) {
        ApiException exception = assertThrows(ApiException.class, action::run);
        assertEquals(400, exception.statusCode());
        assertEquals(expectedMessage, exception.getMessage());
    }

    // --- queryParameters ----------------------------------------------------

    @Test
    void noQueryStringGivesNoParameters() {
        assertTrue(query("/films").isEmpty());
    }

    @Test
    void emptyQueryStringGivesNoParameters() {
        assertTrue(query("/films?").isEmpty());
    }

    @Test
    void parsesKeyValuePairs() {
        assertEquals(Map.of("page", "2", "per_page", "5"), query("/films?page=2&per_page=5"));
    }

    @Test
    void skipsEmptyPairs() {
        assertEquals(Map.of("a", "1", "b", "2"), query("/films?a=1&&b=2&"));
    }

    @Test
    void keyWithoutEqualsSignHasEmptyValue() {
        assertEquals(Map.of("flag", ""), query("/films?flag"));
    }

    @Test
    void keepsEverythingAfterTheFirstEqualsSignAsTheValue() {
        assertEquals(Map.of("title", "a=b"), query("/films?title=a=b"));
    }

    @Test
    void decodesPercentEscapesAndPlusSigns() {
        assertEquals(Map.of("title", "the big fight", "q", "a b"), query("/films?title=the%20big%20fight&q=a+b"));
    }

    @Test
    void decodesKeysToo() {
        assertEquals(Map.of("per page", "1"), query("/films?per%20page=1"));
    }

    @Test
    void rejectsRepeatedParameters() {
        assertBadRequest("Query parameter must not be repeated: year",
                () -> query("/films?year=1999&year=2000"));
    }

    @Test
    void rejectsMalformedPercentEncodingInValue() {
        // A real URI cannot carry this (the JDK server answers 400 first), so test the parser directly.
        assertBadRequest("Malformed query string", () -> Requests.parseQuery("title=%zz"));
        assertBadRequest("Malformed query string", () -> Requests.parseQuery("title=%2"));
    }

    @Test
    void rejectsMalformedPercentEncodingInKey() {
        assertBadRequest("Malformed query string", () -> Requests.parseQuery("%zz=1"));
    }

    @Test
    void parseQueryHandlesNullAndEmptyInput() {
        assertTrue(Requests.parseQuery(null).isEmpty());
        assertTrue(Requests.parseQuery("").isEmpty());
    }

    @Test
    void returnedMapIsImmutable() {
        Map<String, String> parameters = query("/films?a=1");

        assertThrows(UnsupportedOperationException.class, () -> parameters.put("b", "2"));
    }

    // --- integer ------------------------------------------------------------

    @Test
    void integerReturnsDefaultWhenAbsent() {
        assertEquals(10, Requests.integer(Map.of(), "per_page", 10));
    }

    @Test
    void integerParsesPresentValue() {
        assertEquals(25, Requests.integer(Map.of("per_page", "25"), "per_page", 10));
        assertEquals(-3, Requests.integer(Map.of("n", "-3"), "n", 0));
    }

    @Test
    void integerRejectsNonNumericValue() {
        assertBadRequest("per_page must be an integer",
                () -> Requests.integer(Map.of("per_page", "many"), "per_page", 10));
    }

    @Test
    void integerRejectsEmptyAndFractionalValues() {
        assertBadRequest("page must be an integer", () -> Requests.integer(Map.of("page", ""), "page", 1));
        assertBadRequest("page must be an integer", () -> Requests.integer(Map.of("page", "1.5"), "page", 1));
    }

    // --- positiveLong -------------------------------------------------------

    @Test
    void positiveLongParsesPositiveValues() {
        assertEquals(1L, Requests.positiveLong("1", "filmId"));
        assertEquals(9_000_000_000L, Requests.positiveLong("9000000000", "filmId"));
    }

    @Test
    void positiveLongRejectsZeroAndNegativeValues() {
        assertBadRequest("filmId must be a positive integer", () -> Requests.positiveLong("0", "filmId"));
        assertBadRequest("filmId must be a positive integer", () -> Requests.positiveLong("-4", "filmId"));
    }

    @Test
    void positiveLongRejectsNonNumericAndMissingValues() {
        assertBadRequest("filmId must be a positive integer", () -> Requests.positiveLong("abc", "filmId"));
        assertBadRequest("filmId must be a positive integer", () -> Requests.positiveLong("", "filmId"));
        assertBadRequest("filmId must be a positive integer", () -> Requests.positiveLong(null, "filmId"));
        assertBadRequest("filmId must be a positive integer",
                () -> Requests.positiveLong("99999999999999999999", "filmId"));
    }
}
