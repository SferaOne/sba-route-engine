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
}