package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Loads the request and expected result of a scenario, verifying each reference file's SHA-256
 * against the manifest and checking the expected object / key / detail counts.
 *
 * <p>The result shape is validated in one place ({@link #validateResult}), so a file supplied
 * independently for comparison is checked by exactly the same rules as the reference file.
 */
final class ReferencePairLoader {

    private ReferencePairLoader() {
    }

    static ReferencePair load(Path manifestPath) {
        Manifest manifest = ManifestLoader.load(manifestPath);
        JsonNode request = readRequest(manifest.request());
        ArrayNode expected = validateResult(readVerifiedBytes(manifest.expected()), Path.of(manifest.expected().path()));

        Manifest.ExpectedCounts counts = manifest.expectedCounts();
        if (expected.size() != counts.objects()) {
            throw new JsonException("Expected object count " + expected.size() + " != manifest " + counts.objects());
        }
        long uniqueKeys = java.util.stream.StreamSupport.stream(expected.spliterator(), false)
                .map(o -> o.get("key_orig").asText()).distinct().count();
        if (uniqueKeys != counts.uniqueKeyOrig()) {
            throw new JsonException("Unique key_orig count " + uniqueKeys + " != manifest " + counts.uniqueKeyOrig());
        }
        long detailRows = java.util.stream.StreamSupport.stream(expected.spliterator(), false)
                .mapToLong(o -> o.get("detail").size()).sum();
        if (detailRows != counts.detailRows()) {
            throw new JsonException("Detail row count " + detailRows + " != manifest " + counts.detailRows());
        }
        return new ReferencePair(request, expected);
    }

    /** Reads a result file supplied for comparison (no hash check) and validates its shape. */
    static ArrayNode readResult(Path path) {
        return validateResult(readBytes(path), path);
    }

    /** Reads a request file referenced by the manifest, checking its SHA-256 and the entry contract. */
    private static JsonNode readRequest(Manifest.FileRef ref) {
        JsonNode root = parse(readVerifiedBytes(ref), Path.of(ref.path()));
        if (!root.isObject()) {
            throw new JsonException("$: request must be a JSON object, was " + root.getNodeType());
        }
        RequestContract.validate(root);
        return root;
    }

    /**
     * Validates the shape required by the comparison rules: a JSON array of objects, each carrying
     * the {@code key_orig} identity and a {@code detail} array of objects. A valid empty array is
     * accepted. Failures name the source file and the JSON path of the offending value.
     */
    private static ArrayNode validateResult(byte[] bytes, Path source) {
        JsonNode root = parse(bytes, source);
        if (!root.isArray()) {
            throw new JsonException(source + " $: result must be a JSON array, was " + root.getNodeType());
        }
        ArrayNode result = (ArrayNode) root;
        for (int i = 0; i < result.size(); i++) {
            JsonNode object = result.get(i);
            String path = source + " $[" + i + "]";
            if (!object.isObject()) {
                throw new JsonException(path + ": result entry must be a JSON object, was " + object.getNodeType());
            }
            if (!object.hasNonNull("key_orig")) {
                throw new JsonException(path + ".key_orig: missing result identity");
            }
            JsonNode detail = object.get("detail");
            if (detail == null) {
                throw new JsonException(path + ".detail: missing detail array");
            }
            if (!detail.isArray()) {
                throw new JsonException(path + ".detail: detail must be a JSON array, was " + detail.getNodeType());
            }
            for (int d = 0; d < detail.size(); d++) {
                if (!detail.get(d).isObject()) {
                    throw new JsonException(path + ".detail[" + d + "]: detail entry must be a JSON object, was "
                            + detail.get(d).getNodeType());
                }
            }
        }
        return result;
    }

    private static byte[] readVerifiedBytes(Manifest.FileRef ref) {        byte[] bytes = readBytes(Path.of(ref.path()));
        String actual = sha256(bytes);
        if (!actual.equalsIgnoreCase(ref.sha256())) {
            throw new JsonException("SHA-256 mismatch for " + ref.path() + ": expected " + ref.sha256()
                    + " but was " + actual);
        }
        return bytes;
    }

    /**
     * Parses a UTF-8 document and names its source in any parse failure. Syntax errors and repeated
     * field names carry the same file prefix as shape errors, so a diagnostic always points at the
     * file that produced it.
     */
    private static JsonNode parse(byte[] bytes, Path source) {
        try {
            return JsonUtil.parse(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        } catch (JsonException e) {
            throw new JsonException(source + ": " + e.getMessage(), e);
        }
    }

    private static byte[] readBytes(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new JsonException("Cannot read file " + path + ": " + e.getMessage(), e);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception e) {
            throw new JsonException("SHA-256 unavailable: " + e.getMessage(), e);
        }
    }
}
