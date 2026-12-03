package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonUtilTest {

    @Test
    void readsFloatingPointNumbersAsExactBigDecimal() {
        JsonNode node = JsonUtil.parse("{\"a\": 1.00, \"b\": 0.10000000000000000001}");

        assertTrue(node.get("a").isBigDecimal(), "floating point number must be read as BigDecimal");
        assertEquals(0, new BigDecimal("1.00").compareTo(node.get("a").decimalValue()));
        assertEquals(0, new BigDecimal("0.10000000000000000001").compareTo(node.get("b").decimalValue()));
    }

    @Test
    void rejectsDuplicateFieldNamesInOneObject() {
        assertThrows(JsonException.class, () -> JsonUtil.parse("{\"a\": 1, \"a\": 2}"));
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(JsonException.class, () -> JsonUtil.parse("{not json"));
    }

    /** A valid document followed by another value is not one JSON document and must be rejected. */
    @Test
    void rejectsTrailingContentAfterTheDocument() {
        assertThrows(JsonException.class, () -> JsonUtil.parse("[] {}"));
        assertThrows(JsonException.class, () -> JsonUtil.parse("[1] [2]"));
        assertThrows(JsonException.class, () -> JsonUtil.parse("{\"a\": 1}\nnull"));
    }

    @Test
    void rejectsEmptyDocument() {
        assertThrows(JsonException.class, () -> JsonUtil.parse(""));
        assertThrows(JsonException.class, () -> JsonUtil.parse("   \n\t "));
    }

    /** Whitespace around and inside a single document stays insignificant. */
    @Test
    void acceptsOneDocumentWithSurroundingWhitespace() {
        JsonNode node = JsonUtil.parse("\n  {\"a\": 1}  \t\n");
        assertEquals(1, node.get("a").asInt());
    }
}