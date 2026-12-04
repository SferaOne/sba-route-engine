package com.sba.routeengine.verification;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferencePairLoaderTest {

    private static final Path MANIFEST = Path.of("src/test/resources/manifests/TASK-001-first-call.json");

    @TempDir
    Path tmp;

    /** Synthetic result file written for shape-validation tests; the reference files are never touched. */
    private Path resultFile(String name, String json) throws IOException {
        Path file = tmp.resolve(name);
        Files.writeString(file, json);
        return file;
    }

    @Test
    void loadsPairAndVerifiesHashesAndCounts() {
        ReferencePair pair = ReferencePairLoader.load(MANIFEST);

        assertEquals(254, pair.expected().size());
        long uniqueKeys = java.util.stream.StreamSupport.stream(pair.expected().spliterator(), false)
                .map(o -> o.get("key_orig").asText()).distinct().count();
        assertEquals(254, uniqueKeys);
        long detailRows = java.util.stream.StreamSupport.stream(pair.expected().spliterator(), false)
                .mapToLong(o -> o.get("detail").size())
                .sum();
        assertEquals(738, detailRows);
        assertTrue(pair.request().isObject());
        assertEquals("2024-04-03", pair.request().get("on_date").asText());
    }

    @Test
    void rejectsTamperedFileByHash() {
        Path tampered = Path.of("src/test/resources/manifests/tampered-hash.json");
        JsonException e = assertThrows(JsonException.class, () -> ReferencePairLoader.load(tampered));
        assertTrue(e.getMessage().contains("SHA-256 mismatch"), e.getMessage());
    }

    @Test
    void rejectsMissingFile() {
        Path missing = Path.of("src/test/resources/manifests/missing-file.json");
        JsonException e = assertThrows(JsonException.class, () -> ReferencePairLoader.load(missing));
        assertTrue(e.getMessage().contains("Cannot read file"), e.getMessage());
    }

    /**
     * Invalid UTF-8 must not be silently replaced with U+FFFD. A lenient decode turns a corrupt
     * byte into a valid replacement character, which can make a damaged file look equal to a
     * reference that legitimately contains U+FFFD. The read must fail and name the source file.
     */
    @Test
    void rejectsActualFileWithInvalidUtf8() throws IOException {
        byte[] reference = Files.readAllBytes(Path.of("reference/expected-results/result.json"));
        int title = indexOf(reference, "\"title\": \"".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        int valueStart = title + "\"title\": \"".length();

        byte[] corrupted = reference.clone();
        corrupted[valueStart] = (byte) 0xFF; // not valid in UTF-8, would decode to U+FFFD if lenient

        Path file = tmp.resolve("invalid-utf8.json");
        Files.write(file, corrupted);

        JsonException e = assertThrows(JsonException.class, () -> ReferencePairLoader.readResult(file));
        assertTrue(e.getMessage().contains("invalid-utf8.json"),
                "a decode error must name its source file: " + e.getMessage());
    }

    /** A corrupted request file must be rejected for the same reason. */
    @Test
    void rejectsRequestFileWithInvalidUtf8() throws IOException {
        byte[] reference = Files.readAllBytes(Path.of("reference/requests/request.json"));
        byte[] corrupted = reference.clone();
        int place = indexOf(corrupted, "\"place_from\"".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        corrupted[place + 1] = (byte) 0xFE;

        Path file = tmp.resolve("broken-request.json");
        Files.write(file, corrupted);

        JsonException e = assertThrows(JsonException.class, () -> JsonUtil.parseStrict(corrupted, file));
        assertTrue(e.getMessage().contains("broken-request.json"), e.getMessage());
    }

    /** A malformed manifest must name the manifest file, not only the parser position. */
    @Test
    void rejectsMalformedManifestAndNamesTheFile() throws IOException {
        Path file = tmp.resolve("broken-manifest.json");
        Files.writeString(file, "{");

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));
        assertTrue(e.getMessage().contains("broken-manifest.json"),
                "a manifest parse error must name the manifest: " + e.getMessage());
    }

    private static int indexOf(byte[] haystack, byte[] needle) {
        outer:
        for (int i = 0; i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        throw new IllegalStateException("marker not found in reference file");
    }
}