package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Strict structural comparison of two independently supplied JSON responses.
 *
 * <p>Rules (TASK-001): field order and whitespace are insignificant; missing field, null, empty
 * string and zero are distinct; extra fields are differences; numbers are compared exactly in
 * decimal arithmetic with scale insignificant; numeric strings stay strings; array order and
 * multiplicity are significant. Every difference carries a JSON path and a reason.
 */
final class Comparator {

    private Comparator() {
    }

    static List<Difference> compare(JsonNode expected, JsonNode actual) {
        List<Difference> differences = new ArrayList<>();
        compareNode("$", expected, actual, differences);
        return differences;
    }

    private static void compareNode(String path, JsonNode expected, JsonNode actual, List<Difference> out) {
        if (expected == null && actual == null) {
            return;
        }
        if (expected == null) {
            out.add(new Difference(path, "unexpected field present only in actual"));
            return;
        }
        if (actual == null) {
            out.add(new Difference(path, "missing field (absent in actual)"));
            return;
        }
        if (expected.isNumber() && actual.isNumber()) {
            BigDecimal e = expected.decimalValue();
            BigDecimal a = actual.decimalValue();
            if (e.compareTo(a) != 0) {
                out.add(new Difference(path, "number differs: expected " + e.toPlainString() + " but was " + a.toPlainString()));
            }
            return;
        }
        if (expected.getNodeType() != actual.getNodeType()) {
            out.add(new Difference(path, "type differs: expected " + expected.getNodeType() + " but was " + actual.getNodeType()));
            return;
        }
        switch (expected.getNodeType()) {
            case OBJECT -> compareObjects(path, expected, actual, out);
            case ARRAY -> compareArrays(path, expected, actual, out);
            default -> {
                if (!expected.equals(actual)) {
                    out.add(new Difference(path, "value differs: expected " + expected.asText() + " but was " + actual.asText()));
                }
            }
        }
    }

    private static void compareObjects(String path, JsonNode expected, JsonNode actual, List<Difference> out) {
        Iterator<Map.Entry<String, JsonNode>> fields = expected.properties().iterator();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String name = field.getKey();
            compareNode(path + "." + name, field.getValue(), actual.get(name), out);
        }
        for (Map.Entry<String, JsonNode> field : actual.properties()) {
            if (!expected.has(field.getKey())) {
                out.add(new Difference(path + "." + field.getKey(), "unexpected field present only in actual"));
            }
        }
    }

    private static void compareArrays(String path, JsonNode expected, JsonNode actual, List<Difference> out) {
        int size = Math.max(expected.size(), actual.size());
        for (int i = 0; i < size; i++) {
            JsonNode e = i < expected.size() ? expected.get(i) : null;
            JsonNode a = i < actual.size() ? actual.get(i) : null;
            compareNode(path + "[" + i + "]", e, a, out);
        }
    }
}