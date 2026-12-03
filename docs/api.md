# API Reference

Base URL: `http://localhost:8080`. This API starts with an empty catalogue: `DatabaseInitializer.initialize()` creates the schema and logging infrastructure only. Sample rows are inserted only when a caller explicitly invokes `DatabaseInitializer.seed()`; the application startup path does not call it. The examples below use illustrative IDs and records.

All request/response bodies are JSON (`Content-Type: application/json`). IDs and timestamps are server-owned. Film list items omit `description`; film detail/create/update responses include it when non-null. List endpoints return `{ "page": n, "per_page": n, "total": n, "<collection>": [] }`; defaults are page 1 and 10 items, with a maximum page size of 100. A page beyond the end is a successful empty page.

For an importable contract with schemas and operation examples, see [OpenAPI 3.0](openapi.yaml). Import this file into Swagger UI or Apidog (API Dog).

## Films

### `GET /films` — list, paginate, or filter films

Accepts only one of `title`, `year`, `genre`, or `genre_id` per request, optionally with `page` and `per_page`. `title` performs a partial title search; `year` is exact; `genre` is an exact name. Unknown positive genre IDs/names return an empty page.

```http
GET /films?page=1&per_page=10
GET /films?title=knives
GET /films?year=2019
GET /films?genre=Mystery
GET /films?genre_id=8&page=1&per_page=5
```

Example response (`200`; list item descriptions are omitted):

```json
{
  "page": 1,
  "per_page": 10,
  "total": 1,
  "films": [
    {"film_id": 42, "title": "Knives Out", "year": 2019, "created_at": "2026-12-03T10:00:00Z", "genres": [{"genre_id": 8, "name": "Mystery"}]}
  ]
}
```

A new/empty catalogue returns `200` with `total: 0` and `films: []`.

### `POST /films` — create a film

Request:

```json
{"title":"Knives Out","year":2019,"description":"A detective investigates a family patriarch's death.","genres":[{"genre_id":8}]}
```

Response (`201`):

```json
{"film_id":42,"title":"Knives Out","year":2019,"description":"A detective investigates a family patriarch's death.","created_at":"2026-12-03T10:00:00Z","genres":[{"genre_id":8,"name":"Mystery"}]}
```

### `GET /films/{filmId}` — read film detail

Request: `GET /films/42` (no request body).

Response (`200`):

```json
{"film_id":42,"title":"Knives Out","year":2019,"description":"A detective investigates a family patriarch's death.","created_at":"2026-12-03T10:00:00Z","genres":[{"genre_id":8,"name":"Mystery"}]}
```

### `PUT /films/{filmId}` — replace film fields and genre list

Request:

```json
{"title":"Knives Out: Updated Cut","year":2019,"description":"Updated description.","genres":[{"genre_id":8}]}
```

Response (`200`):

```json
{"film_id":42,"title":"Knives Out: Updated Cut","year":2019,"description":"Updated description.","created_at":"2026-12-03T10:00:00Z","genres":[{"genre_id":8,"name":"Mystery"}]}
```

### `DELETE /films/{filmId}` — delete a film

Request: `DELETE /films/42` (no request body).

Response: `204 No Content` (no response body). Associated screenings and film-genre links are removed by database cascade. A later `GET /screenings?film_id=42` returns `200` with an empty page, not `404`.

### `POST /films/{filmId}/genres` — assign a genre

Request:

```json
{"genre_id":8}
```

Response (`201`):

```json
{"film_id":42,"genre_id":8}
```

An already-existing association returns `409`.

### `DELETE /films/{filmId}/genres/{genreId}` — remove a genre association

Request: `DELETE /films/42/genres/8` (no request body).

Response: `204 No Content` (no response body). Removal is idempotent: an already-absent association also returns `204`.

## Genres

### `GET /genres` — list genres

Request: `GET /genres` (no request body).

Response (`200`; plain JSON array):

```json
[{"genre_id":8,"name":"Mystery"},{"genre_id":9,"name":"Drama"}]
```

### `POST /genres` — create a genre

Request:

```json
{"name":"Mystery"}
```

Response (`201`):

```json
{"genre_id":8,"name":"Mystery"}
```

### `GET /genres/{genreId}` — read a genre

Request: `GET /genres/8` (no request body).

Response (`200`):

```json
{"genre_id":8,"name":"Mystery"}
```

### `PUT /genres/{genreId}` — rename a genre

Request:

```json
{"name":"Mystery & Suspense"}
```

Response (`200`):

```json
{"genre_id":8,"name":"Mystery & Suspense"}
```

### `DELETE /genres/{genreId}` — delete a genre

Request: `DELETE /genres/8` (no request body).

Response: `204 No Content` (no response body). The genre is removed from associated films through the database relationship behavior.

## Screenings

### `GET /screenings` — list or filter screenings

Supports pagination and at most one filter: `film_id`, exact `venue`, or calendar `date` (`yyyy-MM-dd`). A valid positive `film_id` with no current screenings returns an empty page even if the film was deleted. This makes the collection query consistent with film-deletion cascades.

```http
GET /screenings?page=1&per_page=10
GET /screenings?film_id=42
GET /screenings?venue=Cinema%20One
GET /screenings?date=2026-12-05
```

Example response (`200`):

```json
{
  "page": 1,
  "per_page": 10,
  "total": 1,
  "screenings": [
    {"screening_id": 91,"film_id": 42,"film_title":"Knives Out","venue":"Cinema One","screening_time":"2026-12-05T19:30:00Z"}
  ]
}
```

Empty/deleted-film filter response (`200`):

```json
{"page":1,"per_page":10,"total":0,"screenings":[]}
```

### `POST /screenings` — create a screening

Request:

```json
{"film_id":42,"venue":"Cinema One","screening_time":"2026-12-05T19:30:00Z"}
```

Response (`201`):

```json
{"screening_id":91,"film_id":42,"film_title":"Knives Out","venue":"Cinema One","screening_time":"2026-12-05T19:30:00Z"}
```

### `GET /screenings/{screeningId}` — read a screening

Request: `GET /screenings/91` (no request body).

Response (`200`):

```json
{"screening_id":91,"film_id":42,"film_title":"Knives Out","venue":"Cinema One","screening_time":"2026-12-05T19:30:00Z"}
```

### `PUT /screenings/{screeningId}` — update a screening

Request:

```json
{"film_id":42,"venue":"Cinema Two","screening_time":"2026-12-06T20:00:00Z"}
```

Response (`200`):

```json
{"screening_id":91,"film_id":42,"film_title":"Knives Out","venue":"Cinema Two","screening_time":"2026-12-06T20:00:00Z"}
```

### `DELETE /screenings/{screeningId}` — delete a screening

Request: `DELETE /screenings/91` (no request body).

Response: `204 No Content` (no response body).

## Validation and errors

Film titles are required (1–255 non-whitespace characters); years must be at least 1888; descriptions are optional and at most 5,000 characters. Genre names are required, at most 100 characters, and unique. Screening venues are required and at most 255 characters; screening times must be ISO-8601 UTC timestamps ending in `Z`.

Errors use one JSON envelope, with `details` present for validation failures:

```json
{"error":{"code":400,"message":"Validation failed","details":["Title is required"]}}
```

`400` covers malformed JSON/query values, invalid IDs/pagination, conflicting filters, and service validation. `404` covers unknown routes or requested resources (but not an empty screening collection for a valid film filter). `405` means the path exists but the method is unsupported and includes an `Allow` header. `409` covers duplicate genre names or duplicate film-genre associations. Unexpected repository/server errors return `500` without internal details.
