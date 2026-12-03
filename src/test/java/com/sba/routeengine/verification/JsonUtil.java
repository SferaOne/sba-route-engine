package com.sba.routeengine.verification;

import com.fasterxml.jackson.core.JsonParser;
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
 */
final class JsonUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    private JsonUtil() {
    }

    static JsonNode parse(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            throw new JsonException("Invalid JSON: " + e.getMessage(), e);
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
}
