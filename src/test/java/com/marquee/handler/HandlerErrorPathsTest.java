package com.marquee.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.marquee.db.DatabaseInitializer;
import com.marquee.db.DatabaseManager;
import com.marquee.db.transactions.TransactionManager;
import com.marquee.http.Router;
import com.marquee.logging.RecordingLogger;
import com.marquee.repository.SqliteFilmRepository;
import com.marquee.repository.SqliteGenreRepository;
import com.marquee.repository.SqliteScreeningRepository;
import com.marquee.service.FilmService;
import com.marquee.service.GenreService;
import com.marquee.service.ScreeningService;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Error and edge paths over HTTP; fixture-dependent cases opt in to sample data explicitly. */
class HandlerErrorPathsTest {

    @TempDir
    Path tempDirectory;

    private HttpServer server;
    private DatabaseInitializer databaseInitializer;
    private HttpClient client;
    private URI baseUri;

    @BeforeEach
    void startApi() throws Exception {
        DatabaseManager databaseManager = new DatabaseManager(tempDirectory.resolve("handlers.db"));
        databaseInitializer = new DatabaseInitializer(databaseManager);
        databaseInitializer.initialize();
        TransactionManager tx = new TransactionManager(databaseManager);
        RecordingLogger log = new RecordingLogger();

        var filmRepository = new SqliteFilmRepository(databaseManager, tx);
        var genreRepository = new SqliteGenreRepository(databaseManager, tx);
        var screeningRepository = new SqliteScreeningRepository(databaseManager, tx);

        Router router = new Router(log);
        new FilmHandler(new FilmService(filmRepository, genreRepository, log)).registerRoutes(router);
        new GenreHandler(new GenreService(genreRepository, log)).registerRoutes(router);
        new ScreeningHandler(new ScreeningService(screeningRepository, filmRepository, log)).registerRoutes(router);

        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", router);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        client = HttpClient.newHttpClient();
        baseUri = URI.create("http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopApi() {
        server.stop(0);
    }

    // --- deleting something that does not exist ---------------------------

    @Test
    void deletingAMissingFilmIs404() throws Exception {
        HttpResponse<String> response = send("DELETE", "/films/999999", null);

        assertEquals(404, response.statusCode());
        assertEquals("Film 999999 not found", errorMessage(response));
    }

    @Test
    void deletingAMissingGenreIs404() throws Exception {
        HttpResponse<String> response = send("DELETE", "/genres/999999", null);

        assertEquals(404, response.statusCode());
        assertEquals("Genre 999999 not found", errorMessage(response));
    }

    @Test
    void deletingAMissingScreeningIs404() throws Exception {
        HttpResponse<String> response = send("DELETE", "/screenings/999999", null);

        assertEquals(404, response.statusCode());
        assertEquals("Screening 999999 not found", errorMessage(response));
    }

    // --- listing -----------------------------------------------------------

    @Test
    void listingScreeningsWithoutFiltersReturnsAPage() throws Exception {
        databaseInitializer.seed();
        HttpResponse<String> response = send("GET", "/screenings?per_page=2", null);

        assertEquals(200, response.statusCode());
        JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(2, body.getAsJsonArray("screenings").size());
        assertTrue(body.get("total").getAsLong() >= 2);
    }

    @Test
    void unknownFilmQueryParameterIs400() throws Exception {
        HttpResponse<String> response = send("GET", "/films?director=nolan", null);

        assertEquals(400, response.statusCode());
        assertEquals("Unsupported query parameter: director", errorMessage(response));
    }

    @Test
    void unknownScreeningQueryParameterIs400() throws Exception {
        HttpResponse<String> response = send("GET", "/screenings?city=nairobi", null);

        assertEquals(400, response.statusCode());
        assertEquals("Unsupported query parameter: city", errorMessage(response));
    }

    // --- assigning genres ---------------------------------------------------

    @Test
    void assigningAGenreWithoutGenreIdIs400() throws Exception {
        HttpResponse<String> response = send("POST", "/films/1/genres", "{}");

        assertEquals(400, response.statusCode());
        assertEquals("genre_id must be a positive integer", errorMessage(response));
    }

    @Test
    void assigningAGenreWithZeroGenreIdIs400() throws Exception {
        assertEquals(400, send("POST", "/films/1/genres", "{\"genre_id\":0}").statusCode());
    }

    @Test
    void assigningAGenreWithNegativeGenreIdIs400() throws Exception {
        assertEquals(400, send("POST", "/films/1/genres", "{\"genre_id\":-3}").statusCode());
    }

    private static String errorMessage(HttpResponse<String> response) {
        return JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("error").get("message").getAsString();
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(baseUri.resolve(path));
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
