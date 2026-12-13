package com.marquee.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;

public final class DatabaseInitializer {

    private final DatabaseManager databaseManager;

    // Creates an initializer using the application's database manager.
    public DatabaseInitializer(DatabaseManager databaseManager) {
        this.databaseManager = Objects.requireNonNull(
                databaseManager, "databaseManager cannot not be null"
        );
    }

    // Initializes the database schema and prepares it for application use.
    public void initialize() throws SQLException, IOException {
        String schemaScript = loadSqlScript("schema.sql");

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);

            try {
                executeSqlScript(connection, schemaScript);
                connection.commit();
            } catch (SQLException | RuntimeException | Error exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }

                throw exception;
            }
        }

        ensureLogInfrastructure();
    }

    private void ensureLogInfrastructure() throws SQLException {
        String createTable = """
            CREATE TABLE IF NOT EXISTS log_events (
                id            INTEGER PRIMARY KEY AUTOINCREMENT,
                occurred_at   TEXT    NOT NULL,
                level         TEXT    NOT NULL,
                event         TEXT    NOT NULL,
                context_json  TEXT    NOT NULL,
                user_id       INTEGER
            )
            """;

        String createIndex = """
            CREATE INDEX IF NOT EXISTS idx_log_events_occurred_at
                ON log_events (occurred_at)
            """;

        try (Connection connection = databaseManager.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(createTable);
            statement.execute(createIndex);
        }
    }

    // Reads the specified SQL resource (e.g., schema.sql or seed.sql) and returns its contents as a string.
    String loadSqlScript(String resourceName) throws IOException {
        try (InputStream inputStream = getClass()
                .getClassLoader()
                .getResourceAsStream(resourceName)) {

            if (inputStream == null) {
                throw new IOException(
                        "Required SQL resource '%s' was not found. ".formatted(resourceName)
                                + "Ensure the file exists in src/main/resources and has the correct filename."
                );
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // Executes each SQL statement in the supplied script (schema.sql or seed.sql)
    private void executeSqlScript(Connection connection, String script) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String sql : script.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
        }
    }

    // Explicitly loads sample data into the initialized database.
    public void seed() throws SQLException, IOException {
        String seedScript = loadSqlScript("seed.sql");

        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);

            try {
                executeSqlScript(connection, seedScript);
                connection.commit();
            } catch (SQLException | RuntimeException | Error exception) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackException) {
                    exception.addSuppressed(rollbackException);
                }

                throw exception;
            }
        }
    }
}