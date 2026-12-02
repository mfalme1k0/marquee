package com.marquee.http;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpContext;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpPrincipal;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/** Minimal in-memory {@link HttpExchange} so HTTP helpers can be unit tested without sockets. */
final class StubExchange extends HttpExchange {

    private final String method;
    private final URI uri;
    private final InputStream requestBody;
    private final Headers requestHeaders = new Headers();
    private final Headers responseHeaders = new Headers();
    private final ByteArrayOutputStream responseBody = new ByteArrayOutputStream();

    int status = -1;
    long responseLength = Long.MIN_VALUE;
    boolean closed;

    StubExchange(String method, String uri, String body) {
        this(method, uri, new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8)));
    }

    StubExchange(String method, String uri, InputStream body) {
        this.method = method;
        this.uri = URI.create(uri);
        this.requestBody = body;
    }

    static StubExchange get(String uri) {
        return new StubExchange("GET", uri, "");
    }

    String bodyText() {
        return responseBody.toString(StandardCharsets.UTF_8);
    }

    JsonObject json() {
        return JsonParser.parseString(bodyText()).getAsJsonObject();
    }

    String header(String name) {
        return responseHeaders.getFirst(name);
    }

    @Override public Headers getRequestHeaders() { return requestHeaders; }
    @Override public Headers getResponseHeaders() { return responseHeaders; }
    @Override public URI getRequestURI() { return uri; }
    @Override public String getRequestMethod() { return method; }
    @Override public HttpContext getHttpContext() { return null; }
    @Override public void close() { closed = true; }
    @Override public InputStream getRequestBody() { return requestBody; }
    @Override public OutputStream getResponseBody() { return responseBody; }

    @Override
    public void sendResponseHeaders(int rCode, long responseLength) {
        this.status = rCode;
        this.responseLength = responseLength;
    }

    @Override public InetSocketAddress getRemoteAddress() { return null; }
    @Override public int getResponseCode() { return status; }
    @Override public InetSocketAddress getLocalAddress() { return null; }
    @Override public String getProtocol() { return "HTTP/1.1"; }
    @Override public Object getAttribute(String name) { return null; }
    @Override public void setAttribute(String name, Object value) { }
    @Override public void setStreams(InputStream i, OutputStream o) { }
    @Override public HttpPrincipal getPrincipal() { return null; }
}
