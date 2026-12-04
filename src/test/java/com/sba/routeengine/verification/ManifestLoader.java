package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Loads and validates a scenario manifest from disk. */
final class ManifestLoader {

    private ManifestLoader() {
    }

    static Manifest load(Path manifestPath) {
        JsonNode root = readTree(manifestPath);
        try {
            JsonNode request = require(root, "request");
            JsonNode expected = require(root, "expected");
            JsonNode source = require(root, "source");
            JsonNode counts = require(root, "expectedCounts");
            return new Manifest(
                    require(root, "scenario").asText(),
                    require(root, "vLang").asInt(),
                    require(root, "sqlCall").asText(),
                    new Manifest.FileRef(require(request, "path").asText(), require(request, "sha256").asText()),
                    new Manifest.FileRef(require(expected, "path").asText(), require(expected, "sha256").asText()),
                    readInputs(require(root, "inputs")),
                    new Manifest.Source(
                            require(source, "origin").asText(),
                            require(source, "boundaries").asText(),
                            require(source, "openQuestions").asText()),
                    new Manifest.ExpectedCounts(
                            require(counts, "objects").asInt(),
                            require(counts, "uniqueKeyOrig").asInt(),
                            require(counts, "detailRows").asInt()));
        } catch (RuntimeException e) {
            throw new JsonException("Invalid manifest " + manifestPath + ": " + e.getMessage(), e);
        }
    }

    private static List<Manifest.Input> readInputs(JsonNode node) {
        if (!node.isArray()) {
            throw new JsonException("'inputs' must be a JSON array, was " + node.getNodeType());
        }
        List<Manifest.Input> inputs = new ArrayList<>();
        for (int i = 0; i < node.size(); i++) {
            JsonNode input = node.get(i);
            inputs.add(new Manifest.Input(
                    require(input, "path").asText(),
                    require(input, "sha256").asText(),
                    require(input, "role").asText()));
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

    private static JsonNode require(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null) {
            throw new JsonException("Missing field '" + field + "'");
        }
        return value;
    }
}
