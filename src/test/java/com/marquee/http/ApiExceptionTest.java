package com.marquee.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ApiExceptionTest {

    @Test
    void exposesStatusMessageAndDetails() {
        ApiException exception = new ApiException(422, "Nope", List.of("a", "b"));

        assertEquals(422, exception.statusCode());
        assertEquals("Nope", exception.getMessage());
        assertEquals(List.of("a", "b"), exception.details());
    }

    @Test
    void twoArgumentConstructorHasNoDetails() {
        assertTrue(new ApiException(400, "Bad").details().isEmpty());
    }

    @Test
    void nullDetailsBecomeEmpty() {
        assertTrue(new ApiException(400, "Bad", null).details().isEmpty());
    }

    @Test
    void detailsAreDefensivelyCopiedAndImmutable() {
        List<String> source = new ArrayList<>(List.of("a"));
        ApiException exception = new ApiException(400, "Bad", source);

        source.add("b");

        assertEquals(List.of("a"), exception.details());
        assertThrows(UnsupportedOperationException.class, () -> exception.details().add("c"));
    }

    @Test
    void acceptsTheBoundariesOfTheErrorRange() {
        assertEquals(400, new ApiException(400, "lowest").statusCode());
        assertEquals(599, new ApiException(599, "highest").statusCode());
    }

    @Test
    void rejectsStatusesBelow400() {
        assertThrows(IllegalArgumentException.class, () -> new ApiException(399, "x"));
        assertThrows(IllegalArgumentException.class, () -> new ApiException(200, "x"));
    }

    @Test
    void rejectsStatusesAbove599() {
        assertThrows(IllegalArgumentException.class, () -> new ApiException(600, "x"));
    }
}
