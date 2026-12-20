---
name: api-design
description: HTTP API design rules for this repo's Spring Boot API (api/), based on Google's API design guide (AIPs) for resources, methods and naming, and RFC 9457 Problem Details for errors. Use whenever adding, changing or reviewing an endpoint, controller, request/response body, status code, error response, pagination or filter under api/, or when the web/ code calls the API, even if the user only says "add an endpoint", "return an error", "list bookings" or "review this controller". Also says where this repo deliberately differs from the vendored java-springboot and spring-boot-testing skills.
---

# API design

Two sources, one each for a different job:

- **Google's API design guide** ([AIPs](https://google.aip.dev/)) for the shape of the API: resources, URLs, standard methods, field names, pagination, compatibility.
- **[RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)** for every error response body. Google has its own error format (AIP-193); we don't use it, because RFC 9457 is the HTTP standard and Spring supports it natively (`ProblemDetail`).

The goal is an API a newcomer can guess: once you've seen one resource, you know how the others behave.

## Before writing code

1. Read the controllers nearby (`api/src/main/java/uk/co/rajdurbar/api/*/`) and match them. Consistency with this codebase beats a rule below if they clash; say so and ask.
2. Check `docs/requirements.md` and `docs/hld.md` for the feature. Endpoints serve a requirement, not the other way round.
3. Find the caller in `web/`. An API change that breaks the website is a bug, even if the API is "more correct".

## Resources and URLs (AIP-121, 122)

- Design around **resources** (nouns), not actions: `/api/staff/bookings`, `/api/staff/bookings/{id}`. Never `/api/getBookings` or `/api/bookings/create`.
- Collections are **plural**. IDs are server-generated UUIDs; don't expose database sequence numbers.
- Path prefixes carry access, not versions: `/api/public/...` (anyone), `/api/staff/...` (signed-in staff, enforced by `StaffWebConfig`), `/api/bookings` (the public booking form). A new staff endpoint goes under `/api/staff/` so the interceptor covers it automatically.
- No `/v1/`. Version only when a breaking change is unavoidable (AIP-180, below); one website and one API ship together.

## Standard methods (AIP-131 to 135)

| Method | HTTP | Success | Notes |
| --- | --- | --- | --- |
| List | `GET /things` | 200 `{"things": [...]}` | Wrap the array in an object so fields like `nextPageToken` can be added later without breaking clients. |
| Get | `GET /things/{id}` | 200 `{"thing": {...}}` or the object | 404 if missing. |
| Create | `POST /things` | 201 + `Location: /things/{id}` + the created resource | Return what was stored (defaults, generated id), not an echo of the request. |
| Update | `PATCH /things/{id}` | 200 + the updated resource | Partial: a field that's absent or `null` is left unchanged. Say in the request record's Javadoc how to clear an optional field (this repo: `""`). |
| Delete | `DELETE /things/{id}` | 204 | Prefer a status change (`CANCELLED`) for anything with history, like bookings. |

**Custom methods (AIP-136)** for actions that don't fit, especially ones with side effects beyond the row (sending an email, charging a card): `POST /things/{id}:confirm` with a body for any options (`{"message": "..."}`). A plain status change with no side effects can stay a `PATCH` of `status`. When a status change starts sending email, move it to a custom method so a retry of an ordinary edit can't send twice.

## Fields (AIP-140, 142)

- JSON field names are `lowerCamelCase`. Records give you this for free.
- Name for the reader, not the column: `partySize`, `table`, not `party_size`, `table_label`.
- Dates `"2026-12-05"` (ISO 8601). Instants with an offset: `"2026-12-03T09:00:00Z"` (RFC 3339). A wall-clock time with no date (opening hours, booking time) is `"HH:mm"` and is UK time; say so in the Javadoc.
- Enums are `UPPER_SNAKE_CASE` strings, never numbers. Reject unknown values with a 400, don't ignore them.
- Booleans read as yes/no questions: `anonymised`, `visible`.
- Money: integer pence or a formatted string, never a float.

## Lists: filtering and pagination (AIP-132, 158, 160)

- Filters are plain query parameters named after the field: `?date=2026-12-05&status=PENDING`. Validate each one; a bad value is a 400 with a field error, not an empty list.
- Every list must be **bounded**. A date filter or "from today" bound is enough for small sets. When a list can grow without limit, add `pageSize` (default and maximum enforced on the server) and `pageToken`, and return `nextPageToken` (empty when done). Tokens are opaque to clients.
- Order is stable and documented (`order by booking_date, booking_time, created_at`); include a unique column last so pages never overlap.

