# Marquee

A shared film screening catalogue exposed as an HTTP + JSON API. One database,
many readers and writers, no more spreadsheets floating between laptops.

**Stack:** Java 21, Maven, `com.sun.net.httpserver` (no framework), SQLite via JDBC (no ORM), Gson for JSON.

## Contents

- [Getting started](#getting-started)
- [Configuration](#configuration)
- [API overview](#api-overview)
  - [Films](#films) · [Genres](#genres) · [Screenings](#screenings)
  - [Conventions](#conventions) · [Errors](#errors) · [Examples](#examples)
- [Logging](#logging)
- [Testing](#testing)
- [Architecture](#architecture)
- [Documentation](#documentation)
- [Team](#team) · [Contributing](#contributing)

## Getting started

Requirements: JDK 21+, Maven 3.9+.

```bash
mvn -B verify                 # build + run tests
java -jar target/marquee.jar  # start the server on :8080 (set PORT to change)
curl http://localhost:8080/films
```

On startup the server prints its log lines to the terminal (stderr), ending with
`app.listening | port=8080`. If you see nothing, the server has not started yet or
has failed. See [Logging](#logging).

The database file (`marquee.db`, in the directory you start the app from) is created
and the schema applied on first run. **The application starts with an empty catalogue**:
`DatabaseInitializer.initialize()` creates tables and logging infrastructure but does not
insert sample rows. The server does not call `seed()` automatically. To load the bundled
sample fixtures for local review or testing, first stop the server, then run these commands
from the project root (the first inserts the fixtures; the second verifies them):

```bash
sqlite3 marquee.db < src/main/resources/seed.sql
curl 'http://localhost:8080/films?page=1'
```

If `MARQUEE_DB_PATH` is configured, use that database file instead of `marquee.db`. In
PowerShell, the equivalent seed command is `sqlite3 marquee.db ".read src/main/resources/seed.sql"`.
The seed script is idempotent and preserves existing rows, inserting only missing fixtures.
For setup code, call `new DatabaseInitializer(databaseManager).seed()` after `initialize()`.
Deleting `marquee.db` and restarting returns the app to an empty catalogue (and permanently
deletes any data stored in that local database file).


> Java 21+ may print `WARNING: A restricted method in java.lang.System has been called`
> from the SQLite driver. It is harmless. Add `--enable-native-access=ALL-UNNAMED`
> to the `java` command to silence it.

## Configuration

All settings are optional environment variables. Each can also be given as a Java system
property (`java -Dmarquee.port=9000 -jar ...`), which is used when the variable is not set.

| Variable | System property | Default | Purpose |
|---|---|---|---|
| `PORT` | `marquee.port` | `8080` | HTTP port to listen on (`0` picks a free port; the one chosen is printed) |
| `MARQUEE_DB_PATH` | `marquee.db.path` | `marquee.db` | Path of the SQLite database file |
| `MARQUEE_LOG_PATH` | `marquee.log.path` | `marquee.log` | Path of the application log file |

```bash
PORT=9000 MARQUEE_DB_PATH=/var/lib/marquee/marquee.db java -jar target/marquee.jar
```

## API overview

Base URL for local development: `http://localhost:8080`. Requests and responses are
JSON (`Content-Type: application/json`). The full reference, with every status code
per endpoint, is in [docs/api.md](docs/api.md).

### Films

| Method | Route | Description | Success |
|---|---|---|---|
| `GET` | `/films` | List films (paginated). List items omit `description`. | `200` |
| `GET` | `/films?title={text}` | Partial, case-insensitive title search | `200` |
| `GET` | `/films?year={year}` | Films released in a year | `200` |
| `GET` | `/films?genre={name}` | Films in a genre, by exact name | `200` |
| `GET` | `/films?genre_id={id}` | Films in a genre, by ID | `200` |
| `POST` | `/films` | Create a film (`title`, `year` required) | `201` |
| `GET` | `/films/{filmId}` | Full film detail, including `description` | `200` |
| `PUT` | `/films/{filmId}` | Update a film; its genres are replaced | `200` |
| `DELETE` | `/films/{filmId}` | Delete a film (its screenings and genre links go with it) | `204` |
| `POST` | `/films/{filmId}/genres` | Assign a genre: body `{"genre_id": 1}` | `201` |
| `DELETE` | `/films/{filmId}/genres/{genreId}` | Remove a genre from a film | `204` |

### Genres

| Method | Route | Description | Success |
|---|---|---|---|
| `GET` | `/genres` | List all genres (a plain JSON array, not paginated) | `200` |
| `POST` | `/genres` | Create a genre: body `{"name": "Drama"}` | `201` |
| `GET` | `/genres/{genreId}` | Read one genre | `200` |
| `PUT` | `/genres/{genreId}` | Rename a genre | `200` |
| `DELETE` | `/genres/{genreId}` | Delete a genre (removed from all films) | `204` |

### Screenings

| Method | Route | Description | Success |
|---|---|---|---|
| `GET` | `/screenings` | List screenings (paginated) | `200` |
| `GET` | `/screenings?film_id={id}` | Screenings of one film; a valid ID with no screenings (including a deleted film) returns an empty page | `200` |
| `GET` | `/screenings?venue={venue}` | Screenings at an exact venue | `200` |
| `GET` | `/screenings?date=YYYY-MM-DD` | Screenings on a calendar date | `200` |
| `POST` | `/screenings` | Create: `film_id`, `venue`, `screening_time` | `201` |
| `GET` | `/screenings/{screeningId}` | Read one screening | `200` |
| `PUT` | `/screenings/{screeningId}` | Replace `film_id`, `venue`, `screening_time` | `200` |
| `DELETE` | `/screenings/{screeningId}` | Delete a screening | `204` |

### Conventions

- **Pagination.** List endpoints take `page` (default `1`) and `per_page` (default `10`,
  maximum `100`) and return `{"page", "per_page", "total", "<films|screenings>": [...]}`.
  A page past the end is an empty list, not an error.
- **One filter at a time.** `GET /films` accepts only one of `title`, `year`, `genre`,
  `genre_id`; `GET /screenings` only one of `film_id`, `venue`, `date`. Combining them,
  repeating a parameter, or using an unknown parameter returns `400`.
- **Validation.**

  | Field | Rule |
  |---|---|
  | Film `title` | 1–255 characters, not blank |
  | Film `year` | 1888 or later |
  | Film `description` | optional, up to 5,000 characters |
  | Genre `name` | required, up to 100 characters, unique |
  | Screening `venue` | required, up to 255 characters |
  | Screening `screening_time` | ISO-8601 UTC timestamp ending in `Z`, e.g. `2026-12-05T19:30:00Z` |

- **Server-owned fields.** IDs and `created_at` are generated by the server. Values sent
  for them are ignored.
- **Field names** are `snake_case` (`film_id`, `per_page`, `screening_time`).

### Errors

Every error uses one envelope. `details` appears when there is more to say, such as
per-field validation messages.

```json
{"error": {"code": 400, "message": "Validation failed", "details": ["Title is required"]}}
```

| Status | Meaning |
|---|---|
| `400` | Malformed JSON or query, invalid ID or pagination, conflicting filters, failed validation |
| `404` | Unknown route, requested film/genre/screening does not exist, or a write references a missing resource; a valid `GET /screenings?film_id={id}` with no matches is an empty `200` page |
| `405` | Route exists but not for that method; the `Allow` header lists the valid ones |
| `409` | Duplicate genre name, or the genre is already assigned to the film |
| `500` | Unexpected server failure; details are logged, never returned |

### Examples

Create a genre, then a film that uses it:

```bash
curl -X POST http://localhost:8080/genres \
  -H 'Content-Type: application/json' -d '{"name":"Mystery"}'
# 201 {"genre_id":11,"name":"Mystery"}

curl -X POST http://localhost:8080/films \
  -H 'Content-Type: application/json' \
  -d '{"title":"Knives Out","year":2019,"genres":[{"genre_id":11}]}'
# 201 {"film_id":16,"title":"Knives Out","year":2019,"created_at":"2026-11-28T18:09:15Z",
#      "genres":[{"genre_id":11,"name":"Mystery"}]}
```

Schedule a screening and find it by date:

```bash
curl -X POST http://localhost:8080/screenings \
  -H 'Content-Type: application/json' \
  -d '{"film_id":16,"venue":"Cinema One","screening_time":"2026-12-05T19:30:00Z"}'
# 201 {"screening_id":16,"film_id":16,"film_title":"Knives Out","venue":"Cinema One",
#      "screening_time":"2026-12-05T19:30:00Z"}

curl 'http://localhost:8080/screenings?date=2026-12-05'
# 200 {"page":1,"per_page":10,"total":1,"screenings":[{...}]}
```

Browse and filter:

```bash
curl 'http://localhost:8080/films?page=2&per_page=5'
curl 'http://localhost:8080/films?genre=Action&per_page=1'
curl 'http://localhost:8080/films?title=invisible'
curl 'http://localhost:8080/screenings?film_id=1'
```

Assign and remove a genre on an existing film:

```bash
curl -X POST http://localhost:8080/films/16/genres \
  -H 'Content-Type: application/json' -d '{"genre_id":5}'      # 201 {"film_id":16,"genre_id":5}
curl -X DELETE http://localhost:8080/films/16/genres/5          # 204
```

A validation error:

```bash
curl -X POST http://localhost:8080/films \
  -H 'Content-Type: application/json' -d '{"title":"","year":1800}'
# 400 {"error":{"code":400,"message":"Validation failed",
#      "details":["Title is required","Year must not be earlier than 1888"]}}
```

## Logging

Every notable event (a film created, a request rejected, a record not found, startup
and database failures) is recorded as a structured event in **three places**:

| Sink | Where | Good for |
|---|---|---|
| Console | stderr, in the terminal that started the server | Seeing that the server started, or why it didn't |
| Log file | `marquee.log` (override with `MARQUEE_LOG_PATH`), append-only | A permanent trail, `tail -f marquee.log` |
| Database | `log_events` table in the same SQLite file | Querying with SQL |

A log line looks like:

```
2026-11-28T18:09:15Z | WARN  | film.not_found | film_id=999999
```

Startup failures happen before the `log_events` table exists, so they only reach the
console and the file. Logging never breaks a request: if any sink fails, the other
sinks keep working and a `logging.failure` event is recorded.

Query the database sink:

```bash
sqlite3 marquee.db "SELECT occurred_at, level, event, context_json
                    FROM log_events ORDER BY id DESC LIMIT 10;"
```

<details>
<summary>Event reference</summary>

| Event | Level | When |
|---|---|---|
| `app.starting`, `db.init.succeeded`, `app.listening` | INFO | Startup |
| `db.init.failed` | ERROR | The database could not be initialised; the process exits |
| `film.created`, `film.updated`, `film.deleted` | INFO | A film was written |
| `film.genre.assigned`, `film.genre.removed` | INFO | A genre link changed |
| `genre.created`, `genre.updated`, `genre.deleted` | INFO | A genre was written |
| `screening.created`, `screening.updated`, `screening.deleted` | INFO | A screening was written |
| `*.create.rejected`, `*.update.rejected` | WARN | Validation failed or a referenced record does not exist |
| `*.not_found`, `*.delete.not_found` | WARN | The requested record does not exist |
| `film.genre.assign.rejected`, `film.genre.remove.rejected` | WARN | Genre already assigned / not assigned |
| `logging.failure` | ERROR | A log sink failed or an event had no name |

Successful reads are not logged. Fields named `password`, `password_hash` and similar
are redacted, and line breaks in values are escaped so a request cannot forge log lines.

</details>

## Testing

```bash
mvn -B verify                                        # everything, plus a JaCoCo coverage report
mvn -B test -Dtest=ApiIntegrationTest                # one class
mvn -B test -Dtest=AppLoggerImplTest                 # the logger
```

Tests use temporary SQLite databases and an ephemeral port, so they need no running
server and never touch your `marquee.db`. Coverage report: `target/site/jacoco/index.html`.
Line and branch coverage are both 100%; if you add code, add tests with it, and check the
report for anything the new code leaves uncovered.

| Layer | What is tested |
|---|---|
| Models, services | Unit tests with in-memory fake repositories, including the log events each operation emits |
| Repositories, database | Real SQLite in a temp directory: SQL, constraints, cascades, schema bootstrap |
| Logging | Line format, redaction, escaping, all three sinks and their failure paths, concurrency |
| HTTP | `ApiIntegrationTest` and `LoggingIntegrationTest` start the real server and call it over HTTP |

See also the [API test collection](api-tests/README.md).

## Architecture

```
handler  ->  service  ->  repository  ->  SQLite
(HTTP)       (rules)       (SQL)
```

Each layer only calls the one below it. See the `package-info.java` in each package.

```
src/main/java/com/marquee/
  handler/     HTTP in/out
  service/     validation and business rules
  repository/  SQL
  model/       shared data types
  http/        router, JSON parsing, error envelope
  db/          connection + schema bootstrap
  logging/     structured event logger (console + file + database)
src/main/resources/
  schema.sql   tables and indexes
  seed.sql     optional sample data, inserted only when seed() is called explicitly
api-tests/     API test collection
docs/          API reference, design decisions, ER diagram
```

## Documentation

- [API reference](docs/api.md)
- [OpenAPI 3.0 specification](docs/openapi.yaml) (import into Swagger UI or Apidog/API Dog)
- [Design decisions](docs/design-decisions.md)
- [ER diagram](docs/er-diagram.md)
- [Test collection](api-tests/README.md)

## Team

| Name           | Role |
|----------------|------|
| Francis Kimani  | Project lead |
| Fidel Shikokoti | Member |
| Jackson Macharia | Member |

## Contributing

Read [CONTRIBUTING.md](CONTRIBUTING.md). Short version: branch, small commits,
pull request, one approving review, green CI, merge.
