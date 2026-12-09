package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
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
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Real-data verification of the TASK-003 SOC slice.
 *
 * <p>The expected side is the saved tree and the saved JSON response, read independently of the
 * search code. The rent applicability is recomputed here from the three source projections with the
 * predicates written out in this test. Only the directly saved tree pairs are compared; rebuilding
 * the whole tree is not claimed.
 */
class SocReferenceDatasetTest {

    private static final Path MANIFEST = Path.of("src/test/resources/task-003/sources.json");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode manifest;
    private static RateSet socSea;
    private static RateSet rail;
    private static RateSet rent;
    private static SearchParameters parameters;
    private static SearchRequest request;
    private static RentUnit rentUnit;
    private static Map<Integer, Rate> socById;
    private static Map<Integer, Rate> railById;
    private static Map<Long, List<Rate>> rentByDirection;
    private static Map<Pair, String> storedRentByPair;
    private static Map<Pair, List<Integer>> independentRents;
    private static List<Pair> observedPairs;
    private static Set<String> observedNingboKeys;
    private static int observedNingboPairs;

    @BeforeAll
    static void loadReference() throws IOException {
        manifest = JSON.readTree(MANIFEST.toFile());
        MissingColumns missing = new MissingColumns(
                manifest.path("controlledMissingValues").path("clientId").intValue(),
                manifest.path("controlledMissingValues").path("isAgent").booleanValue(),
                manifest.path("controlledMissingValues").path("conditionId").intValue());

        Map<Integer, RateSet> sets = new HashMap<>();
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            assertEquals(source.path("sha256").asText(), sha256(path), path.toString());
            RateSet set = RateCsvLoader.load(path, source.path("sha256").asText(), missing);
            assertEquals(source.path("rows").asInt(), set.rates().size(), path.toString());
            sets.put(source.path("deliveryType").asInt(), set);
        }
        socSea = sets.get(995);
        rail = sets.get(214);
        rent = sets.get(996);
        assertNotNull(socSea);
        assertNotNull(rail);
        assertNotNull(rent);
        rentUnit = new RentUnit(rent);

        JsonNode params = manifest.path("parameters");
        Set<Integer> nak = new HashSet<>();
        params.path("fullNakCharterers").forEach(node -> nak.add(node.intValue()));
        parameters = new SearchParameters(
                java.time.ZonedDateTime.parse(manifest.path("buildMoment").asText()),
                params.path("dropOffDeliveryType").intValue(),
                params.path("agentChartererId").intValue(), nak,
                ReferenceDirectories.assumeComplete());

        JsonNode requestNode = manifest.path("request");
        request = new SearchRequest(requestNode.path("placeFrom").intValue(),
                requestNode.path("placeFromExtId").intValue(),
                requestNode.path("placeTo").intValue(), requestNode.path("unitType").intValue());

        socById = socSea.rates().stream().collect(Collectors.toMap(Rate::id, rate -> rate));
        railById = rail.rates().stream().collect(Collectors.toMap(Rate::id, rate -> rate));
        rentByDirection = new HashMap<>();
        for (Rate rate : rent.rates()) {
            if (rate.deliveryType() == Rate.RENT) {
                rentByDirection.computeIfAbsent(directionKey(rate.placeFrom(), rate.placeTo()),
                        key -> new ArrayList<>()).add(rate);
            }
        }