## Errors: RFC 9457 Problem Details

Every 4xx and 5xx body is `application/problem+json`, built with `uk.co.rajdurbar.api.web.Problems` (never a hand-made map). See [references/problem-details.md](references/problem-details.md) for the fields, our problem types, and where the code lives.

| Status | When | Google equivalent |
| --- | --- | --- |
| 400 | Bad input; a field error; a state change that isn't allowed from the current state | `INVALID_ARGUMENT`, `FAILED_PRECONDITION` |
| 401 | Not signed in (or session expired) | `UNAUTHENTICATED` |
| 403 | Signed in but not allowed; failed origin check | `PERMISSION_DENIED` |
| 404 | No such resource, **including a malformed id** (don't reveal which) | `NOT_FOUND` |
| 409 | Someone else changed it first; it already exists | `ABORTED`, `ALREADY_EXISTS` |
| 429 | Rate limited; always send `Retry-After` | `RESOURCE_EXHAUSTED` |
| 500 | Our bug. Generic body; details go to the log only | `INTERNAL` |

- `detail` is written for the person using the website: plain English, says what to do next ("Please refresh and try again."). Never put SQL, class names, stack traces or guest data in it.
- Field errors go in the `errors` extension member, `{"field": "message"}`, using the request's field names, so the form can put each message next to its input.
- Clients branch on `type` (and status), never on the wording of `title` or `detail`.

## Concurrency and retries (AIP-154, 155)

- Two staff devices can edit the same booking. Updates are conditional on what the client read (this repo: `where status = :expected`; an `etag`/`If-Match` header is the general form). A lost race is a 409 with a "refresh and try again" `detail`.
- `GET`, `PUT`, `DELETE` must be safe to retry. A `POST` that creates something or sends email isn't; if clients may retry it (the tablet on bad Wi-Fi), accept an optional `requestId` and return the original result for a repeat.

## Compatibility (AIP-180)

The website and the API deploy together, but a browser tab can hold the old website for hours. So:

- Adding a field, endpoint, optional parameter or enum value is fine.
- Removing or renaming a field, changing its type or meaning, making an optional field required, or changing a status code is **breaking**. Do it in two steps: add the new thing, ship the website using it, then remove the old one in a later deploy.

## Security and privacy

- Every endpoint is either under `/api/staff/` (signed in) or deliberately public; say which in the controller's Javadoc.
- Bound every input: string lengths, party sizes, list sizes, page sizes. The database has matching `check` constraints as a second line.
- Never log guest names, emails, phones or notes (`hld.md` 3.4). Log ids, dates, counts.
- Don't return more than the screen needs. Public endpoints never return guest data.

## Where this repo differs from the vendored skills

`java-springboot` and `spring-boot-testing` (in `.claude/skills/`, copied unchanged from upstream) are written for typical Spring apps. Here:

- **Data access is `JdbcClient` with SQL in `*Repository` classes**, not JPA or Spring Data. Ignore their JPA, `@Entity`, `@DataJpaTest`, N+1 and open-in-view advice.
- **No service layer yet.** Controllers call `*Rules` (validation) and `*Repository` directly. Add a service only when a use case spans several repositories or needs a transaction; then `@Transactional` goes there.
- **Validation is hand-written in `BookingRules` / `StaffBookingRules`**, not Bean Validation, because the online rules mirror `web/src/lib/booking.ts` case for case (see `BookingRulesTest`). Keep returning `{"field": "message"}` maps from the rules; the controller wraps them in a problem detail.
- **Build is Gradle:** `./gradlew test` from `api/`. Ignore Maven, Failsafe and Jacoco instructions.
- **Integration tests** live in `ApiIntegrationTest` (classic `MockMvc`, Testcontainers PostgreSQL). They're skipped without Docker and run in CI, so say which tests actually ran.

## Review checklist

- [ ] Nouns and plural collections; standard method and status code from the tables above
- [ ] Every error body is a problem detail; field errors under `errors`; no internals in `detail`
- [ ] Every input bounded; every list bounded and stably ordered
- [ ] Staff endpoints under `/api/staff/`; no guest data in logs
- [ ] Not breaking for an old website tab (or done in two steps)
- [ ] `./gradlew test` passes; integration tests added for new endpoints
