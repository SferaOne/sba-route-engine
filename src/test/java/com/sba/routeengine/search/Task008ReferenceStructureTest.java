package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-008 pre-measurement comparison against the accepted TASK-006 SQL slice.
 *
 * <p>The saved tree and JSON are the expected side; the joint candidates are the actual side. A
 * mismatch must name the key, field, values and multiplicity before any series is admitted.
 */
class Task008ReferenceStructureTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void reportsOperationPlaceMismatchWithKeyFieldAndValues(@TempDir Path directory) throws Exception {
        Reference reference = reference(directory);
        RouteCandidate valid = candidate(59);

        assertTrue(Task008ReferenceStructure.differences(reference.manifest(), reference.sources(),
                List.of(valid)).isEmpty());

        List<String> issues = Task008ReferenceStructure.differences(reference.manifest(),
                reference.sources(), List.of(candidate(65)));

        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=road-key")
                        && issue.contains("field=operationPlace expected=59 actual=65")),
                () -> "operationPlace issue: " + issues);
        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=road-key")
                        && issue.contains("field=jsonBasePlaceTo expected=65 actual=59")),
                () -> "jsonBasePlaceTo issue: " + issues);
    }

    @Test
    void reportsRepeatedKeyAndDetailMultiplicity(@TempDir Path directory) throws Exception {
        Reference reference = reference(directory);
        RouteCandidate valid = candidate(59);

        List<String> duplicate = Task008ReferenceStructure.differences(reference.manifest(),
                reference.sources(), List.of(valid, valid));
        assertTrue(duplicate.stream().anyMatch(issue -> issue.contains("key=road-key")
                        && issue.contains("field=key")
                        && issue.contains("repeated x2")),
                () -> "multiplicity issue: " + duplicate);

        RouteCandidate wrongTypes = new RouteCandidate(List.of(215, 214), List.of(10, 20),
                "road-key", 2, 72, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30),
                Set.of(900), 59);
        List<String> details = Task008ReferenceStructure.differences(reference.manifest(),
                reference.sources(), List.of(wrongTypes));
        assertTrue(details.stream().anyMatch(issue -> issue.contains("key=road-key")
                        && issue.contains("field=details")
                        && issue.contains("expected 1 actual 0")),
                () -> "detail multiplicity issue: " + details);
    }

    @Test
    void checksEveryModeFromOneLoadedReference(@TempDir Path directory) throws Exception {
        Reference reference = reference(directory);
        List<List<String>> byMode = Task008ReferenceStructure.differencesForModes(
                reference.manifest(), reference.sources(),
                List.of(List.of(candidate(59)), List.of(candidate(65)),
                        List.of(candidate(59))));

        assertTrue(byMode.get(0).isEmpty(), () -> "clean mode: " + byMode.get(0));
        assertTrue(byMode.get(1).stream().anyMatch(issue -> issue.contains("key=road-key")
                        && issue.contains("field=operationPlace expected=59 actual=65")),
                () -> "mutated mode: " + byMode.get(1));
        assertTrue(byMode.get(2).isEmpty(), () -> "clean mode: " + byMode.get(2));
    }

    private static RouteCandidate candidate(int operationPlace) {
        return new RouteCandidate(List.of(215, 1222), List.of(10, 20), "road-key",
                2, 72, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30),
                Set.of(900), operationPlace);
    }

    private static Reference reference(Path directory) throws Exception {
        Path tree = directory.resolve("tree.csv");
        Files.writeString(tree, """
                id;ids;services;date_to;place_from;base_place_from_id;base_place_to_id;\
                drop_off_rate_id;rent_rate_id;key
                100;{10,20};{215,1222};2024-04-30;59;2;72;900;;road-key
                """, StandardCharsets.UTF_8);
        Path json = directory.resolve("result.json");
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("client_id", 0);
        object.put("key_orig", "road-key");
        object.put("base_place_from", 2);
        object.put("base_place_to", 59);
        object.put("date_to", "2024-04-30");
        object.put("detail", List.of(
                Map.of("id", "100_215", "type_id", 215),
                Map.of("id", "100_1222", "type_id", 1222),
                Map.of("id", "100_259", "type_id", 259)));
        JSON.writeValue(json.toFile(), List.of(object));
        Path manifestFile = directory.resolve("sources.json");
        Map<String, Object> manifest = Map.of(
                "expectedJson", Map.of("path", json.toString()),
                "expectedTree", Map.of("path", tree.toString()));
        JSON.writeValue(manifestFile.toFile(), manifest);
        JsonNode manifestNode = JSON.readTree(manifestFile.toFile());
        Map<String, RateSet> sources = Map.of(
                "dropoff", RateSet.of(List.of(
                        SearchFixture.rate(900, Rate.DROP_OFF, 72, 72).build())),
                "rent", RateSet.of(List.of()));
        return new Reference(manifestNode, sources);
    }

    private record Reference(JsonNode manifest, Map<String, RateSet> sources) {
    }
}
