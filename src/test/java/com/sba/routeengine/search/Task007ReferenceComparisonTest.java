package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-007 comparison of both strategies on the accepted TASK-004/TASK-006 snapshot.
 *
 * <p>The expected side of the structural matrix stays in TASK-006. This test compares the two
 * actual results field by field before any public-key filter, checks the 330/253/77 split and the
 * 735 public details, and records the counters of every topology.
 */
class Task007ReferenceComparisonTest {

    private static final Path MANIFEST = Path.of("src/test/resources/task-004/sources.json");
    private static final String INDIVIDUAL_KEY = "4ba60002d85ccb7d3c63a3ad7ad51ac2";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static SearchParameters parameters;
    private static SearchRequest request;
    private static SearchRun active;
    private static SearchRun sequential;
    private static SearchRun activeAgain;
    private static SearchRun sequentialAgain;
    private static List<RouteCandidate> standard;
    private static Set<String> publicKeys;
    private static long publicDetails;
    private static RateSet sea;
    private static RateSet rail;
    private static RateSet dropOff;

    @BeforeAll
    static void loadReferenceAndRunBothStrategies() throws IOException {
        JsonNode manifest = JSON.readTree(MANIFEST.toFile());
        assertEquals(8, manifest.path("sources").size(), "approved manifest sources");
        MissingColumns missing = new MissingColumns(
                manifest.path("controlledMissingValues").path("clientId").intValue(),
                manifest.path("controlledMissingValues").path("isAgent").booleanValue(),
                manifest.path("controlledMissingValues").path("conditionId").intValue());

        Map<String, RateSet> sources = new LinkedHashMap<>();
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            String sha256 = source.path("sha256").asText();
            assertEquals(sha256, Task004Csv.sha256(path), "SHA-256 of " + path);
            RateSet set = RateCsvLoader.load(path, sha256, missing);
            assertEquals(source.path("rows").asInt(), set.rates().size(), "rows of " + path);
            sources.put(source.path("key").asText(), set);
        }
        assertDigest(manifest.path("savedRequest"), "saved request");
        assertDigest(manifest.path("expectedTree"), "reference tree");
        assertDigest(manifest.path("expectedJson"), "reference JSON");

        JsonNode savedRequest = JSON.readTree(Path.of(
                manifest.path("savedRequest").path("path").asText()).toFile());
        assertEquals("2024-04-03", savedRequest.path("on_date").asText());
        assertEquals(2, Integer.parseInt(savedRequest.path("place_from").asText()));
        assertEquals(72, savedRequest.path("place_to").asInt());
        assertEquals(8, savedRequest.path("unit_code").asInt());
        assertEquals(112, savedRequest.path("client_id").asInt());

        JsonNode paramNode = manifest.path("parameters");
        Set<Integer> nak = new java.util.HashSet<>();
        paramNode.path("fullNakCharterers").forEach(node -> nak.add(node.intValue()));
        parameters = new SearchParameters(
                java.time.ZonedDateTime.parse(manifest.path("buildMoment").asText()),
                paramNode.path("dropOffDeliveryType").intValue(),
                paramNode.path("agentChartererId").intValue(), nak,
                ReferenceDirectories.assumeComplete());

        JsonNode requestNode = manifest.path("request");
        request = new SearchRequest(requestNode.path("placeFrom").intValue(),
                requestNode.hasNonNull("placeFromExtId")
                        ? requestNode.get("placeFromExtId").intValue() : null,
                requestNode.path("placeTo").intValue(),
                requestNode.path("unitType").intValue());

        sea = sources.get("sea");
        rail = sources.get("rail");
        dropOff = sources.get("dropoff");

        JsonNode resultJson = JSON.readTree(Path.of(
                manifest.path("expectedJson").path("path").asText()).toFile());
        List<JsonNode> publicObjects = new ArrayList<>();
        resultJson.forEach(object -> {
            if (isPublic(object)) {
                publicObjects.add(object);
            }
        });
        publicKeys = publicObjects.stream()
                .map(object -> object.path("key_orig").asText())
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(253, publicKeys.size(), "public JSON keys");
        publicDetails = publicObjects.stream()
                .mapToLong(object -> object.path("detail").size())
                .sum();
        assertEquals(735, publicDetails, "public JSON details");

