# Problem Details (RFC 9457) in this API

RFC 9457 (2023, replaces RFC 7807) is a standard JSON shape for HTTP error
responses. One shape for every error means the website needs one error handler,
and any HTTP tool understands it.

## The fields

```http
HTTP/1.1 400 Bad Request
Content-Type: application/problem+json

{
  "type": "https://rajdurbar.co.uk/problems/invalid-fields",
  "title": "Some details need fixing",
  "status": 400,
  "detail": "Please check the highlighted fields.",
  "instance": "/api/staff/bookings",
  "errors": { "phone": "Please check the phone number, for example 07700 900123." }
}
```

| Member | Rule |
| --- | --- |
| `type` | A URI naming the kind of problem. Stable forever: clients branch on it. It doesn't have to resolve to a page. Omitted means `about:blank`, which says "nothing more than the status code". |
| `title` | Short, the same for every response of that `type`. Not for display logic. |
| `status` | Same as the HTTP status. |
| `detail` | This occurrence, for a human: plain English, what to do next. No internals. |
| `instance` | The request path. Spring fills it in if you leave it null. |
| extensions | Any other member. Ours: `errors` (field → message). |

## Our problem types

Keep this list short; add a type only when a client needs to tell it apart.

| `type` (after `https://rajdurbar.co.uk/problems/`) | Status | `title` | Extras |
| --- | --- | --- | --- |
| `invalid-fields` | 400 | Some details need fixing | `errors` |
| `not-allowed-now` | 400 | That change isn't possible | `errors` (usually `status`) |
| `unreadable` | 400 | We couldn't read that request | |
| `sign-in-needed` | 401 | Please sign in | |
| `not-found` | 404 | Not found | |
| `changed-elsewhere` | 409 | Changed on another device | |
| `too-many-requests` | 429 | Too many requests | `Retry-After` header |
| `about:blank` | 500 | Internal Server Error | nothing else; details only in the log |

## Spring code

Build problems in one place so every controller produces the same shapes:

```java
/** RFC 9457 bodies for this API (see .claude/skills/api-design). */
public final class Problems {

    private static final String BASE = "https://rajdurbar.co.uk/problems/";

    private Problems() {}

    public static ResponseEntity<ProblemDetail> fields(Map<String, String> errors) {
        ProblemDetail pd = of(HttpStatus.BAD_REQUEST, "invalid-fields", "Some details need fixing",
                "Please check the highlighted fields.");
        pd.setProperty("errors", errors);
        return respond(pd);
    }

    public static ResponseEntity<ProblemDetail> notFound(String detail) {
        return respond(of(HttpStatus.NOT_FOUND, "not-found", "Not found", detail));
    }

    public static ResponseEntity<ProblemDetail> changedElsewhere(String detail) {
        return respond(of(HttpStatus.CONFLICT, "changed-elsewhere", "Changed on another device", detail));
    }

    static ProblemDetail of(HttpStatus status, String type, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(BASE + type));
        pd.setTitle(title);
        return pd;
    }

    static ResponseEntity<ProblemDetail> respond(ProblemDetail pd) {
        return ResponseEntity.status(pd.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }
}
```

- Controllers that can fail return `ResponseEntity<?>` (or a common supertype) and call `Problems.*` for failures.
- Spring's own exceptions (malformed JSON, wrong media type, missing parameter): have `ApiErrors` extend `ResponseEntityExceptionHandler`, or set `spring.mvc.problemdetails.enabled=true`, so they come out as problem details too. Override the `detail` text to match our plain-English tone.
- Filters and interceptors (`OriginVerifyFilter`, `StaffAuthInterceptor`, `BookingRateLimitFilter`) run outside MVC, so write the JSON by hand with `Content-Type: application/problem+json` and the same members.
- Unexpected exceptions: a catch-all `@ExceptionHandler(Exception.class)` logs the exception with the request path and returns a 500 `about:blank` with no `detail`.

## Testing

```java
.andExpect(status().isBadRequest())
.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
.andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/invalid-fields")))
.andExpect(jsonPath("$.errors.phone").exists())
```

Assert `type` and the field keys, not the English wording, unless the wording is the point of the test.

## Moving this API over (it isn't on RFC 9457 yet)

Today 400s send `{"errors": {...}}` and other errors send `{"message": "..."}`. The move is safe for an old browser tab if done in this order:

1. API: return problem details, keeping `errors` as is. For a short overlap, also send `message` with the same text as `detail`.
2. Website: read `detail` (falling back to `message`) in `web/src/components/BookingForm.tsx` and the staff screen.
3. Later deploy: stop sending `message`.

Update `ApiIntegrationTest` assertions from `$.message` to `$.detail` and add the content-type check.
