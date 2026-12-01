package com.marquee.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.marquee.model.Genre;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {

    private static <T> T read(String body, Class<T> type) {
        return Json.readBody(new StubExchange("POST", "/x", body), type);
    }

    private static void assertMalformed(String body) {
        ApiException exception = assertThrows(ApiException.class, () -> read(body, Genre.class));
        assertEquals(400, exception.statusCode());
        assertEquals("Malformed JSON", exception.getMessage());
    }

    @Test
    void stringifySerialisesObjects() {
        assertEquals("{\"a\":1}", Json.stringify(Map.of("a", 1)));
        assertEquals("[1,2]", Json.stringify(List.of(1, 2)));
    }

    @Test
    void stringifySerialisesNullAsJsonNull() {
        assertEquals("null", Json.stringify(null));
    }

    @Test
    void readsAValidBody() {
        Genre genre = read("{\"name\":\"Drama\"}", Genre.class);

        assertEquals("Drama", genre.name());
    }

    @Test
    void toleratesSurroundingWhitespace() {
        assertEquals("Drama", read("  \n{\"name\":\"Drama\"}\n  ", Genre.class).name());
    }

    @Test
    void emptyBodyIsMalformed() {
        assertMalformed("");
    }

    @Test
    void blankBodyIsMalformed() {
        assertMalformed("   ");
    }

    @Test
    void jsonNullIsMalformed() {
        assertMalformed("null");
    }

    @Test
    void trailingJsonIsMalformed() {
        assertMalformed("{\"name\":\"a\"} {\"name\":\"b\"}");
    }

    @Test
    void trailingGarbageIsMalformed() {
        assertMalformed("{\"name\":\"a\"} oops");
    }

    @Test
    void truncatedJsonIsMalformed() {
        assertMalformed("{\"name\":");
    }

    @Test
    void notJsonAtAllIsMalformed() {
        assertMalformed("name=Drama");
    }

    @Test
    void wrongShapeIsMalformed() {
        assertMalformed("[1,2,3]");
    }

    @Test
    void lenientSyntaxIsRejected() {
        assertMalformed("{name:'Drama'}");
        assertMalformed("{\"name\":\"a\",}");
    }

    @Test
    void unreadableBodyIsMalformed() {
        InputStream failing = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("connection reset");
            }
        };

        ApiException exception = assertThrows(ApiException.class,
                () -> Json.readBody(new StubExchange("POST", "/x", failing), Genre.class));

        assertEquals(400, exception.statusCode());
        assertEquals("Malformed JSON", exception.getMessage());
    }

    @Test
    void decodesBodyAsUtf8() {
        assertEquals("Amélie", read("{\"name\":\"Amélie\"}", Genre.class).name());
    }
}
