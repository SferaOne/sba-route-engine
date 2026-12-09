package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real-data verification of the TASK-002 slice against the saved snapshot.
 *
 * <p>Inputs are the tracked dataset projections selected by delivery type. The expected side is the
 * saved tree export, read independently of the search code. Missing columns of the view
 * ({@code client_id}, {@code is_agent}) are supplied by the explicit controlled values recorded in
 * {@code task-002/sources.json}; the tree's {@code client_id} is not imported into the search.
 */
class ReferenceDatasetTest {

    private static final Path MANIFEST = Path.of("src/test/resources/task-002/sources.json");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static RateSet sea;
    private static RateSet rail;
    private static RateSet dropOff;
    private static SearchParameters parameters;
    private static SearchRequest request;
    private static List<Candidate> candidates;
    private static Map<String, Candidate> byKey;
    private static Map<Pair, Candidate> byPair;
    private static Map<Pair, String> expectedPairs;

    @BeforeAll
    static void loadReference() throws IOException {
        JsonNode manifest = JSON.readTree(MANIFEST.toFile());
        MissingColumns missing = new MissingColumns(
                manifest.path("controlledMissingValues").path("clientId").intValue(),
                manifest.path("controlledMissingValues").path("isAgent").booleanValue(),
                manifest.path("controlledMissingValues").path("conditionId").intValue());

        List<RateSet> sets = new ArrayList<>();
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            assertEquals(source.path("sha256").asText(), sha256(path), path.toString());
            RateSet set = RateCsvLoader.load(path, source.path("sha256").asText(), missing);
            assertEquals(source.path("rows").asInt(), set.rates().size(), path.toString());
            sets.add(set);
        }
        sea = sets.get(0);
        rail = sets.get(1);
        dropOff = sets.get(2);

        JsonNode params = manifest.path("parameters");
        Set<Integer> nak = new HashSet<>();
        params.path("fullNakCharterers").forEach(node -> nak.add(node.intValue()));
        parameters = new SearchParameters(java.time.ZonedDateTime.parse(manifest.path("buildMoment").asText()),
                params.path("dropOffDeliveryType").intValue(),
                params.path("agentChartererId").intValue(), nak, ReferenceDirectories.assumeComplete());

        JsonNode requestNode = manifest.path("request");
        request = new SearchRequest(requestNode.path("placeFrom").intValue(),
                requestNode.path("placeFromExtId").intValue(),
                requestNode.path("placeTo").intValue(), requestNode.path("unitType").intValue());

