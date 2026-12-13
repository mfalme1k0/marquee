package com.marquee;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonParser;
import com.marquee.logging.AppLog;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Composition-root tests. They start the real application on an ephemeral port with
 * temporary files, so they never touch port 8080, {@code marquee.db} or {@code marquee.log}.
 */
class MainTest {

    private static final Pattern LISTENING = Pattern.compile("Marquee listening on :(\\d+) \\(logs: (.*)\\)");

    @TempDir
    Path temp;

    private final List<HttpServer> servers = new ArrayList<>();
    private final HttpClient client = HttpClient.newHttpClient();
    private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
    private final PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);

    @BeforeEach
    void resetAppLog() {
        // Main.start installs/upgrades once per process; tests call it repeatedly.
        AppLog.resetForTests();
    }

    @AfterEach
    void stopServers() {
        servers.forEach(server -> server.stop(0));
        System.clearProperty("marquee.port");
        System.clearProperty("marquee.db.path");
        System.clearProperty("marquee.log.path");
        System.clearProperty("marquee.test.property");
    }

    private HttpServer start(Path db, Path log) throws Exception {
        HttpServer server = Main.start(0, db, log, out);
        servers.add(server);
        return server;
    }

    private HttpResponse<String> get(int port, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    // --- configuration helpers -------------------------------------------

    @Test
    void settingPrefersTheEnvironmentVariable() {
        var existing = System.getenv().entrySet().stream().findFirst();
        assumeTrue(existing.isPresent(), "needs at least one environment variable");
        System.setProperty("marquee.test.property", "from-property");

        assertEquals(existing.get().getValue(), Main.setting(existing.get().getKey(), "marquee.test.property"));
    }

    @Test
    void settingFallsBackToTheSystemProperty() {
        System.setProperty("marquee.test.property", "from-property");

        assertEquals("from-property", Main.setting("MARQUEE_TEST_VARIABLE_THAT_IS_NOT_SET", "marquee.test.property"));
    }

    @Test
    void settingIsNullWhenNeitherIsSet() {
        assertNull(Main.setting("MARQUEE_TEST_VARIABLE_THAT_IS_NOT_SET", "marquee.test.property"));
    }

    @Test
    void portDefaultsTo8080WhenNotConfigured() {
        assertEquals(8080, Main.resolvePort(null));
        assertEquals(8080, Main.resolvePort(""));
        assertEquals(8080, Main.resolvePort("   "));
    }

    @Test
    void portIsParsedAndTrimmed() {
        assertEquals(9000, Main.resolvePort("9000"));
        assertEquals(9001, Main.resolvePort(" 9001 "));
        assertEquals(0, Main.resolvePort("0"));
    }

    @Test
    void invalidPortFailsFast() {
        assertThrows(NumberFormatException.class, () -> Main.resolvePort("eighty"));
    }

    // --- start ----------------------------------------------------------------

    @Test
    void startsUnseededServer() throws Exception {
        HttpServer server = start(temp.resolve("app.db"), temp.resolve("app.log"));
        int port = server.getAddress().getPort();

        HttpResponse<String> films = get(port, "/films?per_page=1");

        assertEquals(200, films.statusCode());
        var filmPage = JsonParser.parseString(films.body()).getAsJsonObject();
        assertEquals(0, filmPage.get("total").getAsInt());
        assertTrue(filmPage.getAsJsonArray("films").isEmpty());
    }

    @Test
    void startAnnouncesTheActualPortAndLogFile() throws Exception {
        Path log = temp.resolve("app.log");
        HttpServer server = start(temp.resolve("app.db"), log);

        Matcher announcement = LISTENING.matcher(outBytes.toString(StandardCharsets.UTF_8).trim());
        assertTrue(announcement.matches(), outBytes.toString(StandardCharsets.UTF_8));
        assertEquals(server.getAddress().getPort(), Integer.parseInt(announcement.group(1)));
        assertEquals(log.toString(), announcement.group(2));
    }

    @Test
    void startLogsTheLifecycleToTheLogFile() throws Exception {
        Path log = temp.resolve("app.log");
        HttpServer server = start(temp.resolve("app.db"), log);

        String text = Files.readString(log);
        int starting = text.indexOf("| app.starting |");
        int initialised = text.indexOf("| db.init.succeeded | db=sqlite");
        int listening = text.indexOf("| app.listening | port=" + server.getAddress().getPort());
        assertTrue(starting >= 0 && initialised > starting && listening > initialised, text);
    }

    @Test
    void startSwitchesToTheDualSinkLoggerOnceTheDatabaseIsUp() throws Exception {
        Path db = temp.resolve("app.db");
        HttpServer server = start(db, temp.resolve("app.log"));
        int port = server.getAddress().getPort();

        assertEquals(404, get(port, "/films/999999").statusCode());

        List<String> events = loggedEvents(db);
        assertTrue(events.contains("app.listening"), events.toString());
        assertTrue(events.contains("film.not_found"), events.toString());
        assertFalse(events.contains("app.starting"), "bootstrap events predate the log table");
    }

    @Test
    void startFailsAndLogsWhenTheDatabaseCannotBeInitialised() throws Exception {
        Path log = temp.resolve("app.log");
        Path unusableDatabase = Files.createDirectory(temp.resolve("a-directory"));

        assertThrows(SQLException.class, () -> Main.start(0, unusableDatabase, log, out));

        String text = Files.readString(log);
        // The logger records the concrete class, e.g. the driver's SQLiteException (an SQLException).
        assertTrue(text.matches("(?s).*\\| ERROR \\| db\\.init\\.failed \\| db=sqlite error_type=\\w*SQL\\w*Exception.*"), text);
        assertFalse(text.contains("app.listening"));
        assertEquals("", outBytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void startPropagatesAnIoFailureCreatingTheDatabaseDirectory() throws Exception {
        Path log = temp.resolve("app.log");
        Path regularFile = Files.createFile(temp.resolve("not-a-directory"));

        assertThrows(IOException.class, () -> Main.start(0, regularFile.resolve("app.db"), log, out));

        assertTrue(Files.readString(log).contains("| app.starting |"));
        assertEquals("", outBytes.toString(StandardCharsets.UTF_8));
    }

    // --- main ---------------------------------------------------------------

    @Test
    void mainStartsTheServerFromSystemProperties() throws Exception {
        assumeTrue(System.getenv("PORT") == null
                        && System.getenv("MARQUEE_DB_PATH") == null
                        && System.getenv("MARQUEE_LOG_PATH") == null,
                "environment variables override the system properties this test sets");
        Path log = temp.resolve("main.log");
        System.setProperty("marquee.port", "0");
        System.setProperty("marquee.db.path", temp.resolve("main.db").toString());
        System.setProperty("marquee.log.path", log.toString());
        PrintStream originalOut = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
        try {
            // main() returns while the server keeps running; the shutdown hook stops it when the
            // test JVM exits. It holds no file open (a connection per request), so the temp
            // directory can still be removed.
            Main.main(new String[0]);
        } finally {
            System.setOut(originalOut);
        }

        Matcher announcement = LISTENING.matcher(captured.toString(StandardCharsets.UTF_8).trim());
        assertTrue(announcement.matches(), captured.toString(StandardCharsets.UTF_8));
        assertEquals(200, get(Integer.parseInt(announcement.group(1)), "/genres").statusCode());
        assertTrue(Files.readString(log).contains("| app.listening |"));
    }

    private static List<String> loggedEvents(Path db) throws SQLException {
        List<String> events = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + db.toAbsolutePath());
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT event FROM log_events ORDER BY id")) {
            while (rs.next()) {
                events.add(rs.getString(1));
            }
        }
        return events;
    }
}
