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
}