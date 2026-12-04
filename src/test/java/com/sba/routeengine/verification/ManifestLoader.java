package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Loads and validates a scenario manifest from disk.
 *
 * <p>Every required value is checked for its JSON type before conversion. The lenient accessors
 * ({@code asInt()}, {@code asText()}) silently turn a wrong type into {@code 0} or {@code ""},
 * which would accept a manifest that violates the scenario contract: {@code "vLang":
 * {"invalid": true}} would become {@code 0} and the scenario would pass with a broken contract.
 *
 * <p>Diagnostics name the manifest file and the JSON path of the offending value.
 */
final class ManifestLoader {

    private ManifestLoader() {
    }

    static Manifest load(Path manifestPath) {
        JsonNode root = readTree(manifestPath);
        try {
            if (!root.isObject()) {
                throw new JsonException("$: manifest must be a JSON object, was " + root.getNodeType());
            }
            JsonNode request = requireObject(root, "request", "$");
            JsonNode expected = requireObject(root, "expected", "$");
            JsonNode source = requireObject(root, "source", "$");
            JsonNode counts = requireObject(root, "expectedCounts", "$");
            return new Manifest(
                    requireText(root, "scenario", "$"),
                    requireInt(root, "vLang", "$"),
                    requireText(root, "sqlCall", "$"),
                    new Manifest.FileRef(
                            requireText(request, "path", "$.request"),
                            requireText(request, "sha256", "$.request")),
                    new Manifest.FileRef(
                            requireText(expected, "path", "$.expected"),
                            requireText(expected, "sha256", "$.expected")),
                    readInputs(require(root, "inputs", "$")),
                    new Manifest.Source(
                            requireText(source, "origin", "$.source"),
                            requireText(source, "boundaries", "$.source"),
                            requireText(source, "openQuestions", "$.source")),
                    new Manifest.ExpectedCounts(
                            requireInt(counts, "objects", "$.expectedCounts"),
                            requireInt(counts, "uniqueKeyOrig", "$.expectedCounts"),
                            requireInt(counts, "detailRows", "$.expectedCounts")));
        } catch (RuntimeException e) {
            throw new JsonException("Invalid manifest " + manifestPath + ": " + e.getMessage(), e);
        }
    }

    private static List<Manifest.Input> readInputs(JsonNode node) {
        if (!node.isArray()) {
            throw new JsonException("$.inputs: must be a JSON array, was " + node.getNodeType());
        }
        List<Manifest.Input> inputs = new ArrayList<>();
        for (int i = 0; i < node.size(); i++) {
            JsonNode input = node.get(i);
            String path = "$.inputs[" + i + "]";
            if (!input.isObject()) {
                throw new JsonException(path + ": must be a JSON object, was " + input.getNodeType());
            }
            inputs.add(new Manifest.Input(
                    requireText(input, "path", path),
                    requireText(input, "sha256", path),
                    requireText(input, "role", path)));
        }
        return inputs;
    }

    /**
     * Reads the manifest as strict UTF-8 and names the manifest file in every failure, including
     * syntax errors, so a substituted manifest is identifiable from the diagnostic alone.
     */
    private static JsonNode readTree(Path path) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (Exception e) {
            throw new JsonException("Cannot read manifest " + path + ": " + e.getMessage(), e);
        }
        return JsonUtil.parseStrict(bytes, path);
    }

    private static JsonNode require(JsonNode node, String field, String path) {
        JsonNode value = node.get(field);
        if (value == null) {
            throw new JsonException(path + "." + field + ": missing required field");
        }
        return value;
    }

    private static JsonNode requireObject(JsonNode node, String field, String path) {
        JsonNode value = require(node, field, path);
        if (!value.isObject()) {
            throw new JsonException(path + "." + field + ": expected OBJECT, was " + value.getNodeType());
        }
        return value;
    }

    private static String requireText(JsonNode node, String field, String path) {
        JsonNode value = require(node, field, path);
        if (!value.isTextual()) {
            throw new JsonException(path + "." + field + ": expected STRING, was " + value.getNodeType());
        }
        return value.textValue();
    }

    private static int requireInt(JsonNode node, String field, String path) {
        JsonNode value = require(node, field, path);
        if (!value.isIntegralNumber() || !value.canConvertToInt()) {
            throw new JsonException(path + "." + field + ": expected INTEGER, was " + value.getNodeType());
        }
        return value.intValue();
    }
}
