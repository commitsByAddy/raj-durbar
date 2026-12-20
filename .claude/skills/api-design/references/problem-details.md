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
| `instance` | The request path. Spring does **not** fill it in; `Problems.respond` sets it from the current request. |
| extensions | Any other member. Ours: `errors` (field → message), and `message` (= `detail`) for now; see the end of this file. |

## Our problem types

Keep this list short; add a type only when a client needs to tell it apart.

| `type` (after `https://rajdurbar.co.uk/problems/`) | Status | `title` | Extras |
| --- | --- | --- | --- |
| `invalid-fields` | 400 | Some details need fixing | `errors` |
| `not-allowed-now` | 400 | That change isn't possible | `errors` (usually `status`) |
| `unreadable` | 400 | We couldn't read that request | |
| `sign-in-needed` | 401 | Please sign in | |
| `wrong-password` | 401 | Wrong password | |
| `forbidden` | 403 | Forbidden | (request didn't come through CloudFront) |
| `not-found` | 404 | Not found | |
| `changed-elsewhere` | 409 | Changed on another device | |
| `details-removed` | 409 | Details removed | |
| `too-many-requests` | 429 | Too many requests | `Retry-After` header |
| `about:blank` | 500 | Internal Server Error | nothing else; details only in the log |

Spring's own errors (unknown path 404, wrong method 405, wrong media type 415)
keep Spring's `about:blank` problems; `ApiErrors` adds `instance` and `message`.

## Spring code

It's all in `api/src/main/java/uk/co/rajdurbar/api/web/`:

- **`Problems`**: one method per type above (`Problems.fields(errors)`, `Problems.notFound(detail)`, ...). Controllers return `ResponseEntity<?>` and call these for failures. Add a method here when you add a type, and add the type to the table above.
- **`Problems.write(...)`**: for filters and interceptors (`OriginVerifyFilter`, `BookingRateLimitFilter`, `StaffAuthInterceptor`), which run outside Spring MVC and write the JSON themselves.
- **`ApiErrors`**: extends `ResponseEntityExceptionHandler`, so Spring's own errors come out as problem details; maps bad JSON to `unreadable`; and catches anything unexpected as a 500 with no `detail` (the exception goes to the log).

## Testing

```java
.andExpect(status().isBadRequest())
.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
.andExpect(jsonPath("$.type", is("https://rajdurbar.co.uk/problems/invalid-fields")))
.andExpect(jsonPath("$.errors.phone").exists())
```

Assert `type` and the field keys, not the English wording, unless the wording is the point of the test.

## The `message` member (temporary)

Before RFC 9457 the API sent `{"message": "..."}`. Every problem still carries
`message` (same text as `detail`) so a browser tab loaded before the switch
shows the right text. The website reads `detail` first (`BookingForm.tsx`).
Once that website has been live for a day, remove `message` from `Problems`
and `ApiErrors`, and drop the `message` assertions in tests.
