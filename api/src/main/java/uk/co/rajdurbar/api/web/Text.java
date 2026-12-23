package uk.co.rajdurbar.api.web;

import java.util.Map;

/**
 * Text fields of the content admin requests. A null value keeps {@code current}
 * (PATCH). Values are trimmed. An error goes into {@code errors} under {@code field}.
 */
public final class Text {

    private Text() {}

    /** A field that must have a value. */
    public static String required(String value, String current, int max, String field, String missing,
            Map<String, String> errors) {
        String v = value == null ? current : value.strip();
        if (v == null || v.isEmpty()) {
            errors.put(field, missing);
            return null;
        }
        if (v.length() > max) {
            errors.put(field, "Please keep this under " + max + " characters.");
        }
        return v;
    }

    /** A field that can be empty. {@code ""} clears it. */
    public static String optional(String value, String current, int max, String field, Map<String, String> errors) {
        String v = value == null ? current : value.strip();
        if (v == null || v.isEmpty()) {
            return null;
        }
        if (v.length() > max) {
            errors.put(field, "Please keep this under " + max + " characters.");
        }
        return v;
    }
}