        JsonNode tree = manifest.path("expectedTree");
        storedRentByPair = readExpectedTree(tree);
        observedPairs = List.copyOf(storedRentByPair.keySet());
        independentRents = new HashMap<>();
        observedNingboKeys = new HashSet<>();
        observedNingboPairs = 0;
        for (Pair pair : observedPairs) {
            Rate seaRate = socById.get(pair.seaId());
            Rate railRate = railById.get(pair.railId());
            List<Integer> rents = independentMatching(seaRate, railRate);
            independentRents.put(pair, rents);
            if (seaRate.placeFrom() == 2 && railRate.placeTo() == 72
                    && seaRate.unitType() == 8 && rents.size() == 1) {
                observedNingboPairs++;
                observedNingboKeys.add(keyFor(pair.seaId(), pair.railId()));
            }
        }
    }

    @Test
    void verifiesAllReferenceDigestsAndControlComponents() throws IOException {
        assertTrue(RateCsvLoader.sha256(Path.of(manifest.path("expectedTree").path("path").asText()))
                .equals(manifest.path("expectedTree").path("sha256").asText()));
        assertTrue(RateCsvLoader.sha256(Path.of(manifest.path("expectedJson").path("path").asText()))
                .equals(manifest.path("expectedJson").path("sha256").asText()));

        Rate seaRate = socById.get(1792328);
        assertEquals(new BigDecimal("800.00"), seaRate.summa());
        assertEquals(Integer.valueOf(840), seaRate.currencyId());
        assertEquals("USD", seaRate.curCode());
        Rate railRate = railById.get(1835980);
        assertEquals(new BigDecimal("240500.00"), railRate.summa());
        assertEquals(Integer.valueOf(810), railRate.currencyId());
        assertEquals("RUR", railRate.curCode());
        Rate rentRate = rent.rates().stream().filter(rate -> rate.id() == 1787762)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("1654.00"), rentRate.summa());
        assertEquals(Integer.valueOf(840), rentRate.currencyId());
        assertEquals("USD", rentRate.curCode());
    }

    @Test
    void linksPositiveControlPairToRentWithTreeIntervalAndKey() {
        Rate seaRate = socById.get(1792328);
        Rate railRate = railById.get(1835980);

        List<Rate> rents = rentUnit.matching(seaRate, railRate);

        assertEquals(List.of(1787762), rents.stream().map(Rate::id).toList());
        SocResult result = SocResult.of(seaRate, railRate, rents.get(0));
        assertEquals(2, result.placeFrom());
        assertEquals(72, result.placeTo());
        assertEquals(LocalDate.of(2024, 4, 3), result.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 15), result.dateTo());
        assertEquals("121c8c477e852494ad75172997a9dda3", result.key());
    }

    @Test
    void excludesNegativeControlPairFromSocResult() {
        Rate seaRate = socById.get(1808393);
        Rate railRate = railById.get(1827511);

        assertEquals(List.of(), rentUnit.matching(seaRate, railRate));

        List<SocResult> result = orchestrator().search(
                new SearchRequest(265, 265, 86, 8), parameters);
        assertTrue(result.stream().noneMatch(candidate ->
                candidate.seaId() == 1808393 && candidate.railId() == 1827511));
    }

    @Test
    void matchesIndependentEnumerationOnAllObservedPairs() {
        int absent = 0;
        int single = 0;
        int multiple = 0;
        for (Pair pair : observedPairs) {
            Rate seaRate = socById.get(pair.seaId());
            Rate railRate = railById.get(pair.railId());
            List<Integer> actual = rentUnit.matching(seaRate, railRate).stream()
                    .map(Rate::id).sorted().toList();
            List<Integer> expected = independentRents.get(pair);
            assertEquals(expected, actual, () -> "pair " + pair);
            if (actual.isEmpty()) {
                absent++;
                assertNull(emptyString(storedRentByPair.get(pair)), "stored Rent for " + pair);
            } else if (actual.size() == 1) {
                single++;
                assertEquals(Integer.valueOf(actual.get(0)),
                        Integer.valueOf(storedRentByPair.get(pair)), "stored Rent for " + pair);
            } else {
                multiple++;
            }
        }

        JsonNode tree = manifest.path("expectedTree");
        assertEquals(tree.path("socPairs").asInt(), observedPairs.size());
        assertEquals(tree.path("rentAbsent").asInt(), absent);
        assertEquals(tree.path("rentApplicable").asInt(), single);
        assertEquals(0, multiple);
        assertEquals(26904, absent);
        assertEquals(37248, single);
    }

    @Test
    void matchesObservedNingboMoscowSliceAndJsonKeys() throws IOException {
        JsonNode expected = manifest.path("expectedTree").path("ningboMoscow");

        assertEquals(expected.path("pairsWithRent").asInt(), observedNingboPairs);
        assertEquals(119, observedNingboPairs);

        JsonNode resultJson = JSON.readTree(
                Path.of(manifest.path("expectedJson").path("path").asText()).toFile());
        Set<String> jsonKeys = new HashSet<>();
        for (JsonNode object : resultJson) {
            Set<Integer> types = new HashSet<>();
            object.path("detail").forEach(detail -> types.add(detail.path("type_id").asInt()));
            if (types.contains(995) && types.contains(214)) {
                jsonKeys.add(object.path("key_orig").asText());
            }
        }

        assertEquals(expected.path("jsonKeys").asInt(), jsonKeys.size());
        assertEquals(96, jsonKeys.size());
        assertTrue(observedNingboKeys.containsAll(jsonKeys),
                () -> "JSON keys outside the observed SOC slice: " + difference(jsonKeys, observedNingboKeys));
        long absentFromJson = observedNingboKeys.stream().filter(key -> !jsonKeys.contains(key)).count();
        assertEquals(23, absentFromJson);
    }

    @Test
    void matchesDirectEnumerationOnTheRequestSlice() {
        Map<String, Integer> actual = orchestrator().search(request, parameters).stream()
                .collect(Collectors.toMap(SocResult::key, SocResult::rentId));

        assertEquals(directEnumeration(), actual);
        assertEquals(manifest.path("expectedTree").path("requestSlice").path("pairsWithRent")
                .asInt(), actual.size());
        assertEquals(121, actual.size());
    }

    @Test
    void reproducesObservedNingboPairsPlusDocumentedExtras() {
        Map<String, Integer> actual = orchestrator().search(request, parameters).stream()
                .collect(Collectors.toMap(SocResult::key, SocResult::rentId));

        assertTrue(actual.keySet().containsAll(observedNingboKeys),
                () -> "missing observed pairs: " + difference(observedNingboKeys, actual.keySet()));

        Set<Pair> extras = new HashSet<>();
        manifest.path("expectedTree").path("requestSlice").path("knownExtraPairs")
                .forEach(node -> extras.add(new Pair(node.get(0).intValue(), node.get(1).intValue())));
        Set<String> expectedExtraKeys = extras.stream()
                .map(pair -> keyFor(pair.seaId(), pair.railId()))
                .collect(Collectors.toSet());
        Set<String> computedExtraKeys = new HashSet<>(actual.keySet());
        computedExtraKeys.removeAll(observedNingboKeys);

        assertEquals(expectedExtraKeys, computedExtraKeys);
    }

    private static String emptyString(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    private static Set<String> difference(Set<String> left, Set<String> right) {
        Set<String> result = new HashSet<>(left);
        result.removeAll(right);
        return result;
    }

    private static Map<String, Integer> directEnumeration() {
        Map<String, Integer> expected = new HashMap<>();
        for (Rate seaRate : socSea.rates()) {
            if (!isSocRoot(seaRate)) {
                continue;
            }
            for (Rate railRate : rail.rates()) {
                if (!isSocialRail(seaRate, railRate)) {
                    continue;
                }
                List<Integer> rents = independentRents(seaRate, railRate);
                if (rents.size() == 1) {
                    expected.put(keyFor(seaRate.id(), railRate.id()), rents.get(0));
                }
            }
        }
        return expected;
    }

    private static boolean isSocRoot(Rate rate) {
        return rate.deliveryType() == Rate.SOC_SEA
                && rate.placeFrom() == request.placeFrom()
                && rate.unitType() == request.unitType()
                && (request.placeFromExtId() == null
                        || request.placeFromExtId().equals(normalized(rate.placeFromExtId())))
                && rate.placeFrom() != rate.placeTo()
                && rate.dateTo() != null
                && parameters.rootEndAtOrAfterBuildMoment(rate.dateTo());
    }

    private static boolean isSocialRail(Rate seaRate, Rate railRate) {
        if (seaRate.dateFrom() == null || seaRate.dateTo() == null
                || railRate.deliveryType() != Rate.RAIL
                || railRate.placeFrom() != seaRate.placeTo()
                || railRate.unitType() != seaRate.unitType()
                || normalized(railRate.isAlarm()) != normalized(seaRate.isAlarm())
                || normalized(seaRate.placeToExtId()) != normalized(railRate.placeFromExtId())
                || railRate.placeTo() != request.placeTo()
                || railRate.dateFrom() == null || railRate.dateTo() == null
                || !railRate.dateTo().isAfter(seaRate.dateFrom())
                || !railRate.dateTo().isAfter(parameters.buildDate())) {
            return false;
        }
        LocalDate from = max(seaRate.dateFrom(), railRate.dateFrom());
        LocalDate to = min(seaRate.dateTo(), railRate.dateTo());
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
        if (railRate.clientId() != null && railRate.clientId() != 0
                && seaRate.chartererId() != null
                && parameters.fullNakCharterers().contains(seaRate.chartererId())) {
            return normalized(seaRate.clientId()) == normalized(railRate.clientId());
        }
        return true;
    }

    private static List<Integer> independentMatching(Rate seaRate, Rate railRate) {
        if (seaRate.dateTo() == null || railRate.dateTo() == null) {
            return List.of();
        }
        LocalDate pairEnd = min(seaRate.dateTo(), railRate.dateTo());
        List<Integer> ids = new ArrayList<>();
        for (Rate candidate : rentByDirection.getOrDefault(
                directionKey(seaRate.placeFrom(), railRate.placeTo()), List.of())) {
            if (candidate.deliveryType() != Rate.RENT
                    || !Objects.equals(candidate.transporterId(), 12254)
                    || candidate.unitType() != seaRate.unitType()
                    || normalized(candidate.isAlarm()) != normalized(seaRate.isAlarm())
                    || candidate.dateFrom() == null || candidate.dateTo() == null) {
                continue;
            }
            if (!pairEnd.isBefore(candidate.dateFrom()) && !pairEnd.isAfter(candidate.dateTo())) {
                ids.add(candidate.id());
            }
        }
        return ids;
    }

    private static List<Integer> independentRents(Rate seaRate, Rate railRate) {
        return independentMatching(seaRate, railRate).stream().sorted().toList();
    }

    private static Map<Pair, String> readExpectedTree(JsonNode tree) throws IOException {
        Path path = Path.of(tree.path("path").asText());
        assertEquals(tree.path("sha256").asText(), sha256(path), path.toString());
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
                if (!"{995,214}".equals(fields.get(column.get("services")))) {
                    continue;
                }
                String[] ids = fields.get(column.get("ids")).replace("{", "").replace("}", "").split(",");
                if (ids.length != 2) {
                    continue;
                }
                int seaId = Integer.parseInt(ids[0]);
                int railId = Integer.parseInt(ids[1]);
                Rate seaRate = socById.get(seaId);
                Rate railRate = railById.get(railId);
                assertNotNull(seaRate, "missing SOC Sea " + seaId);
                assertNotNull(railRate, "missing Rail " + railId);
                Pair pair = new Pair(seaId, railId);
                assertEquals(fields.get(column.get("key")), keyFor(seaId, railId));
                assertEquals(max(seaRate.dateFrom(), railRate.dateFrom()),
                        LocalDate.parse(fields.get(column.get("date_from"))), "pair start " + pair);
                assertEquals(min(seaRate.dateTo(), railRate.dateTo()),
                        LocalDate.parse(fields.get(column.get("date_to"))), "pair end " + pair);
                expected.put(pair, fields.get(column.get("rent_rate_id")));
            }
        }
        return expected;
    }

    private static SocSearchOrchestrator orchestrator() {
        return new SocSearchOrchestrator(new SeaUnit(socSea), new RailUnit(rail), rentUnit);
    }

    private static int normalized(Integer value) {
        return value == null ? 0 : value;
    }

    private static LocalDate max(LocalDate left, LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }

    private static long directionKey(int from, int to) {
        return ((long) from << 32) ^ (to & 0xffffffffL);
    }

    private static String keyFor(int seaId, int railId) {
        return md5(seaId + "," + railId);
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
