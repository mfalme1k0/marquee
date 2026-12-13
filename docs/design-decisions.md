# Design Decisions

Record the **why**, not just the what. One entry per decision.

| Topic | Decision | Why | Alternatives considered |
|-------|----------|-----|-------------------------|
| Endpoint structure | One explicit router over a root JDK HTTP context; dynamic segments use `{name}` | Resolving paths before methods distinguishes an unknown route (404) from an unsupported method on a known route (405), without adding a framework. | One context per route; framework router |
| Error format | One envelope: `error.code`, `error.message`, and optional `error.details` | Clients can implement one error parser; validation details remain available without changing other error responses. | Endpoint-specific response shapes |
| Exception mapping | Validation -> 400; typed missing-resource -> 404; duplicate genre -> 409; unexpected repository failures -> 500 | HTTP status translation belongs at the HTTP boundary; services should throw domain/repository exceptions rather than write responses. | Services returning HTTP status codes; catch-all 500 |
| Data model | | | |
| Default page size | Film and screening lists default `per_page` to 10; services cap it at 100 | A stable, bounded page size keeps empty and populated catalogues predictable for clients. | Return all records; default 20 |
| Timestamps | ISO-8601 UTC strings in TEXT columns | | |
| Empty database startup | `initialize()` creates schema/logging tables only; sample fixtures are opt-in through `seed()` | Local application startup and production deployments must not insert demo data implicitly; tests seed only when fixture data is needed. | Auto-seed each new database |
| Screening filter semantics | `GET /screenings?film_id={id}` returns an empty page for any valid positive ID with no screenings, including deleted films | This is a collection query, not a request for the film resource; cascade deletion naturally leaves no matching screenings. | Return 404 when the filtered film is absent |
