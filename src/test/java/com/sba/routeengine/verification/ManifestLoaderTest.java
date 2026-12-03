package com.sba.routeengine.verification;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManifestLoaderTest {

    private static final Path MANIFEST = Path.of("src/test/resources/manifests/TASK-001-first-call.json");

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
}