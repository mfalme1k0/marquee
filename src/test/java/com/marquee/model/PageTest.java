package com.marquee.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PageTest {

    @Test
    void rejectsPageBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> new Page<>(0, 10, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Page<>(-1, 10, 0, List.of()));
    }

    @Test
    void rejectsPerPageBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> new Page<>(1, 0, 0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Page<>(1, -5, 0, List.of()));
    }

    @Test
    void acceptsTheSmallestValidPage() {
        Page<String> page = new Page<>(1, 1, 0, List.of());

        assertEquals(1, page.page());
        assertEquals(1, page.perPage());
    }

    @Test
    void nullItemsBecomeAnEmptyList() {
        assertTrue(new Page<String>(1, 10, 0, null).items().isEmpty());
    }

    @Test
    void itemsAreDefensivelyCopiedAndImmutable() {
        List<String> source = new ArrayList<>(List.of("a"));
        Page<String> page = new Page<>(1, 10, 1, source);

        source.add("b");

        assertEquals(List.of("a"), page.items());
        assertThrows(UnsupportedOperationException.class, () -> page.items().add("c"));
    }

    @Test
    void offsetSkipsThePreviousPages() {
        assertEquals(0, new Page<String>(1, 10, 0, List.of()).offset());
        assertEquals(20, new Page<String>(3, 10, 0, List.of()).offset());
        assertEquals(40, Page.offset(5, 10));
    }

    @Test
    void totalPagesRoundsUp() {
        assertEquals(0, new Page<String>(1, 10, 0, List.of()).totalPages());
        assertEquals(1, new Page<String>(1, 10, 10, List.of()).totalPages());
        assertEquals(2, new Page<String>(1, 10, 11, List.of()).totalPages());
        assertEquals(3, new Page<String>(1, 5, 11, List.of()).totalPages());
    }

    @Test
    void toResponseKeepsFieldOrderAndUsesTheGivenCollectionKey() {
        Map<String, Object> body = new Page<>(2, 5, 7, List.of("x", "y")).toResponse("films");

        assertEquals(List.of("page", "per_page", "total", "films"), List.copyOf(body.keySet()));
        assertEquals(2, body.get("page"));
        assertEquals(5, body.get("per_page"));
        assertEquals(7L, body.get("total"));
        assertEquals(List.of("x", "y"), body.get("films"));
    }
}