        candidates = new SearchOrchestrator(new SeaUnit(sea), new RailUnit(rail), new DropOffUnit(dropOff))
                .search(request, parameters);
        byKey = candidates.stream().collect(Collectors.toMap(Candidate::key, c -> c));
        byPair = candidates.stream().collect(Collectors.toMap(c -> new Pair(c.seaId(), c.railId()), c -> c));
        expectedPairs = readExpectedPairs(manifest.path("expectedTree"), sea, rail);
    }

    @Test
    void findsSingleOperationExample() {
        Candidate candidate = byPair.get(new Pair(1808318, 1827394));

        assertNotNull(candidate);
        assertEquals(Set.of(1808366), candidate.dropOffIds());
        assertEquals(LocalDate.of(2024, 4, 1), candidate.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), candidate.dateTo());
        assertEquals("0c97824885d6107ca801cea36c1491aa", candidate.key());
    }

    @Test
    void findsBothOperationsOfAmbiguousPair() {
        Candidate candidate = byPair.get(new Pair(1835710, 1793141));

        assertNotNull(candidate);
        assertEquals(Set.of(1792274, 1835875), candidate.dropOffIds());
        assertEquals("8db607fd6ab6bc269a1fe483491d6d34", candidate.key());
    }

    @Test
    void excludesPairWithoutDropOff() {
        SearchRequest toNovokuznetsk = new SearchRequest(2, 2, 204, 8);
        List<Candidate> result = new SearchOrchestrator(new SeaUnit(sea), new RailUnit(rail),
                new DropOffUnit(dropOff)).search(toNovokuznetsk, parameters);

        assertNull(result.stream().filter(c -> c.seaId() == 1812626 && c.railId() == 1827325)
                .findFirst().orElse(null));
    }

    @Test
    void doesNotRequireEqualRailAndDropOffDestinationPoints() {
        Rate railRate = rail.rates().stream().filter(r -> r.id() == 1827394).findFirst().orElseThrow();
        Rate dropOffRate = dropOff.rates().stream().filter(r -> r.id() == 1808366).findFirst().orElseThrow();

        assertEquals(194, railRate.placeToExtId());
        assertEquals(4581, dropOffRate.placeToExtId());
        assertTrue(byPair.get(new Pair(1808318, 1827394)).dropOffIds().contains(1808366));
    }

    @Test
    void matchesStraightSequentialEnumerationOnSameInputs() {
        Map<Pair, Set<Integer>> sequential = new HashMap<>();
        for (Rate seaRate : sea.rates()) {
            if (!isRoot(seaRate)) {
                continue;
            }
            for (Rate railRate : rail.rates()) {
                if (!isRail(seaRate, railRate)) {
                    continue;
                }
                Set<Integer> operations = new java.util.TreeSet<>();
                for (Rate dropOffRate : dropOff.rates()) {
                    if (isDropOff(seaRate, railRate, dropOffRate)) {
                        operations.add(dropOffRate.id());
                    }
                }
                if (!operations.isEmpty()) {
                    sequential.put(new Pair(seaRate.id(), railRate.id()), Set.copyOf(operations));
                }
            }
        }
        Map<Pair, Set<Integer>> actual = candidates.stream()
                .collect(Collectors.toMap(c -> new Pair(c.seaId(), c.railId()), Candidate::dropOffIds));

        assertEquals(sequential, actual);
    }

    private static boolean isRoot(Rate rate) {
        return rate.deliveryType() == Rate.SEA
                && rate.placeFrom() == request.placeFrom()
                && (request.placeFromExtId() == null
                        || request.placeFromExtId() == normalized(rate.placeFromExtId()))
                && rate.unitType() == request.unitType()
                && rate.placeFrom() != rate.placeTo()
                && rate.dateTo() != null
                && !rate.dateTo().atStartOfDay(parameters.buildMoment().getZone()).toInstant()
                        .isBefore(parameters.buildMoment().toInstant());
    }

    private static boolean isRail(Rate seaRate, Rate railRate) {
        if (seaRate.dateFrom() == null || seaRate.dateTo() == null
                || railRate.deliveryType() != Rate.RAIL
                || railRate.placeFrom() != seaRate.placeTo()
                || railRate.unitType() != seaRate.unitType()
                || normalized(railRate.isAlarm()) != normalized(seaRate.isAlarm())
                || normalized(seaRate.placeToExtId()) != normalized(railRate.placeFromExtId())
                || railRate.placeTo() != request.placeTo()
                || railRate.dateFrom() == null || railRate.dateTo() == null
                || !railRate.dateTo().isAfter(seaRate.dateFrom())
                || !railRate.dateTo().isAfter(parameters.buildDate())
                || railRate.placeToExtId() == null || railRate.chartererId() == null
                || railRate.transporterId() == null) {
            return false;
        }
        LocalDate from = seaRate.dateFrom().isAfter(railRate.dateFrom())
                ? seaRate.dateFrom() : railRate.dateFrom();
        LocalDate to = seaRate.dateTo().isBefore(railRate.dateTo())
                ? seaRate.dateTo() : railRate.dateTo();
        if (!from.isBefore(to)) {
            return false;
        }
        if (seaRate.placeTo() != 58) {
            Integer effective = seaRate.isAgent() && Integer.valueOf(99).equals(seaRate.conditionId())
                    ? parameters.agentChartererId() : seaRate.chartererId();
            if (effective == null || !effective.equals(railRate.chartererId())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isDropOff(Rate seaRate, Rate railRate, Rate dropOffRate) {
        if (dropOffRate.deliveryType() != parameters.dropOffDeliveryType()
                || dropOffRate.placeTo() != railRate.placeTo()
                || dropOffRate.unitType() != seaRate.unitType()
                || seaRate.chartererId() == null
                || !seaRate.chartererId().equals(dropOffRate.chartererId())
                || seaRate.transporterId() == null
                || !seaRate.transporterId().equals(dropOffRate.transporterId())
                || dropOffRate.placeAcross() == null
                || !dropOffRate.placeAcross().equals(railRate.placeAcross())
                || normalized(dropOffRate.isAlarm()) != normalized(seaRate.isAlarm())
                || dropOffRate.dateFrom() == null || dropOffRate.dateTo() == null) {
            return false;
        }
        LocalDate pairEnd = seaRate.dateTo().isBefore(railRate.dateTo())
                ? seaRate.dateTo() : railRate.dateTo();
        return !pairEnd.isBefore(dropOffRate.dateFrom()) && !pairEnd.isAfter(dropOffRate.dateTo());
    }

    private static int normalized(Integer value) {
        return value == null ? 0 : value;
    }

    @Test
    void reproducesEveryObservedNingboMoscowPairAndOperation() throws IOException {
        JsonNode expected = JSON.readTree(MANIFEST.toFile()).path("expectedTree");

        assertEquals(expected.path("pairs").asInt(), expectedPairs.size());
        for (Map.Entry<Pair, String> entry : expectedPairs.entrySet()) {
            Candidate candidate = byPair.get(entry.getKey());
            assertNotNull(candidate, "missing observed pair " + entry.getKey());
            assertTrue(candidate.dropOffIds().contains(Integer.valueOf(entry.getValue())),
                    "stored drop off " + entry.getValue() + " not in " + candidate.dropOffIds());
            assertEquals(expectedKey(entry.getKey()), candidate.key());
        }

        long single = expectedPairs.keySet().stream()
                .filter(pair -> byPair.get(pair).dropOffIds().size() == 1).count();
        long doubleOperation = expectedPairs.keySet().stream()
                .filter(pair -> byPair.get(pair).dropOffIds().size() == 2).count();
        assertEquals(expected.path("singleOperationPairs").asInt(), single);
        assertEquals(expected.path("doubleOperationPairs").asInt(), doubleOperation);

        Set<Pair> computed = candidates.stream().map(c -> new Pair(c.seaId(), c.railId()))
                .collect(Collectors.toSet());
        Set<Pair> extra = new HashSet<>(computed);
        extra.removeAll(expectedPairs.keySet());
        Set<Pair> knownExtra = new HashSet<>();
        expected.path("knownExtraPairs")
                .forEach(node -> knownExtra.add(new Pair(node.get(0).intValue(), node.get(1).intValue())));
        assertEquals(knownExtra, extra, "only the documented diagnostic divergence is reproduced");
    }

    private static Map<Pair, String> readExpectedPairs(JsonNode tree, RateSet seas, RateSet rails)
            throws IOException {
        Path path = Path.of(tree.path("path").asText());
        assertEquals(tree.path("sha256").asText(), sha256(path), path.toString());
        Map<Integer, Rate> seaById = seas.rates().stream()
                .collect(Collectors.toMap(Rate::id, rate -> rate));
        Map<Integer, Rate> railById = rails.rates().stream()
                .collect(Collectors.toMap(Rate::id, rate -> rate));

        Map<Pair, String> expected = new HashMap<>();
        try (var lines = Files.lines(path, StandardCharsets.UTF_8)) {
            var iterator = lines.iterator();
            List<String> header = RateCsvLoader.parseLine(iterator.next());
            Map<String, Integer> column = new HashMap<>();
            for (int i = 0; i < header.size(); i++) {
                column.put(header.get(i), i);
            }
            while (iterator.hasNext()) {
                List<String> fields = RateCsvLoader.parseLine(iterator.next());
                if (!"8".equals(fields.get(column.get("unit_type")))
                        || !"{215,214}".equals(fields.get(column.get("services")))) {
                    continue;
                }
                String[] ids = fields.get(column.get("ids")).replace("{", "").replace("}", "").split(",");
                if (ids.length != 2) {
                    continue;
                }
                int seaId = Integer.parseInt(ids[0]);
                int railId = Integer.parseInt(ids[1]);
                Rate seaRate = seaById.get(seaId);
                Rate railRate = railById.get(railId);
                if (seaRate == null || railRate == null || seaRate.placeFrom() != 2 || railRate.placeTo() != 72) {
                    continue;
                }
                String stored = fields.get(column.get("drop_off_rate_id"));
                expected.put(new Pair(seaId, railId), stored);
                assertEquals(fields.get(column.get("key")), expectedKey(new Pair(seaId, railId)));
            }
        }
        return expected;
    }

    private static String expectedKey(Pair pair) {
        return md5(pair.seaId() + "," + pair.railId());
    }

    private static String md5(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(Path path) {
        try (var input = Files.newInputStream(path)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    record Pair(int seaId, int railId) {
    }
}
