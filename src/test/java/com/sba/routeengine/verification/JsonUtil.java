package com.sba.routeengine.verification;

import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Strict JSON reader for the verification harness.
 *
 * <p>Floating point numbers are read as exact {@link java.math.BigDecimal} values and duplicate
 * field names inside a single object are rejected, as required by the TASK-001 comparison rules.
 *
 * <p>Exactly one JSON document is read. Trailing content after that document is an error: a valid
 * prefix followed by extra data is not a valid result file, and silently ignoring the tail would
 * report a false match.
 */
final class JsonUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private JsonUtil() {
    }

    static JsonNode parse(String json) {
        try (JsonParser parser = MAPPER.createParser(json)) {
            JsonNode node = MAPPER.readTree(parser);
            if (node == null || node.isMissingNode()) {
                throw new JsonException("Invalid JSON: document is empty");
            }
            if (parser.nextToken() != null) {
                throw new JsonException("Invalid JSON: unexpected content after the first document at "
                        + position(parser.currentLocation()));
            }
            return node;
        } catch (JsonException e) {
            throw e;
        } catch (Exception e) {
            throw new JsonException("Invalid JSON: " + describe(e), e);
        }
    }

    /** Writes a tree back to JSON text; decimals keep the exact value that was read. */
    static String stringify(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (Exception e) {
            throw new JsonException("Cannot serialize JSON: " + e.getMessage(), e);
        }
    }

    static ArrayNode createArrayNode() {
        return MAPPER.createArrayNode();
    }

    static ObjectNode createObjectNode() {
        return MAPPER.createObjectNode();
    }

    private static String describe(Exception e) {
        if (e instanceof JsonProcessingException jpe) {
            String message = jpe.getOriginalMessage();
            return jpe.getLocation() == null ? message : message + " at " + position(jpe.getLocation());
        }
        return String.valueOf(e.getMessage());
    }

    private static String position(JsonLocation location) {
        return location == null ? "unknown position"
                : "line " + location.getLineNr() + ", column " + location.getColumnNr();
    }
}
