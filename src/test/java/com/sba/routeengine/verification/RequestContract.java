package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Entry contract of the saved TASK-001 request, as fixed by the specification: {@code on_date} is
 * an ISO date, {@code place_to}, {@code unit_code} and {@code client_id} are integers,
 * {@code place_from} and {@code token} are strings, and an empty {@code token} is valid.
 * {@code v_lang} is not part of the saved request file; it is scenario metadata in the manifest.
 */
final class RequestContract {

    private enum Kind {
        DATE, INTEGER, STRING
    }

    private static final Map<String, Kind> REQUIRED = new LinkedHashMap<>();

    static {
        REQUIRED.put("on_date", Kind.DATE);
        REQUIRED.put("place_to", Kind.INTEGER);
        REQUIRED.put("place_from", Kind.STRING);
        REQUIRED.put("unit_code", Kind.INTEGER);
        REQUIRED.put("client_id", Kind.INTEGER);
        REQUIRED.put("token", Kind.STRING);
    }

    private RequestContract() {
    }

    static void validate(JsonNode request) {
        REQUIRED.forEach((field, kind) -> check(request, field, kind));
    }

    private static void check(JsonNode request, String field, Kind kind) {
        JsonNode value = request.get(field);
        if (value == null || value.isNull()) {
            throw new JsonException("$." + field + ": missing required " + kind + " field");
        }
        boolean ok = switch (kind) {
            case INTEGER -> value.isIntegralNumber();
            case STRING -> value.isTextual();
            case DATE -> value.isTextual() && isIsoDate(value.textValue());
        };
        if (!ok) {
            throw new JsonException("$." + field + ": expected " + kind + ", was " + value.getNodeType()
                    + (value.isTextual() ? " value \"" + value.textValue() + "\"" : ""));
        }
    }

    private static boolean isIsoDate(String text) {
        try {
            LocalDate.parse(text);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
