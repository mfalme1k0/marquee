package com.marquee.exceptions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidationExceptionTest {

    @Test
    void hasAFixedMessageAndExposesDetails() {
        ValidationException exception = new ValidationException(List.of("Title is required"));

        assertEquals("Validation failed", exception.getMessage());
        assertEquals(List.of("Title is required"), exception.getDetails());
    }

    @Test
    void rejectsNullDetails() {
        assertThrows(IllegalArgumentException.class, () -> new ValidationException(null));
    }

    @Test
    void rejectsEmptyDetails() {
        assertThrows(IllegalArgumentException.class, () -> new ValidationException(List.of()));
    }

    @Test
    void detailsAreDefensivelyCopiedAndImmutable() {
        List<String> source = new ArrayList<>(List.of("a"));
        ValidationException exception = new ValidationException(source);

        source.add("b");

        assertEquals(List.of("a"), exception.getDetails());
        assertThrows(UnsupportedOperationException.class, () -> exception.getDetails().add("c"));
    }
}
