package uk.co.rajdurbar.api.web;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Every error body in this API: RFC 9457 problem details
 * ({@code application/problem+json}). Types and wording rules are in
 * {@code .claude/skills/api-design/references/problem-details.md}.
 *
 * <p>Each body also carries {@code message} (same text as {@code detail}) so a
 * website tab loaded before this change still shows the right text. Remove it
 * once a deploy of the website that reads {@code detail} has been live a day.
 */
public final class Problems {

    public static final String BASE = "https://rajdurbar.co.uk/problems/";

    private Problems() {}

    /** 400 with a message per field, for the form to show next to each input. */
    public static ResponseEntity<ProblemDetail> fields(Map<String, String> errors) {
        ProblemDetail pd = of(HttpStatus.BAD_REQUEST, "invalid-fields", "Some details need fixing",
                "Please check the highlighted fields.");
        pd.setProperty("errors", errors);
        return respond(pd);
    }

    /** 400: valid input, but not possible from the resource's current state. */
    public static ResponseEntity<ProblemDetail> notAllowedNow(String field, String detail) {
        ProblemDetail pd = of(HttpStatus.BAD_REQUEST, "not-allowed-now", "That change isn't possible", detail);
        pd.setProperty("errors", Map.of(field, detail));
        return respond(pd);
    }

    public static ResponseEntity<ProblemDetail> notFound(String detail) {
        return respond(of(HttpStatus.NOT_FOUND, "not-found", "Not found", detail));
    }

    /** 409: another device changed it after this client read it. Refresh and retry. */
    public static ResponseEntity<ProblemDetail> changedElsewhere(String detail) {
        return respond(of(HttpStatus.CONFLICT, "changed-elsewhere", "Changed on another device", detail));
    }

    /** 409: the guest's details were removed (12 months on), so it can't be changed. */
    public static ResponseEntity<ProblemDetail> detailsRemoved(String detail) {
        return respond(of(HttpStatus.CONFLICT, "details-removed", "Details removed", detail));
    }

    public static ResponseEntity<ProblemDetail> wrongPassword(String detail) {
        return respond(of(HttpStatus.UNAUTHORIZED, "wrong-password", "Wrong password", detail));
    }

    /** 429 with {@code Retry-After}. */
    public static ResponseEntity<ProblemDetail> tooManyRequests(long retryAfterSeconds, String detail) {
        ResponseEntity<ProblemDetail> problem = respond(
                of(HttpStatus.TOO_MANY_REQUESTS, "too-many-requests", "Too many requests", detail));
        return ResponseEntity.status(problem.getStatusCode()).headers(problem.getHeaders())
                .header("Retry-After", String.valueOf(retryAfterSeconds)).body(problem.getBody());
    }

    public static ProblemDetail of(HttpStatus status, String type, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(BASE + type));
        pd.setTitle(title);
        pd.setProperty("message", detail);
        return pd;
    }

    /** Sends the problem, with {@code instance} set to the request path (Spring doesn't fill it in). */
    public static ResponseEntity<ProblemDetail> respond(ProblemDetail pd) {
        if (pd.getInstance() == null
                && RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            pd.setInstance(URI.create(RequestPaths.of(attrs.getRequest())));
        }
        return ResponseEntity.status(pd.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }

    /**
     * For filters and interceptors, which run outside Spring MVC's message
     * converters. Only for problems without nested members.
     */
    public static void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
            String type, String title, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"type\":" + json(BASE + type) + ",\"title\":" + json(title)
                + ",\"status\":" + status.value() + ",\"detail\":" + json(detail)
                + ",\"instance\":" + json(RequestPaths.of(request)) + ",\"message\":" + json(detail) + "}");
    }

    /** A JSON string literal. */
    static String json(String s) {
        StringBuilder out = new StringBuilder(s.length() + 2).append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }
}
