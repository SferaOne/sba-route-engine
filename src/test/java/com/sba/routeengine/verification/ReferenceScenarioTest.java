package com.sba.routeengine.verification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end checks over the provided SQL reference pair.
 *
 * <p>Every case below mutates a copy of the saved SQL result and feeds it to the harness as a
 * separate file, exactly the way a reviewer substitutes an actual result. The mutated files are
 * written under {@code build/reference-mutations/} so they can be inspected and re-run. The
 * reference files themselves are never modified.
 */
class ReferenceScenarioTest {

    private static final Path MANIFEST = Path.of("src/test/resources/manifests/TASK-001-first-call.json");
    private static final Path MUTATIONS = Path.of("build/reference-mutations");

    @TempDir
    Path tmp;

    /** Reference result array, loaded through the manifest (hash, counts and shape verified). */
    private static ArrayNode reference() {
        return ReferencePairLoader.load(MANIFEST).expected();
    }

    /** Writes a mutated copy of the reference array and compares it with the reference through the harness. */
    private List<Difference> compareToReference(String name, ArrayNode mutated) throws IOException {
        Files.createDirectories(MUTATIONS);
        Path file = tmp.resolve(name + ".json");
        Files.writeString(file, JsonUtil.stringify(mutated));
        Files.writeString(MUTATIONS.resolve(name + ".json"), Files.readString(file));
        return Harness.compare(MANIFEST, file);
    }

    @Test
    void referenceMatchesItself() throws IOException {
        assertTrue(compareToReference("identical", reference()).isEmpty());
    }

    @Test
    void reformattedReferenceStillMatches() throws IOException {
        ArrayNode reformatted = JsonUtil.createArrayNode();
        for (JsonNode route : reference()) {
            // Same fields, reversed insertion order, and the whole document re-indented on write.
            ObjectNode reversed = JsonUtil.createObjectNode();
            List<String> names = new java.util.ArrayList<>();
            route.fieldNames().forEachRemaining(names::add);
            for (int i = names.size() - 1; i >= 0; i--) {
                reversed.set(names.get(i), route.get(names.get(i)));
            }
            reformatted.add(reversed);
        }
        String compact = new ObjectMapper().writeValueAsString(reformatted);
        assertTrue(compact.indexOf('\n') < 0, "reformatted text must differ from the pretty-printed reference");
        Path file = tmp.resolve("reformatted.json");
        Files.writeString(file, compact);
        assertTrue(Harness.compare(MANIFEST, file).isEmpty(), "whitespace and field order must not matter");
    }