        DropOffUnit dropOffUnit = new DropOffUnit(dropOff);
        JointSearchOrchestrator joint = new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(sea), new RailUnit(rail), dropOffUnit),
                new SocSearchOrchestrator(new SeaUnit(sources.get("socsea")),
                        new RailUnit(rail), new RentUnit(sources.get("rent"))),
                new SeaUnit(sea),
                new SingleRateUnit(RateSet.of(concat(sources.get("direct").rates(),
                        sources.get("endtoend").rates()))),
                new RoadUnit(sources.get("car"), dropOffUnit));

        standard = joint.search(request, parameters);
        active = joint.run(request, parameters, SearchStrategy.ACTIVE);
        sequential = joint.run(request, parameters, SearchStrategy.SEQUENTIAL);
        activeAgain = joint.run(request, parameters, SearchStrategy.ACTIVE);
        sequentialAgain = joint.run(request, parameters, SearchStrategy.SEQUENTIAL);
    }

    @Test
    void standardEntryKeepsActiveStrategyAndItsParallelContract() {
        assertEquals(standard, active.candidates(),
                "instrumented active search must equal the standard entry");
        assertEquals(Set.of(List.of(952), List.of(519), List.of(215, 214),
                        List.of(995, 214), List.of(215, 1222)),
                active.counters().keySet(), "counters of all five topologies");
        assertEquals(330, standard.size(), "controlled candidate set");
        assertEquals(10, active.counters(List.of(952)).candidates(),
                "direct candidates");
        assertEquals(2, active.counters(List.of(519)).candidates(),
                "end-to-end candidates");
        assertEquals(0, active.counters(List.of(952)).mergeAttempts(),
                "direct merge attempts");
        assertEquals(0, active.counters(List.of(519)).mergeAttempts(),
                "end-to-end merge attempts");
        assertEquals(0, active.counters(List.of(952)).mergeRejections(),
                "direct merge rejections");
        assertEquals(0, active.counters(List.of(519)).mergeRejections(),
                "end-to-end merge rejections");

        System.out.println("TASK-007 ACTIVE counters: " + active.counters());
        System.out.println("TASK-007 SEQUENTIAL counters: " + sequential.counters());
    }

    @Test
    void bothStrategiesReturnTheSameFullMultisetBeforeAnyFilter() {
        Map<RouteCandidate, Long> activeMultiset = multiset(active.candidates());
        Map<RouteCandidate, Long> sequentialMultiset = multiset(sequential.candidates());
        assertEquals(activeMultiset, sequentialMultiset,
                () -> "full RouteCandidate multiset: "
                        + differences(active.candidates(), sequential.candidates()));
        assertEquals(330, active.candidates().size(), "active candidates");
        assertEquals(330, sequential.candidates().size(), "sequential candidates");
        assertEquals(330, active.candidates().stream().map(RouteCandidate::key).distinct().count(),
                "unique keys");
        assertEquals(330, sequential.candidates().stream().map(RouteCandidate::key).distinct().count(),
                "unique sequential keys");

        Map<List<Integer>, Long> topology = active.candidates().stream()
                .collect(Collectors.groupingBy(RouteCandidate::deliveryTypes,
                        LinkedHashMap::new, Collectors.counting()));
        assertEquals(Map.of(
                List.of(952), 10L,
                List.of(519), 2L,
                List.of(215, 214), 139L,
                List.of(995, 214), 121L,
                List.of(215, 1222), 58L), topology, "topology split");

        for (List<Integer> key : List.of(List.of(952), List.of(519), List.of(995, 214),
                List.of(215, 1222))) {
            assertEquals(active.counters(key), sequential.counters(key),
                    "accepted topology counters " + key);
        }

        SearchCounters.Snapshot activeSeaRail = active.counters(List.of(215, 214));
        SearchCounters.Snapshot sequentialSeaRail = sequential.counters(List.of(215, 214));
        assertTrue(sequentialSeaRail.continuationsExamined()
                        > activeSeaRail.continuationsExamined(),
                "sequential examines the Rail bucket for roots the active branch skips or filters before Merge");
        for (List<Integer> composite : List.of(List.of(215, 214), List.of(995, 214),
                List.of(215, 1222))) {
            SearchCounters.Snapshot activeCounters = active.counters(composite);
            SearchCounters.Snapshot sequentialCounters = sequential.counters(composite);
            assertEquals(activeCounters.candidates() + activeCounters.mergeRejections(),
                    activeCounters.mergeAttempts(), "active merge sum " + composite);
            assertEquals(sequentialCounters.candidates() + sequentialCounters.mergeRejections(),
                    sequentialCounters.mergeAttempts(), "sequential merge sum " + composite);
        }
    }

    @Test
    void bothStrategiesPassThePublicSliceAndCountersAreRepeatable() {
        Map<String, List<RouteCandidate>> activeByKey = byKey(active.candidates());
        Map<String, List<RouteCandidate>> sequentialByKey = byKey(sequential.candidates());
        for (String key : publicKeys) {
            assertEquals(1, activeByKey.getOrDefault(key, List.of()).size(),
                    "active public key " + key);
            assertEquals(1, sequentialByKey.getOrDefault(key, List.of()).size(),
                    "sequential public key " + key);
        }
        Map<List<Integer>, Long> publicTopology = active.candidates().stream()
                .filter(candidate -> publicKeys.contains(candidate.key()))
                .collect(Collectors.groupingBy(RouteCandidate::deliveryTypes,
                        LinkedHashMap::new, Collectors.counting()));
        assertEquals(Map.of(
                List.of(952), 10L,
                List.of(519), 2L,
                List.of(215, 214), 107L,
                List.of(995, 214), 96L,
                List.of(215, 1222), 38L), publicTopology, "public topology split");

        Set<String> outside = new TreeSet<>(activeByKey.keySet());
        outside.removeAll(publicKeys);
        assertEquals(77, outside.size(), "keys outside the public slice");
        assertTrue(outside.contains(INDIVIDUAL_KEY), "individual key stays outside");
        Map<List<Integer>, Long> outsideTopology = outside.stream()
                .map(key -> activeByKey.get(key).get(0))
                .collect(Collectors.groupingBy(RouteCandidate::deliveryTypes,
                        Collectors.counting()));
        assertEquals(Map.of(
                List.of(215, 214), 32L,
                List.of(995, 214), 25L,
                List.of(215, 1222), 20L), outsideTopology, "outside topology split");
        assertEquals(735, publicDetails, "approved public details");

        assertEquals(active, activeAgain, "active counters and candidates repeat");
        assertEquals(sequential, sequentialAgain, "sequential counters and candidates repeat");
    }

    @Test
    void detectsMissingOrRepeatedInstanceOutsideThePublicSlice() {
        assertFalse(publicKeys.contains(INDIVIDUAL_KEY), "individual key is outside the slice");
        assertTrue(active.candidates().stream()
                .anyMatch(candidate -> candidate.key().equals(INDIVIDUAL_KEY)),
                "individual candidate is present in the full result");
        assertTrue(differences(active.candidates(), sequential.candidates()).isEmpty(),
                "two strategies have no field differences");

        List<RouteCandidate> missing = active.candidates().stream()
                .filter(candidate -> !candidate.key().equals(INDIVIDUAL_KEY))
                .toList();
        List<String> missingIssues = differences(active.candidates(), missing);
        assertIssue(missingIssues, INDIVIDUAL_KEY, "key", "expected=1 actual=0");

        List<RouteCandidate> repeated = new ArrayList<>(active.candidates());
        repeated.add(active.candidates().stream()
                .filter(candidate -> candidate.key().equals(INDIVIDUAL_KEY))
                .findFirst().orElseThrow());
        List<String> repeatedIssues = differences(active.candidates(), repeated);
        assertIssue(repeatedIssues, INDIVIDUAL_KEY, "key", "expected=1 actual=2");
    }

    @Test
    void detectsFieldDifferenceOutsideThePublicSlice() {
        RouteCandidate individual = active.candidates().stream()
                .filter(candidate -> candidate.key().equals(INDIVIDUAL_KEY))
                .findFirst().orElseThrow();
        Set<Integer> differentOperations = individual.operationIds().contains(-1)
                ? Set.of(-2) : Set.of(-1);
        RouteCandidate changedCandidate = new RouteCandidate(individual.deliveryTypes(),
                individual.rateIds(), individual.key(), individual.placeFrom(),
                individual.placeTo(), individual.dateFrom(), individual.dateTo(),
                differentOperations, individual.operationPlace());
        List<RouteCandidate> changed = new ArrayList<>(active.candidates());
        changed.set(changed.indexOf(individual), changedCandidate);

        List<String> issues = differences(active.candidates(), changed);

        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=" + INDIVIDUAL_KEY)
                        && issue.contains("field=operationIds")),
                () -> "operationIds difference not reported: " + issues);
    }

    @Test
    void diagnosticsIgnoreTheOrderOfDifferentInstancesWithTheSameKey() {
        RouteCandidate first = sharedKeyCandidate(Set.of(381));
        RouteCandidate second = sharedKeyCandidate(Set.of(382));

        assertTrue(differences(List.of(first, second), List.of(second, first)).isEmpty(),
                "the same full multiset in another order has no differences");
    }

    @Test
    void diagnosticsReportMultiplicityAndRemainingFieldDifferencesOfOneKey() {
        RouteCandidate first = sharedKeyCandidate(Set.of(381));
        RouteCandidate second = sharedKeyCandidate(Set.of(382));
        RouteCandidate changed = sharedKeyCandidate(Set.of(383));

        List<String> issues = differences(List.of(first, second), List.of(changed));

        assertIssue(issues, first.key(), "key", "expected=2 actual=1");
        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=" + first.key())
                        && issue.contains("field=operationIds")),
                () -> "remaining instance field difference not reported: " + issues);
    }

    @Test
    void sequentialKeepsRealSeaRailPairsAndOperationSets() {
        RouteCandidate single = candidate(sequential.candidates(), 1808318, 1827394);
        assertNotNull(single, "pair 1808318,1827394");
        assertEquals(Set.of(1808366), single.operationIds());

        RouteCandidate two = candidate(sequential.candidates(), 1835710, 1793141);
        assertNotNull(two, "pair 1835710,1793141");
        assertEquals(Set.of(1792274, 1835875), two.operationIds());

        SearchOrchestrator toNovokuznetsk = new SearchOrchestrator(
                new SeaUnit(sea), new RailUnit(rail), new DropOffUnit(dropOff));
        SearchRequest direction = new SearchRequest(2, 2, 204, 8);
        assertFalse(toNovokuznetsk.search(direction, parameters, SearchStrategy.SEQUENTIAL).stream()
                        .anyMatch(candidate -> candidate.seaId() == 1812626
                                && candidate.railId() == 1827325),
                "pair 1812626,1827325 has no Drop Off");
        assertFalse(toNovokuznetsk.search(direction, parameters, SearchStrategy.ACTIVE).stream()
                        .anyMatch(candidate -> candidate.seaId() == 1812626
                                && candidate.railId() == 1827325),
                "active strategy excludes the same pair");
    }

    private static RouteCandidate candidate(List<RouteCandidate> candidates, int first, int second) {
        return candidates.stream()
                .filter(candidate -> candidate.rateIds().equals(List.of(first, second)))
                .findFirst().orElse(null);
    }

    /** One record of a shared key; only the operation set tells two instances apart. */
    private static RouteCandidate sharedKeyCandidate(Set<Integer> operationIds) {
        return new RouteCandidate(List.of(215, 214), List.of(1, 2), "a-valid-shared-key",
                2, 72, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 20),
                operationIds, null);
    }

    private static boolean isPublic(JsonNode object) {
        JsonNode clientId = object.path("client_id");
        return clientId.isNumber() && clientId.decimalValue().signum() == 0;
    }

    private static void assertDigest(JsonNode reference, String name) throws IOException {
        Path path = Path.of(reference.path("path").asText());
        assertEquals(reference.path("sha256").asText(), Task004Csv.sha256(path),
                name + " SHA-256 of " + path);
    }

    private static List<Rate> concat(List<Rate> first, List<Rate> second) {
        List<Rate> result = new ArrayList<>(first);
        result.addAll(second);
        return result;
    }

    private static Map<RouteCandidate, Long> multiset(List<RouteCandidate> candidates) {
        return candidates.stream().collect(Collectors.groupingBy(Function.identity(),
                Collectors.counting()));
    }

    private static Map<String, List<RouteCandidate>> byKey(List<RouteCandidate> candidates) {
        Map<String, List<RouteCandidate>> byKey = new LinkedHashMap<>();
        for (RouteCandidate candidate : candidates) {
            byKey.computeIfAbsent(candidate.key(), key -> new ArrayList<>()).add(candidate);
        }
        return byKey;
    }

    private static List<String> differences(List<RouteCandidate> expected,
            List<RouteCandidate> actual) {
        Map<String, List<RouteCandidate>> left = byKey(expected);
        Map<String, List<RouteCandidate>> right = byKey(actual);
        Set<String> keys = new TreeSet<>(left.keySet());
        keys.addAll(right.keySet());
        List<String> issues = new ArrayList<>();
        for (String key : keys) {
            List<RouteCandidate> expectedList = left.getOrDefault(key, List.of());
            List<RouteCandidate> actualList = right.getOrDefault(key, List.of());
            List<RouteCandidate> expectedRemaining = new ArrayList<>(expectedList);
            List<RouteCandidate> actualRemaining = new ArrayList<>(actualList);
            for (RouteCandidate candidate : List.copyOf(expectedRemaining)) {
                if (actualRemaining.remove(candidate)) {
                    expectedRemaining.remove(candidate);
                }
            }
            if (expectedRemaining.isEmpty() && actualRemaining.isEmpty()) {
                continue;
            }
            if (expectedRemaining.size() != actualRemaining.size()) {
                List<Integer> topology = !expectedList.isEmpty()
                        ? expectedList.get(0).deliveryTypes()
                        : actualList.get(0).deliveryTypes();
                issues.add("topology=" + topology + " key=" + key
                        + " field=key expected=" + expectedList.size()
                        + " actual=" + actualList.size());
            }
            int pairs = Math.min(expectedRemaining.size(), actualRemaining.size());
            for (int i = 0; i < pairs; i++) {
                compareFields(expectedRemaining.get(i), actualRemaining.get(i), issues);
            }
        }
        return List.copyOf(issues);
    }

    private static void compareFields(RouteCandidate expected, RouteCandidate actual,
            List<String> issues) {
        String prefix = "topology=" + expected.deliveryTypes() + " key=" + expected.key() + " ";
        addFieldDifference(prefix, "deliveryTypes", expected.deliveryTypes(),
                actual.deliveryTypes(), issues);
        addFieldDifference(prefix, "rateIds", expected.rateIds(), actual.rateIds(), issues);
        addFieldDifference(prefix, "key", expected.key(), actual.key(), issues);
        addFieldDifference(prefix, "placeFrom", expected.placeFrom(), actual.placeFrom(), issues);
        addFieldDifference(prefix, "placeTo", expected.placeTo(), actual.placeTo(), issues);
        addFieldDifference(prefix, "dateFrom", expected.dateFrom(), actual.dateFrom(), issues);
        addFieldDifference(prefix, "dateTo", expected.dateTo(), actual.dateTo(), issues);
        addFieldDifference(prefix, "operationIds", expected.operationIds(),
                actual.operationIds(), issues);
        addFieldDifference(prefix, "operationPlace", expected.operationPlace(),
                actual.operationPlace(), issues);
    }

    private static void addFieldDifference(String prefix, String field, Object expected,
            Object actual, List<String> issues) {
        if (!Objects.equals(expected, actual)) {
            issues.add(prefix + "field=" + field + " expected=" + expected + " actual=" + actual);
        }
    }

    private static void assertIssue(List<String> issues, String key, String field,
            String marker) {
        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=" + key)
                        && issue.contains("field=" + field)
                        && issue.contains(marker)),
                () -> "expected key=" + key + " field=" + field + " " + marker
                        + " in " + issues);
    }
}
