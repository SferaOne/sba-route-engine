package com.sba.routeengine.verification;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManifestLoaderTest {

    private static final Path MANIFEST = Path.of("src/test/resources/manifests/TASK-001-first-call.json");

    @TempDir
    Path tmp;

    @Test
    void loadsManifestWithSqlCallAndSourceBoundaries() {
        Manifest manifest = ManifestLoader.load(MANIFEST);

        assertEquals("TASK-001-first-call", manifest.scenario());
        assertEquals(0, manifest.vLang());
        assertEquals("fruityloops.fn_get_ratelist_json('2024-04-03'::date, 72, '2'::varchar, 8, 112, 0, ''::varchar)",
                manifest.sqlCall());
        assertEquals("reference/requests/request.json", manifest.request().path());
        assertEquals("reference/expected-results/result.json", manifest.expected().path());
        assertEquals(254, manifest.expectedCounts().objects());
        assertEquals(254, manifest.expectedCounts().uniqueKeyOrig());
        assertEquals(738, manifest.expectedCounts().detailRows());
    }

    /** AC-006: every SQL material the scenario depends on carries its own path, hash and role. */
    @Test
    void recordsProvenanceOfEverySqlInput() {
        Manifest manifest = ManifestLoader.load(MANIFEST);

        Map<String, String> inputs = manifest.inputs().stream()
                .collect(Collectors.toMap(Manifest.Input::path, Manifest.Input::role));
        assertEquals(
                Map.of(
                        "reference/expected-results/prc_rate_tree_202612031324.csv",
                        "input snapshot of prc_rate_tree that the SQL selects from",
                        "reference/sql/fn_get_ratelist_json.sql",
                        "SQL definition of the referenced function"),
                inputs);
        manifest.inputs().forEach(input -> assertEquals(64, input.sha256().length(),
                input.path() + " must record a full SHA-256"));
    }

    @Test
    void rejectsManifestWithoutRecordedInputs() {
        Path noInputs = Path.of("src/test/resources/manifests/invalid-missing-inputs.json");
        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(noInputs));
        assertTrue(e.getMessage().contains("inputs"), e.getMessage());
    }

    @Test
    void rejectsManifestWithMissingField() {
        Path missing = Path.of("src/test/resources/manifests/invalid-missing-field.json");
        assertThrows(JsonException.class, () -> ManifestLoader.load(missing));
    }

    /**
     * Reviewer finding, AC-003: {@code vLang} is a required integer. An object must be rejected,
     * not silently converted to {@code 0}, and the diagnostic must name the manifest and the field.
     */
    @Test
    void rejectsManifestWithObjectInsteadOfIntegerVLang() throws IOException {
        Path file = mutated("vlang-object", "\"vLang\": 0", "\"vLang\": {\"invalid\": true}");

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));

        assertTrue(e.getMessage().contains("vlang-object.json"),
                "the diagnostic must name the manifest file: " + e.getMessage());
        assertTrue(e.getMessage().contains("vLang"),
                "the diagnostic must name the offending field: " + e.getMessage());
    }

    /** The same defect class for a textual value where an integer is required. */
    @Test
    void rejectsManifestWithTextualVLang() throws IOException {
        Path file = mutated("vlang-text", "\"vLang\": 0", "\"vLang\": \"0\"");

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));

        assertTrue(e.getMessage().contains("vLang"), e.getMessage());
    }

    /** AC-003: the required counters are integers as well, so a wrong type must not become 0. */
    @Test
    void rejectsManifestWithNonIntegerExpectedCount() throws IOException {
        Path file = mutated("objects-text", "\"objects\": 254", "\"objects\": \"254\"");

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));

        assertTrue(e.getMessage().contains("expectedCounts.objects"),
                "the diagnostic must name the offending field: " + e.getMessage());
    }

    /** A required string field with a non-string value is a contract violation, not an empty string. */
    @Test
    void rejectsManifestWithNonTextualScenario() throws IOException {
        Path file = mutated("scenario-number", "\"scenario\": \"TASK-001-first-call\"", "\"scenario\": 42");

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));

        assertTrue(e.getMessage().contains("scenario"), e.getMessage());
    }

    /** Every entry of {@code inputs} is an object with its own path, hash and role. */
    @Test
    void rejectsManifestWithNonObjectInputEntry() throws IOException {
        var root = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtil.parse(Files.readString(MANIFEST));
        root.putArray("inputs").add("reference/requests/request.json");
        Path file = tmp.resolve("input-not-object.json");
        Files.writeString(file, JsonUtil.stringify(root));

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));

        assertTrue(e.getMessage().contains("inputs[0]"), e.getMessage());
    }

    /** The manifest is an object; any other root type is a form error. */
    @Test
    void rejectsManifestWithNonObjectRoot() throws IOException {
        Path file = tmp.resolve("array-root.json");
        Files.writeString(file, "[]");

        JsonException e = assertThrows(JsonException.class, () -> ManifestLoader.load(file));

        assertTrue(e.getMessage().contains("array-root.json"),
                "the diagnostic must name the manifest file: " + e.getMessage());
        assertTrue(e.getMessage().contains("$"), e.getMessage());
    }

    /** Writes a copy of the saved manifest with one textual substitution applied. */
    private Path mutated(String name, String from, String to) throws IOException {
        String text = Files.readString(MANIFEST);
        assertTrue(text.contains(from), "the saved manifest must contain: " + from);
        Path file = tmp.resolve(name + ".json");
        Files.writeString(file, text.replace(from, to));
        return file;
    }
}