    @Test
    void detectsMoneyMutationByOneCent() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ObjectNode route = (ObjectNode) actual.get(0);
        BigDecimal original = route.get("total").decimalValue();
        route.put("total", original.add(new BigDecimal("0.01")));
        List<Difference> differences = compareToReference("total-plus-0.01", actual);
        assertFalse(differences.isEmpty());
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[0].total")), differences.toString());
    }

    @Test
    void detectsTermMutationByOne() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ObjectNode route = (ObjectNode) actual.get(0);
        int original = route.get("all_time").intValue();
        route.put("all_time", original + 1);
        List<Difference> differences = compareToReference("all-time-plus-1", actual);
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[0].all_time")), differences.toString());
    }

    @Test
    void detectsDateBoundaryMutation() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ObjectNode route = (ObjectNode) actual.get(0);
        String original = route.get("date_to").asText();
        route.put("date_to", java.time.LocalDate.parse(original).minusDays(1).toString());
        List<Difference> differences = compareToReference("date-to-minus-1", actual);
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[0].date_to")), differences.toString());
    }

    @Test
    void detectsDetailOperationTypeMutation() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ObjectNode detail = (ObjectNode) actual.get(0).get("detail").get(0);
        detail.put("type_id", detail.get("type_id").intValue() + 1);
        List<Difference> differences = compareToReference("detail-type-id", actual);
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[0].detail[0].type_id")), differences.toString());
    }

    @Test
    void detectsRemovedDetailRow() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ((ArrayNode) actual.get(0).get("detail")).remove(0);
        List<Difference> differences = compareToReference("detail-row-removed", actual);
        assertFalse(differences.isEmpty());
        assertTrue(differences.stream().allMatch(d -> d.path().startsWith("$[0].detail")), differences.toString());
    }

    @Test
    void detectsDuplicatedRoute() throws IOException {
        ArrayNode actual = reference().deepCopy();
        actual.add(actual.get(0).deepCopy());
        List<Difference> differences = compareToReference("route-duplicated", actual);
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[254]")), differences.toString());
    }

    @Test
    void detectsReplacedKeyOrig() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ((ObjectNode) actual.get(7)).put("key_orig", "replaced-key");
        List<Difference> differences = compareToReference("key-orig-replaced", actual);
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[7].key_orig")), differences.toString());
    }

    @Test
    void detectsReorderedRoutes() throws IOException {
        ArrayNode actual = reference().deepCopy();
        JsonNode tmpNode = actual.get(0);
        actual.set(0, actual.get(1));
        actual.set(1, tmpNode);
        List<Difference> differences = compareToReference("routes-swapped", actual);
        assertFalse(differences.isEmpty());
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[0].key_orig")), differences.toString());
        assertTrue(differences.stream().anyMatch(d -> d.path().equals("$[1].key_orig")), differences.toString());
    }

    @Test
    void detectsReorderedDetailRows() throws IOException {
        ArrayNode actual = reference().deepCopy();
        int route = -1;
        for (int i = 0; i < actual.size(); i++) {
            if (actual.get(i).get("detail").size() > 1) {
                route = i;
                break;
            }
        }
        assertTrue(route >= 0, "the saved result must contain a route with more than one detail row");
        final int position = route;
        ArrayNode detail = (ArrayNode) actual.get(route).get("detail");
        JsonNode first = detail.get(0);
        detail.set(0, detail.get(1));
        detail.set(1, first);
        List<Difference> differences = compareToReference("detail-rows-swapped", actual);
        assertFalse(differences.isEmpty());
        assertTrue(differences.stream().allMatch(d -> d.path().startsWith("$[" + position + "].detail")),
                differences.toString());
    }

    @Test
    void identicalRepetitionsOnBothSidesMatch() throws IOException {
        // Multiplicity is compared per position: the same repeated route on both sides is equal.
        ArrayNode doubled = JsonUtil.createArrayNode();
        doubled.add(reference().get(0).deepCopy());
        doubled.add(reference().get(0).deepCopy());
        ArrayNode referenceCopy = JsonUtil.createArrayNode();
        referenceCopy.add(reference().get(0).deepCopy());
        referenceCopy.add(reference().get(0).deepCopy());
        Path file = tmp.resolve("duplicates.json");
        Files.writeString(file, JsonUtil.stringify(doubled));
        assertTrue(Comparator.compare(referenceCopy, ReferencePairLoader.readResult(file)).isEmpty());
    }

    @Test
    void emptyArrayMatchesEmptyArray() throws IOException {
        Path file = tmp.resolve("empty.json");
        Files.writeString(file, "[]");
        assertTrue(Comparator.compare(JsonUtil.parse("[]"), ReferencePairLoader.readResult(file)).isEmpty());
    }

    @Test
    void emptyArrayDiffersFromReference() throws IOException {
        Path file = tmp.resolve("empty-vs-reference.json");
        Files.writeString(file, "[]");
        List<Difference> differences = Harness.compare(MANIFEST, file);
        assertEquals(254, differences.size(), "every reference position must be reported as missing");
        assertTrue(differences.stream().allMatch(d -> d.reason().contains("missing")), differences.toString());
    }

    @Test
    void rejectsActualFileWithWrongRootType() throws IOException {
        Path file = tmp.resolve("object-root.json");
        Files.writeString(file, "{\"key_orig\":\"x\"}");
        JsonException e = assertThrows(JsonException.class, () -> Harness.compare(MANIFEST, file));
        assertTrue(e.getMessage().contains("$: result must be a JSON array"), e.getMessage());
    }

    @Test
    void rejectsActualFileWithNonArrayDetail() throws IOException {
        ArrayNode actual = reference().deepCopy();
        ((ObjectNode) actual.get(0)).remove("detail");
        ((ObjectNode) actual.get(0)).put("detail", 1);
        JsonException e = assertThrows(JsonException.class,
                () -> ReferencePairLoader.readResult(write(actual, "detail-not-array")));
        assertTrue(e.getMessage().contains("$[0].detail"), e.getMessage());
    }

    @Test
    void rejectsActualFileWithDuplicateFieldName() throws IOException {
        String text = Files.readString(Path.of("reference/expected-results/result.json"));
        int first = text.indexOf("\"key_orig\"");
        String duplicated = text.substring(0, first) + "\"key_orig\":\"x\"," + text.substring(first);
        Path file = tmp.resolve("duplicate-name.json");
        Files.writeString(file, duplicated);
        JsonException e = assertThrows(JsonException.class, () -> Harness.compare(MANIFEST, file));
        assertTrue(e.getMessage().contains("Duplicate"), e.getMessage());
        assertTrue(e.getMessage().contains("duplicate-name.json"),
                "a parse error must name its source file: " + e.getMessage());
    }

    /**
     * A valid document followed by extra data is not a valid result file. Ignoring the tail would
     * report a false match, so the whole file must be one JSON document.
     */
    @Test
    void rejectsActualFileWithTrailingContent() throws IOException {
        String text = Files.readString(Path.of("reference/expected-results/result.json"));
        Path file = tmp.resolve("trailing-content.json");
        Files.writeString(file, text + " {}");
        JsonException e = assertThrows(JsonException.class, () -> Harness.compare(MANIFEST, file));
        assertTrue(e.getMessage().contains("unexpected content after the first document"), e.getMessage());
        assertTrue(e.getMessage().contains("trailing-content.json"),
                "a parse error must name its source file: " + e.getMessage());
    }

    @Test
    void rejectsMalformedActualFileAndNamesTheSource() throws IOException {
        Path file = tmp.resolve("broken.json");
        Files.writeString(file, "[{\"key_orig\":\"x\"");
        JsonException e = assertThrows(JsonException.class, () -> Harness.compare(MANIFEST, file));
        assertTrue(e.getMessage().contains("broken.json"),
                "a parse error must name its source file: " + e.getMessage());
    }

    /**
     * Regression for the reviewer finding that a rewritten file kept matching. The harness must
     * re-read the path on every call: if it cached the first read, rewriting the same path would
     * keep reporting a match. The Gradle side of the same scenario is covered by the test inputs
     * registered in {@code build.gradle}; this test pins the harness half.
     */
    @Test
    void rereadsFileRewrittenAtTheSamePath() throws IOException {
        Path file = tmp.resolve("same-path.json");
        String reference = Files.readString(Path.of("reference/expected-results/result.json"));
        Files.writeString(file, reference);
        assertTrue(Harness.compare(MANIFEST, file).isEmpty(), "an exact copy must match");

        Files.writeString(file, reference.replace("\"total\": 445000", "\"total\": 445000.01"));
        List<Difference> differences = Harness.compare(MANIFEST, file);
        assertFalse(differences.isEmpty(), "a file rewritten at the same path must be re-read");
        assertEquals("$[0].total", differences.get(0).path());
    }

    @Test
    void rejectsMissingActualFile() {        JsonException e = assertThrows(JsonException.class,
                () -> Harness.compare(MANIFEST, tmp.resolve("does-not-exist.json")));
        assertTrue(e.getMessage().contains("Cannot read file"), e.getMessage());
    }

    private Path write(ArrayNode array, String name) throws IOException {
        Path file = tmp.resolve(name + ".json");
        Files.writeString(file, JsonUtil.stringify(array));
        return file;
    }
}
