package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Real-data verification of the TASK-004 alternative topologies.
 *
 * <p>The expected side is recomputed here from the saved CSV projections with predicates written
 * out in this test. Only the observed tree rows and the saved JSON are compared; rebuilding the whole
 * tree is not claimed. The production search is called only on the result side.
 */
class Task004ReferenceDatasetTest {

    private static final Path MANIFEST = Path.of("src/test/resources/task-004/sources.json");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode manifest;
    private static MissingColumns missing;
    private static SearchParameters parameters;
    private static SearchRequest request;

    private static RateSet directSet;
    private static RateSet endToEndSet;
    private static RateSet carSet;
    private static RateSet seaSet;
    private static RateSet railSet;
    private static RateSet dropOffSet;
    private static RateSet socSet;
    private static RateSet rentSet;

    private static List<Rate> direct;
    private static List<Rate> endToEnd;
    private static List<Rate> car;
    private static List<Rate> sea;
    private static List<Rate> rail;
    private static List<Rate> dropOff;
    private static List<Rate> soc;
    private static List<Rate> rent;

    private static Map<Integer, Rate> directById;
    private static Map<Integer, Rate> endToEndById;
    private static Map<Integer, Rate> carById;
    private static Map<Integer, Rate> seaById;
    private static Map<Integer, Rate> railById;
    private static Map<Integer, Rate> dropOffById;
    private static Map<Integer, Rate> socById;
    private static Map<Integer, Rate> rentById;

    private static Map<Integer, List<Rate>> carByPlaceFrom;
    private static Map<Integer, List<Rate>> railByPlaceFrom;
    private static Map<Integer, List<Rate>> dropOffByPlaceTo;
    private static Map<Long, List<Rate>> rentByDirection;

    private static List<TreeRow> directTree;
    private static List<TreeRow> endToEndTree;
    private static List<TreeRow> seaRoadTree;
    private static Map<String, TreeRow> treeByKey;
    private static long treeRows;
    private static JsonNode resultJson;

    @BeforeAll
    static void loadReference() throws IOException {
        manifest = JSON.readTree(MANIFEST.toFile());
        missing = new MissingColumns(
                manifest.path("controlledMissingValues").path("clientId").intValue(),
                manifest.path("controlledMissingValues").path("isAgent").booleanValue(),
                manifest.path("controlledMissingValues").path("conditionId").intValue());

        Map<String, RateSet> sources = new HashMap<>();
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            assertEquals(source.path("sha256").asText(), Task004Csv.sha256(path), path.toString());
            RateSet set = RateCsvLoader.load(path, source.path("sha256").asText(), missing);
            assertEquals(source.path("rows").asInt(), set.rates().size(), path.toString());
            sources.put(source.path("key").asText(), set);
        }
        directSet = sources.get("direct");
        endToEndSet = sources.get("endtoend");
        carSet = sources.get("car");
        seaSet = sources.get("sea");
        railSet = sources.get("rail");
        dropOffSet = sources.get("dropoff");
        socSet = sources.get("socsea");
        rentSet = sources.get("rent");

        direct = directSet.rates();
        endToEnd = endToEndSet.rates();
        car = carSet.rates();
        sea = seaSet.rates();
        rail = railSet.rates();
        dropOff = dropOffSet.rates();
        soc = socSet.rates();
        rent = rentSet.rates();

        directById = byId(direct);
        endToEndById = byId(endToEnd);
        carById = byId(car);
        seaById = byId(sea);
        railById = byId(rail);
        dropOffById = byId(dropOff);
        socById = byId(soc);
        rentById = byId(rent);

        carByPlaceFrom = byPlaceFrom(car);
        railByPlaceFrom = byPlaceFrom(rail);
        dropOffByPlaceTo = byPlaceTo(dropOff);
        rentByDirection = byDirection(rent);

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
                requestNode.hasNonNull("placeFromExtId")
                        ? requestNode.get("placeFromExtId").intValue() : null,
                requestNode.path("placeTo").intValue(),
                requestNode.path("unitType").intValue());

        directTree = new ArrayList<>();
        endToEndTree = new ArrayList<>();
        seaRoadTree = new ArrayList<>();
        treeByKey = new LinkedHashMap<>();
        long[] count = {0};
        Path treePath = Path.of(manifest.path("expectedTree").path("path").asText());
        Task004Csv.forEach(treePath, row -> {
            count[0]++;
            String services = row.get("services");
            if (!"{952}".equals(services) && !"{519}".equals(services)
                    && !"{215,1222}".equals(services)) {
                return;
            }
            TreeRow treeRow = treeRow(row);
            treeByKey.put(treeRow.key(), treeRow);
            if ("{952}".equals(services)) {
                directTree.add(treeRow);
            } else if ("{519}".equals(services)) {
                endToEndTree.add(treeRow);
            } else {
                seaRoadTree.add(treeRow);
            }
        });
        treeRows = count[0];
        assertEquals(directTree.size() + endToEndTree.size() + seaRoadTree.size(), treeByKey.size());

        resultJson = JSON.readTree(Path.of(manifest.path("expectedJson").path("path").asText())
                .toFile());
    }

    @Test
    void verifiesManifestSourcesIndependentRowsAndControlValues() throws IOException {
        assertEquals(8, manifest.path("sources").size());
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            assertEquals(source.path("sha256").asText(), Task004Csv.sha256(path), path.toString());
            assertEquals(source.path("rows").asLong(), Task004Csv.count(path), path.toString());
        }

        assertEquals(43623, Task004Csv.count(Path.of(
                "reference/datasets/direct/vw_prc_static_rate_202612031228.csv")));
        assertEquals(39900, Task004Csv.count(Path.of(
                "reference/datasets/endtoend/vw_prc_static_rate_202612031225.csv")));
        assertEquals(4206, Task004Csv.count(Path.of(
                "reference/datasets/car/vw_prc_static_rate_202612031204.csv")));

        assertEquals(176856, Task004Csv.count(Path.of(
                "reference/expected-results/prc_rate_tree_202612031324.csv")));
        assertEquals(176856, treeRows);
        assertEquals(254, resultJson.size());
        assertEquals(manifest.path("expectedJson").path("objects").asInt(), resultJson.size());

        Map<String, String> directControl = Task004Csv.find(Path.of(
                "reference/datasets/direct/vw_prc_static_rate_202612031228.csv"), 1838911);
        assertNotNull(directControl);
        assertEquals("952", directControl.get("delivery_type"));
        assertEquals("2", directControl.get("place_from"));
        assertEquals("72", directControl.get("place_to"));
        assertEquals("8", directControl.get("unit_type"));
        assertEquals("2", directControl.get("place_from_ext_id"));
        assertEquals("2024-04-01", directControl.get("date_from"));
        assertEquals("2024-04-30", directControl.get("date_to"));

        Map<String, String> endToEndControl = Task004Csv.find(Path.of(
                "reference/datasets/endtoend/vw_prc_static_rate_202612031225.csv"), 1815422);
        assertNotNull(endToEndControl);
        assertEquals("519", endToEndControl.get("delivery_type"));
        assertEquals("2024-04-15", endToEndControl.get("date_to"));

        Map<String, String> seaControl = Task004Csv.find(Path.of(
                "reference/datasets/sea/vw_prc_static_rate_202612031215.csv"), 1828033);
        assertNotNull(seaControl);
        assertEquals("215", seaControl.get("delivery_type"));
        assertEquals("59", seaControl.get("place_to"));
        assertEquals("4572", seaControl.get("place_to_ext_id"));
        assertEquals("9169", seaControl.get("charterer_id"));
        assertEquals("10944", seaControl.get("transporter_id"));
        assertEquals("6141.00", seaControl.get("summa"));
        assertEquals("840", seaControl.get("currency_id"));
        assertEquals("USD", seaControl.get("cur_code"));

        Map<String, String> carControl = Task004Csv.find(Path.of(
                "reference/datasets/car/vw_prc_static_rate_202612031204.csv"), 1813157);
        assertNotNull(carControl);
        assertEquals("1222", carControl.get("delivery_type"));
        assertEquals("59", carControl.get("place_from"));
        assertEquals("72", carControl.get("place_to"));
        assertEquals("59", carControl.get("place_across"));
        assertEquals("9169", carControl.get("charterer_id"));
        assertEquals("8332", carControl.get("transporter_id"));
        assertEquals("179000.00", carControl.get("summa"));
        assertEquals("810", carControl.get("currency_id"));
        assertEquals("RUR", carControl.get("cur_code"));

        Map<String, String> dropOffControl = Task004Csv.find(Path.of(
                "reference/datasets/dropoff/vw_prc_static_rate_202612031224.csv"), 1828039);
        assertNotNull(dropOffControl);
        assertEquals("259", dropOffControl.get("delivery_type"));
        assertEquals("59", dropOffControl.get("place_from"));
        assertEquals("59", dropOffControl.get("place_to"));
        assertEquals("59", dropOffControl.get("place_across"));
        assertEquals("9169", dropOffControl.get("charterer_id"));
        assertEquals("10944", dropOffControl.get("transporter_id"));
        assertEquals("0.00", dropOffControl.get("summa"));
        assertEquals("840", dropOffControl.get("currency_id"));
        assertEquals("USD", dropOffControl.get("cur_code"));

        Rate directRate = directById.get(1838911);
        assertEquals(952, directRate.deliveryType());
        assertEquals(2, directRate.placeFrom());
        assertEquals(72, directRate.placeTo());
        assertEquals(8, directRate.unitType());
        assertEquals(Integer.valueOf(2), directRate.placeFromExtId());
        assertEquals(LocalDate.of(2024, 4, 1), directRate.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), directRate.dateTo());
        assertEquals(Integer.valueOf(0), directRate.isAlarm());
        assertEquals(Integer.valueOf(13362), directRate.chartererId());
        assertEquals(Integer.valueOf(13362), directRate.transporterId());
        assertEquals(Integer.valueOf(0), directRate.clientId());
        assertFalse(directRate.isAgent());
        assertEquals(Integer.valueOf(0), directRate.conditionId());
        assertEquals(new BigDecimal("5250.00"), directRate.summa());
        assertEquals(Integer.valueOf(840), directRate.currencyId());
        assertEquals("USD", directRate.curCode());

        Rate endToEndRate = endToEndById.get(1815422);
        assertEquals(519, endToEndRate.deliveryType());
        assertEquals(LocalDate.of(2024, 4, 15), endToEndRate.dateTo());
        assertEquals(Integer.valueOf(0), endToEndRate.clientId());
        assertFalse(endToEndRate.isAgent());
        assertEquals(Integer.valueOf(0), endToEndRate.conditionId());
        assertEquals(new BigDecimal("8400.00"), endToEndRate.summa());

        Rate carRate = carById.get(1813157);
        assertEquals(1222, carRate.deliveryType());
        assertEquals(59, carRate.placeFrom());
        assertEquals(72, carRate.placeTo());
        assertEquals(Integer.valueOf(59), carRate.placeAcross());
        assertEquals(Integer.valueOf(4572), carRate.placeFromExtId());
        assertEquals(Integer.valueOf(4581), carRate.placeToExtId());
        assertEquals(Integer.valueOf(0), carRate.clientId());
        assertFalse(carRate.isAgent());
        assertEquals(Integer.valueOf(0), carRate.conditionId());

        Rate dropOffRate = dropOffById.get(1828039);
        assertEquals(259, dropOffRate.deliveryType());
        assertEquals(59, dropOffRate.placeFrom());
        assertEquals(59, dropOffRate.placeTo());
        assertEquals(Integer.valueOf(59), dropOffRate.placeAcross());
        assertEquals(Integer.valueOf(9169), dropOffRate.chartererId());
        assertEquals(Integer.valueOf(10944), dropOffRate.transporterId());

        TreeRow directTreeControl = treeByKey.get("923067f2fbad43c4cb6631dbbfdae021");
        assertEquals(7372, directTreeControl.treeId());
        assertEquals(List.of(1838911), directTreeControl.ids());
        assertEquals(LocalDate.of(2024, 4, 1), directTreeControl.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), directTreeControl.dateTo());
        assertEquals("", directTreeControl.dropOffRateId());
        assertEquals("", directTreeControl.rentRateId());

        TreeRow endToEndTreeControl = treeByKey.get("a05baa800e01c78214485d7fda3f56e7");
        assertEquals(10841, endToEndTreeControl.treeId());
        assertEquals(List.of(1815422), endToEndTreeControl.ids());
        assertEquals(LocalDate.of(2024, 4, 15), endToEndTreeControl.dateTo());

        TreeRow seaRoadTreeControl = treeByKey.get("1642435f68033c3bf93ea7727e1f320c");
        assertEquals(17148, seaRoadTreeControl.treeId());
        assertEquals(List.of(1828033, 1813157), seaRoadTreeControl.ids());
        assertEquals(59, seaRoadTreeControl.placeFrom());
        assertEquals(72, seaRoadTreeControl.placeTo());
        assertEquals("1828039", seaRoadTreeControl.dropOffRateId());

        TreeRow seaRoadWithoutOperation =
                treeByKey.get("17b5d02cf96e91b23b312cc78c9298eb");
        assertEquals(72222, seaRoadWithoutOperation.treeId());
        assertEquals(List.of(1814097, 1813095), seaRoadWithoutOperation.ids());
        assertEquals("", seaRoadWithoutOperation.dropOffRateId());
        assertEquals(85, seaRoadWithoutOperation.placeTo());

        Rate negativeSea = seaById.get(1814097);
        Rate negativeCar = carById.get(1813095);
        assertEquals(6, negativeSea.unitType());
        assertEquals(6, negativeCar.unitType());
        assertEquals(85, negativeCar.placeTo());
    }

    @Test
    void verifiesSavedRequestAndAllThreeReferenceDigests() throws IOException {
        JsonNode saved = manifest.path("savedRequest");
        Path savedPath = Path.of(saved.path("path").asText());
        assertEquals(saved.path("sha256").asText(), Task004Csv.sha256(savedPath),
                savedPath.toString());

        JsonNode savedRequest = JSON.readTree(savedPath.toFile());
        assertTrue(savedRequest.isObject(), "the saved request must be one JSON object");
        assertEquals(saved.path("onDate").asText(), savedRequest.path("on_date").asText());
        assertEquals(saved.path("placeFrom").asInt(),
                Integer.parseInt(savedRequest.path("place_from").asText()));
        assertEquals(saved.path("placeTo").asInt(), savedRequest.path("place_to").asInt());
        assertEquals(saved.path("unitType").asInt(), savedRequest.path("unit_code").asInt());
        assertEquals(request.placeFrom(), saved.path("placeFrom").asInt());
        assertEquals(request.placeTo(), saved.path("placeTo").asInt());
        assertEquals(request.unitType(), saved.path("unitType").asInt());
        assertNotEquals(LocalDate.parse(savedRequest.path("on_date").asText()),
                parameters.buildDate());
        assertEquals(LocalDate.of(2024, 4, 5), parameters.buildDate());
        assertNull(request.placeFromExtId());

        Path treePath = Path.of(manifest.path("expectedTree").path("path").asText());
        Path jsonPath = Path.of(manifest.path("expectedJson").path("path").asText());
        assertEquals(manifest.path("expectedTree").path("sha256").asText(),
                Task004Csv.sha256(treePath), treePath.toString());
        assertEquals(manifest.path("expectedJson").path("sha256").asText(),
                Task004Csv.sha256(jsonPath), jsonPath.toString());
    }

    @Test
    void reportsHashMismatchAndMalformedField(@TempDir Path temp) throws IOException {
        Path directPath = Path.of(
                "reference/datasets/direct/vw_prc_static_rate_202612031228.csv");
        RateSourceException hash = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(directPath, "0".repeat(64), missing));
        assertTrue(hash.getMessage().contains("SHA-256 mismatch"), hash.getMessage());
        assertTrue(hash.getMessage().contains(
                "a97bbcb43cb42e14ba635852e02ccaec29dc9e53f5fa714c93172edcee932078"),
                hash.getMessage());

        String header = "\"id\";\"date_from\";\"date_to\";\"place_from\";\"place_to\";"
                + "\"delivery_type\";\"unit_type\";\"charterer_id\";\"transporter_id\";"
                + "\"place_across\";\"place_from_ext_id\";\"place_to_ext_id\";\"is_alarm\"";
        String row = "\"bad-id\";\"2024-04-01\";\"2024-04-30\";\"2\";\"72\";\"952\";\"8\";"
                + "\"13362\";\"13362\";\"68\";\"2\";\"4581\";\"0\"";
        Path corrupt = temp.resolve("corrupt.csv");
        Files.writeString(corrupt, header + "\n" + row + "\n", StandardCharsets.UTF_8);

        RateSourceException malformed = assertThrows(RateSourceException.class,
                () -> RateCsvLoader.load(corrupt, Task004Csv.sha256(corrupt), missing));
        assertTrue(malformed.getMessage().contains("line 2"), malformed.getMessage());
        assertTrue(malformed.getMessage().contains("field id"), malformed.getMessage());
        assertTrue(malformed.getMessage().contains("invalid integer 'bad-id'"),
                malformed.getMessage());
    }

    @Test
    void reproducesEveryObservedSingleRateAndItsEmptyOperations() {
        assertEquals(1644, directTree.size());
        assertEquals(495, endToEndTree.size());
        for (TreeRow row : directTree) {
            Rate rate = directById.get(row.ids().get(0));
            assertNotNull(rate, "missing direct rate " + row.ids().get(0));
            assertSingleTreeRow(row, rate, 952);
        }
        for (TreeRow row : endToEndTree) {
            Rate rate = endToEndById.get(row.ids().get(0));
            assertNotNull(rate, "missing end-to-end rate " + row.ids().get(0));
            assertSingleTreeRow(row, rate, 519);
        }
    }

    @Test
    void matchesRequestSliceForDirectAndEndToEndRates() {
        List<Rate> expectedDirect = direct.stream()
                .filter(rate -> singleMatches(rate, request, parameters, 952))
                .toList();
        List<Rate> expectedEndToEnd = endToEnd.stream()
                .filter(rate -> singleMatches(rate, request, parameters, 519))
                .toList();
        assertEquals(10, expectedDirect.size());
        assertEquals(2, expectedEndToEnd.size());

        List<Rate> actualDirect = new SingleRateUnit(directSet).roots(952, request, parameters);
        List<Rate> actualEndToEnd =
                new SingleRateUnit(endToEndSet).roots(519, request, parameters);
        assertEquals(ids(expectedDirect), ids(actualDirect));
        assertEquals(ids(expectedEndToEnd), ids(actualEndToEnd));
        assertTrue(ids(actualDirect).contains(1838911));
        assertTrue(ids(actualEndToEnd).contains(1815422));
        assertTrue(Collections.disjoint(ids(actualDirect), ids(actualEndToEnd)));

        for (Rate rate : actualDirect) {
            RouteCandidate candidate = RouteCandidate.single(rate);
            assertEquals(List.of(952), candidate.deliveryTypes());
            assertEquals(List.of(rate.id()), candidate.rateIds());
            assertEquals(md5(String.valueOf(rate.id())), candidate.key());
            assertEquals(rate.placeFrom(), candidate.placeFrom());
            assertEquals(rate.placeTo(), candidate.placeTo());
            assertEquals(rate.dateFrom(), candidate.dateFrom());
            assertEquals(rate.dateTo(), candidate.dateTo());
            assertEquals(Set.of(), candidate.operationIds());
            assertNull(candidate.operationPlace());
        }
        for (Rate rate : actualEndToEnd) {
            assertEquals(md5(String.valueOf(rate.id())), RouteCandidate.single(rate).key());
        }
    }

    @Test
    void reproducesEveryObservedSeaRoadPairAndItsOperationSet() {
        assertEquals(9378, seaRoadTree.size());
        int withOperation = 0;
        int withoutOperation = 0;
        for (TreeRow row : seaRoadTree) {
            Rate seaRate = seaById.get(row.ids().get(0));
            Rate carRate = carById.get(row.ids().get(1));
            assertNotNull(seaRate, "missing Sea " + row.ids().get(0));
            assertNotNull(carRate, "missing Road " + row.ids().get(1));
            assertEquals("{215,1222}", row.services());
            assertEquals(md5(seaRate.id() + "," + carRate.id()), row.key());
            assertEquals(max(seaRate.dateFrom(), carRate.dateFrom()), row.dateFrom());
            assertEquals(min(seaRate.dateTo(), carRate.dateTo()), row.dateTo());
            assertEquals(carRate.placeFrom(), row.placeFrom());
            assertEquals(carRate.placeTo(), row.placeTo());
            assertEquals(seaRate.unitType(), row.unitType());
            assertTrue(independentRoadJoin(seaRate, carRate,
                    new SearchRequest(seaRate.placeFrom(), null, carRate.placeTo(),
                            seaRate.unitType()), parameters), "pair " + row.key());

            Set<Integer> operations =
                    independentRoadDropOffs(seaRate, carRate, parameters);
            if (row.dropOffRateId().isEmpty()) {
                assertTrue(operations.isEmpty(), "unexpected operation for " + row.key());
                withoutOperation++;
            } else {
                assertTrue(operations.contains(Integer.valueOf(row.dropOffRateId())),
                        "stored Drop Off " + row.dropOffRateId() + " for " + row.key());
                assertEquals(1, operations.size(), "operation multiplicity for " + row.key());
                withOperation++;
            }
        }
        assertEquals(9339, withOperation);
        assertEquals(39, withoutOperation);

        TreeRow positive = treeByKey.get("1642435f68033c3bf93ea7727e1f320c");
        Rate positiveSea = seaById.get(1828033);
        Rate positiveCar = carById.get(1813157);
        assertEquals(Set.of(1828039), independentRoadDropOffs(positiveSea, positiveCar, parameters));
        assertEquals(59, positiveCar.placeFrom());
        assertEquals(72, positiveCar.placeTo());

        TreeRow negative = treeByKey.get("17b5d02cf96e91b23b312cc78c9298eb");
        Rate negativeSea = seaById.get(1814097);
        Rate negativeCar = carById.get(1813095);
        assertTrue(independentRoadJoin(negativeSea, negativeCar,
                new SearchRequest(2, null, 85, 6), parameters));
        assertEquals(Set.of(), independentRoadDropOffs(negativeSea, negativeCar, parameters));
    }

    @Test
    void matchesRequestSliceForSeaRoadAndKeepsControlsSeparate() {
        Map<Pair, RoadResult> expected = new HashMap<>();
        for (Map.Entry<Pair, Set<Integer>> entry : independentRoadRequest().entrySet()) {
            Rate seaRate = seaById.get(entry.getKey().seaId());
            Rate carRate = carById.get(entry.getKey().roadId());
            expected.put(entry.getKey(), new RoadResult(
                    max(seaRate.dateFrom(), carRate.dateFrom()),
                    min(seaRate.dateTo(), carRate.dateTo()), entry.getValue()));
        }
        Map<Pair, RoadResult> actual = new HashMap<>();
        RoadUnit roadUnit = new RoadUnit(carSet, new DropOffUnit(dropOffSet));
        for (Rate seaRate : new SeaUnit(seaSet).roots(request, parameters)) {
            for (RoadConnection connection : roadUnit.connections(seaRate, request, parameters)) {
                Rate road = connection.road();
                actual.put(new Pair(seaRate.id(), road.id()),
                        new RoadResult(max(seaRate.dateFrom(), road.dateFrom()),
                                min(seaRate.dateTo(), road.dateTo()), connection.dropOffIds()));
            }
        }
        assertEquals(58, expected.size());
        assertEquals(expected, actual);

        Set<Pair> observed = seaRoadTree.stream()
                .filter(row -> {
                    Rate seaRate = seaById.get(row.ids().get(0));
                    Rate carRate = carById.get(row.ids().get(1));
                    return seaRate.placeFrom() == request.placeFrom()
                            && carRate.placeTo() == request.placeTo()
                            && seaRate.unitType() == request.unitType()
                            && !row.dropOffRateId().isEmpty();
                })
                .map(row -> new Pair(row.ids().get(0), row.ids().get(1)))
                .collect(Collectors.toSet());
        assertEquals(55, observed.size());
        assertTrue(actual.keySet().containsAll(observed),
                () -> "missing observed pairs: " + difference(observed, actual.keySet()));

        Set<Pair> extras = new HashSet<>(actual.keySet());
        extras.removeAll(observed);
        Set<Pair> knownExtras = new HashSet<>();
        manifest.path("expectedTree").path("requestSlice").path("knownExtraPairs")
                .forEach(node -> knownExtras.add(
                        new Pair(node.get(0).intValue(), node.get(1).intValue())));
        assertEquals(knownExtras, extras);
        assertFalse(actual.containsKey(new Pair(1814099, 1813085)));

        List<RoadConnection> positive = roadUnit.connections(
                seaById.get(1828033), request, parameters);
        assertEquals(1, positive.size());
        assertEquals(Set.of(1828039), positive.get(0).dropOffIds());
        RouteCandidate positiveCandidate =
                RouteCandidate.seaRoad(seaById.get(1828033), positive.get(0));
        assertEquals(72, positiveCandidate.placeTo());
        assertEquals(59, positiveCandidate.operationPlace());
        assertEquals("1642435f68033c3bf93ea7727e1f320c", positiveCandidate.key());
        assertEquals(LocalDate.of(2024, 4, 1), positiveCandidate.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), positiveCandidate.dateTo());

        SearchRequest toNovosibirsk = new SearchRequest(2, null, 85, 6);
        assertTrue(roadUnit.connections(seaById.get(1814097), toNovosibirsk, parameters)
                .isEmpty());
        assertTrue(independentRoadJoin(seaById.get(1814097), carById.get(1813095),
                toNovosibirsk, parameters));
        assertEquals(Set.of(), independentRoadDropOffs(
                seaById.get(1814097), carById.get(1813095), parameters));
    }

    @Test
    void matchesJointResultWithTheIndependentFiveTopologyUnion() {
        List<RouteCandidate> expected = independentJoint();
        List<RouteCandidate> actual = joint().search(request, parameters);

        assertEquals(multiset(expected), multiset(actual));
        assertEquals(330, actual.size());
        assertEquals(10, count(actual, List.of(952)));
        assertEquals(2, count(actual, List.of(519)));
        assertEquals(139, count(actual, List.of(215, 214)));
        assertEquals(121, count(actual, List.of(995, 214)));
        assertEquals(58, count(actual, List.of(215, 1222)));
        assertEquals(actual.size(),
                actual.stream().map(RouteCandidate::key).distinct().count());
    }

    @Test
    void matchesSavedJsonNewVariantsAndOldBranchKeys() throws IOException {
        Map<List<Integer>, List<JsonNode>> groups = new LinkedHashMap<>();
        for (JsonNode object : resultJson) {
            List<Integer> types = new ArrayList<>();
            object.path("detail").forEach(detail -> types.add(detail.path("type_id").asInt()));
            Collections.sort(types);
            groups.computeIfAbsent(types, key -> new ArrayList<>()).add(object);
        }
        assertEquals(5, groups.size());

        List<Integer> directTypes = List.of(952);
        List<Integer> endToEndTypes = List.of(519);
        List<Integer> seaRoadTypes = List.of(215, 259, 1222);
        List<Integer> seaRailTypes = List.of(214, 215, 259);
        List<Integer> socTypes = List.of(214, 995, 996);
        assertEquals(10, groups.get(directTypes).size());
        assertEquals(2, groups.get(endToEndTypes).size());
        assertEquals(38, groups.get(seaRoadTypes).size());
        assertEquals(108, groups.get(seaRailTypes).size());
        assertEquals(96, groups.get(socTypes).size());

        List<RouteCandidate> joint = joint().search(request, parameters);
        Map<String, RouteCandidate> jointByKey = joint.stream()
                .collect(Collectors.toMap(RouteCandidate::key, Function.identity()));
        for (List<Integer> oldTypes : List.of(seaRailTypes, socTypes)) {
            for (JsonNode object : groups.get(oldTypes)) {
                String key = object.path("key_orig").asText();
                assertTrue(jointByKey.containsKey(key), "old branch key " + key);
            }
        }

        int basePlaceTo59 = 0;
        int basePlaceTo65 = 0;
        for (List<Integer> newTypes : List.of(directTypes, endToEndTypes, seaRoadTypes)) {
            for (JsonNode object : groups.get(newTypes)) {
                String key = object.path("key_orig").asText();
                TreeRow tree = treeByKey.get(key);
                assertNotNull(tree, "tree row for " + key);
                RouteCandidate candidate = jointByKey.get(key);
                assertNotNull(candidate, "joint candidate for " + key);
                assertEquals(tree.ids(), candidate.rateIds());

                List<Integer> expectedTypes = expectedDetailTypes(tree);
                List<Integer> actualTypes = new ArrayList<>();
                object.path("detail").forEach(detail ->
                        actualTypes.add(detail.path("type_id").asInt()));
                assertEquals(sorted(expectedTypes), sorted(actualTypes), key);

                List<String> expectedDetailIds = expectedTypes.stream()
                        .map(type -> tree.treeId() + "_" + type).sorted().toList();
                List<String> actualDetailIds = new ArrayList<>();
                object.path("detail").forEach(detail ->
                        actualDetailIds.add(detail.path("id").asText()));
                assertEquals(expectedDetailIds, sortedStrings(actualDetailIds), key);

                assertEquals(tree.dateTo().toString(), object.path("date_to").asText(), key);
                assertEquals(String.valueOf(tree.basePlaceFrom()),
                        object.path("base_place_from").asText(), key);
                if (newTypes.equals(seaRoadTypes)) {
                    assertEquals(String.valueOf(tree.placeFrom()),
                            object.path("base_place_to").asText(), key);
                    assertEquals(Integer.valueOf(tree.placeFrom()),
                            candidate.operationPlace(), key);
                    if (tree.placeFrom() == 59) {
                        basePlaceTo59++;
                    } else if (tree.placeFrom() == 65) {
                        basePlaceTo65++;
                    }
                } else {
                    assertEquals(String.valueOf(tree.basePlaceTo()),
                            object.path("base_place_to").asText(), key);
                }
                assertNewFlags(object, newTypes, key);
            }
        }
        assertEquals(17, basePlaceTo59);
        assertEquals(21, basePlaceTo65);

        assertEquals(1, objectByKey(groups.get(directTypes),
                "923067f2fbad43c4cb6631dbbfdae021").path("is_direct").asInt());
        assertEquals(0, objectByKey(groups.get(directTypes),
                "923067f2fbad43c4cb6631dbbfdae021").path("is_ete").asInt());
        assertEquals(1, objectByKey(groups.get(endToEndTypes),
                "a05baa800e01c78214485d7fda3f56e7").path("is_direct").asInt());
        assertEquals(1, objectByKey(groups.get(endToEndTypes),
                "a05baa800e01c78214485d7fda3f56e7").path("is_ete").asInt());
        assertEquals(0, objectByKey(groups.get(seaRoadTypes),
                "1642435f68033c3bf93ea7727e1f320c").path("is_direct").asInt());
        assertEquals(0, objectByKey(groups.get(seaRoadTypes),
                "1642435f68033c3bf93ea7727e1f320c").path("is_ete").asInt());
    }

    private static void assertSingleTreeRow(TreeRow row, Rate rate, int type) {
        assertEquals(List.of(rate.id()), row.ids());
        assertEquals(type, rate.deliveryType());
        assertEquals(md5(String.valueOf(rate.id())), row.key());
        assertEquals(rate.dateFrom(), row.dateFrom());
        assertEquals(rate.dateTo(), row.dateTo());
        assertEquals(rate.placeFrom(), row.placeFrom());
        assertEquals(rate.placeTo(), row.placeTo());
        assertEquals(rate.unitType(), row.unitType());
        assertEquals(String.valueOf(rate.placeFrom()), row.basePlaceFrom());
        assertEquals(String.valueOf(rate.placeTo()), row.basePlaceTo());
        assertEquals("", row.dropOffRateId());
        assertEquals("", row.rentRateId());
        SearchRequest own = new SearchRequest(rate.placeFrom(), null, rate.placeTo(),
                rate.unitType());
        assertTrue(singleMatches(rate, own, parameters, type));
    }

    private static void assertNewFlags(JsonNode object, List<Integer> newTypes, String key) {
        if (newTypes.equals(List.of(952))) {
            assertEquals(1, object.path("is_direct").asInt(), key);
            assertEquals(0, object.path("is_ete").asInt(), key);
        } else if (newTypes.equals(List.of(519))) {
            assertEquals(1, object.path("is_direct").asInt(), key);
            assertEquals(1, object.path("is_ete").asInt(), key);
        } else {
            assertEquals(0, object.path("is_direct").asInt(), key);
            assertEquals(0, object.path("is_ete").asInt(), key);
        }
    }

    private static JsonNode objectByKey(List<JsonNode> objects, String key) {
        return objects.stream().filter(object -> key.equals(object.path("key_orig").asText()))
                .findFirst().orElseThrow();
    }

    private static List<Integer> expectedDetailTypes(TreeRow tree) {
        List<Integer> types = parseServices(tree.services());
        if (!tree.dropOffRateId().isEmpty()) {
            types.add(259);
        }
        if (!tree.rentRateId().isEmpty()) {
            types.add(996);
        }
        return types;
    }

    private static List<Integer> parseServices(String services) {
        List<Integer> types = new ArrayList<>();
        for (String value : services.replace("{", "").replace("}", "").split(",")) {
            types.add(Integer.parseInt(value));
        }
        return types;
    }

    private static List<Integer> sorted(List<Integer> values) {
        List<Integer> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted;
    }

    private static List<String> sortedStrings(List<String> values) {
        List<String> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        return sorted;
    }

    private static List<RouteCandidate> independentJoint() {
        List<RouteCandidate> result = new ArrayList<>();
        for (Rate rate : direct) {
            if (singleMatches(rate, request, parameters, 952)) {
                result.add(singleExpected(rate, 952));
            }
        }
        for (Rate rate : endToEnd) {
            if (singleMatches(rate, request, parameters, 519)) {
                result.add(singleExpected(rate, 519));
            }
        }
        for (Rate seaRate : sea) {
            if (!independentSeaRoot(seaRate, Rate.SEA, request, parameters)) {
                continue;
            }
            for (Rate railRate : railByPlaceFrom.getOrDefault(seaRate.placeTo(), List.of())) {
                if (!independentRailJoin(seaRate, railRate, request, parameters)) {
                    continue;
                }
                Set<Integer> operations = independentRailDropOffs(seaRate, railRate, parameters);
                if (!operations.isEmpty()) {
                    result.add(pairExpected(Rate.SEA, Rate.RAIL, seaRate, railRate, operations,
                            null));
                }
            }
        }
        for (Rate seaRate : soc) {
            if (!independentSeaRoot(seaRate, Rate.SOC_SEA, request, parameters)) {
                continue;
            }
            for (Rate railRate : railByPlaceFrom.getOrDefault(seaRate.placeTo(), List.of())) {
                if (!independentRailJoin(seaRate, railRate, request, parameters)) {
                    continue;
                }
                List<Rate> rents = independentRents(seaRate, railRate);
                if (rents.size() > 1) {
                    fail("ambiguous Rent for " + seaRate.id() + "," + railRate.id());
                }
                if (rents.size() == 1) {
                    result.add(pairExpected(Rate.SOC_SEA, Rate.RAIL, seaRate, railRate,
                            Set.of(rents.get(0).id()), null));
                }
            }
        }
        for (Map.Entry<Pair, Set<Integer>> entry : independentRoadRequest().entrySet()) {
            Rate seaRate = seaById.get(entry.getKey().seaId());
            Rate carRate = carById.get(entry.getKey().roadId());
            result.add(pairExpected(Rate.SEA, Rate.ROAD, seaRate, carRate, entry.getValue(),
                    carRate.placeFrom()));
        }
        return result;
    }

    private static RouteCandidate singleExpected(Rate rate, int type) {
        return new RouteCandidate(List.of(type), List.of(rate.id()),
                md5(String.valueOf(rate.id())), rate.placeFrom(), rate.placeTo(),
                rate.dateFrom(), rate.dateTo(), Set.of(), null);
    }

    private static RouteCandidate pairExpected(int firstType, int secondType, Rate first,
            Rate second, Set<Integer> operations, Integer operationPlace) {
        return new RouteCandidate(List.of(firstType, secondType),
                List.of(first.id(), second.id()), md5(first.id() + "," + second.id()),
                first.placeFrom(), second.placeTo(),
                max(first.dateFrom(), second.dateFrom()),
                min(first.dateTo(), second.dateTo()), operations, operationPlace);
    }

    private static Map<Pair, Set<Integer>> independentRoadRequest() {
        Map<Pair, Set<Integer>> result = new HashMap<>();
        for (Rate seaRate : sea) {
            if (!independentSeaRoot(seaRate, Rate.SEA, request, parameters)) {
                continue;
            }
            for (Rate carRate : carByPlaceFrom.getOrDefault(seaRate.placeTo(), List.of())) {
                if (!independentRoadJoin(seaRate, carRate, request, parameters)) {
                    continue;
                }
                Set<Integer> operations =
                        independentRoadDropOffs(seaRate, carRate, parameters);
                if (!operations.isEmpty()) {
                    result.put(new Pair(seaRate.id(), carRate.id()), operations);
                }
            }
        }
        return result;
    }

    private static boolean singleMatches(Rate rate, SearchRequest request,
            SearchParameters parameters, int type) {
        return independentSeaRoot(rate, type, request, parameters)
                && rate.placeTo() == request.placeTo();
    }

    private static boolean independentSeaRoot(Rate rate, int type, SearchRequest request,
            SearchParameters parameters) {
        return rate.deliveryType() == type
                && rate.placeFrom() == request.placeFrom()
                && (request.placeFromExtId() == null
                        || request.placeFromExtId().equals(normalized(rate.placeFromExtId())))
                && rate.unitType() == request.unitType()
                && rate.placeFrom() != rate.placeTo()
                && rate.dateTo() != null
                && !rate.dateTo().atStartOfDay(parameters.buildMoment().getZone()).toInstant()
                        .isBefore(parameters.buildMoment().toInstant());
    }

    private static boolean independentRailJoin(Rate seaRate, Rate railRate,
            SearchRequest request, SearchParameters parameters) {
        if (seaRate.dateFrom() == null || seaRate.dateTo() == null
                || railRate.dateFrom() == null || railRate.dateTo() == null
                || railRate.deliveryType() != Rate.RAIL
                || railRate.placeFrom() != seaRate.placeTo()
                || railRate.unitType() != seaRate.unitType()
                || normalized(railRate.isAlarm()) != normalized(seaRate.isAlarm())
                || normalized(seaRate.placeToExtId()) != normalized(railRate.placeFromExtId())
                || railRate.placeTo() != request.placeTo()
                || !parameters.directories().hasPlace(railRate.placeTo())
                || !parameters.directories().hasPoint(railRate.placeToExtId())
                || !parameters.directories().hasContragent(railRate.chartererId())
                || !parameters.directories().hasContragent(railRate.transporterId())
                || !railRate.dateTo().isAfter(seaRate.dateFrom())
                || !railRate.dateTo().isAfter(parameters.buildMoment().toLocalDate())
                || !max(seaRate.dateFrom(), railRate.dateFrom())
                        .isBefore(min(seaRate.dateTo(), railRate.dateTo()))) {
            return false;
        }
        if (seaRate.placeTo() != 58) {
            Integer effective = seaRate.isAgent()
                    && Integer.valueOf(99).equals(seaRate.conditionId())
                    ? parameters.agentChartererId() : seaRate.chartererId();
            if (effective == null || !effective.equals(railRate.chartererId())) {
                return false;
            }
        }
        if (railRate.clientId() != null && railRate.clientId() != 0
                && seaRate.chartererId() != null
                && parameters.fullNakCharterers().contains(seaRate.chartererId())
                && normalized(seaRate.clientId()) != normalized(railRate.clientId())) {
            return false;
        }
        return true;
    }

    private static boolean independentRoadJoin(Rate seaRate, Rate carRate,
            SearchRequest request, SearchParameters parameters) {
        if (seaRate.dateFrom() == null || seaRate.dateTo() == null
                || carRate.dateFrom() == null || carRate.dateTo() == null
                || carRate.deliveryType() != Rate.ROAD
                || carRate.placeFrom() != seaRate.placeTo()
                || carRate.unitType() != seaRate.unitType()
                || normalized(carRate.isAlarm()) != normalized(seaRate.isAlarm())
                || normalized(seaRate.placeToExtId()) != normalized(carRate.placeFromExtId())
                || carRate.placeTo() != request.placeTo()
                || !parameters.directories().hasPlace(carRate.placeTo())
                || !parameters.directories().hasPoint(carRate.placeToExtId())
                || !parameters.directories().hasContragent(carRate.chartererId())
                || !parameters.directories().hasContragent(carRate.transporterId())
                || !carRate.dateTo().isAfter(seaRate.dateFrom())
                || !carRate.dateTo().isAfter(parameters.buildMoment().toLocalDate())
                || !max(seaRate.dateFrom(), carRate.dateFrom())
                        .isBefore(min(seaRate.dateTo(), carRate.dateTo()))) {
            return false;
        }
        Integer effective = seaRate.isAgent()
                && Integer.valueOf(99).equals(seaRate.conditionId())
                ? parameters.agentChartererId() : seaRate.chartererId();
        if (effective == null || !effective.equals(carRate.chartererId())) {
            return false;
        }
        if (carRate.clientId() != null && carRate.clientId() != 0
                && seaRate.chartererId() != null
                && parameters.fullNakCharterers().contains(seaRate.chartererId())
                && normalized(seaRate.clientId()) != normalized(carRate.clientId())) {
            return false;
        }
        return true;
    }

    private static Set<Integer> independentRailDropOffs(Rate seaRate, Rate railRate,
            SearchParameters parameters) {
        if (seaRate.dateTo() == null || railRate.dateTo() == null) {
            return Set.of();
        }
        LocalDate pairEnd = min(seaRate.dateTo(), railRate.dateTo());
        Set<Integer> ids = new TreeSet<>();
        for (Rate candidate : dropOffByPlaceTo.getOrDefault(request.placeTo(), List.of())) {
            if (!dropOffMatches(seaRate, pairEnd, candidate, request.placeTo(),
                    railRate.placeAcross(), parameters)) {
                continue;
            }
            ids.add(candidate.id());
        }
        return ids;
    }

    private static Set<Integer> independentRoadDropOffs(Rate seaRate, Rate carRate,
            SearchParameters parameters) {
        if (seaRate.dateTo() == null || carRate.dateTo() == null) {
            return Set.of();
        }
        LocalDate pairEnd = min(seaRate.dateTo(), carRate.dateTo());
        Set<Integer> ids = new TreeSet<>();
        for (Rate candidate : dropOffByPlaceTo.getOrDefault(carRate.placeFrom(), List.of())) {
            if (!dropOffMatches(seaRate, pairEnd, candidate, carRate.placeFrom(),
                    carRate.placeAcross(), parameters)) {
                continue;
            }
            ids.add(candidate.id());
        }
        return ids;
    }

    private static boolean dropOffMatches(Rate seaRate, LocalDate pairEnd, Rate candidate,
            int placeTo, Integer placeAcross, SearchParameters parameters) {
        return candidate.deliveryType() == parameters.dropOffDeliveryType()
                && candidate.placeTo() == placeTo
                && candidate.unitType() == seaRate.unitType()
                && normalized(candidate.isAlarm()) == normalized(seaRate.isAlarm())
                && seaRate.chartererId() != null
                && seaRate.chartererId().equals(candidate.chartererId())
                && seaRate.transporterId() != null
                && seaRate.transporterId().equals(candidate.transporterId())
                && candidate.placeAcross() != null
                && candidate.placeAcross().equals(placeAcross)
                && candidate.dateFrom() != null && candidate.dateTo() != null
                && !pairEnd.isBefore(candidate.dateFrom())
                && !pairEnd.isAfter(candidate.dateTo());
    }

    private static List<Rate> independentRents(Rate seaRate, Rate railRate) {
        if (seaRate.dateTo() == null || railRate.dateTo() == null) {
            return List.of();
        }
        LocalDate pairEnd = min(seaRate.dateTo(), railRate.dateTo());
        List<Rate> result = new ArrayList<>();
        for (Rate candidate : rentByDirection.getOrDefault(
                directionKey(seaRate.placeFrom(), railRate.placeTo()), List.of())) {
            if (candidate.deliveryType() != Rate.RENT
                    || !Objects.equals(candidate.transporterId(), 12254)
                    || candidate.unitType() != seaRate.unitType()
                    || normalized(candidate.isAlarm()) != normalized(seaRate.isAlarm())
                    || candidate.dateFrom() == null || candidate.dateTo() == null) {
                continue;
            }
            if (!pairEnd.isBefore(candidate.dateFrom())
                    && !pairEnd.isAfter(candidate.dateTo())) {
                result.add(candidate);
            }
        }
        return result;
    }

    private static JointSearchOrchestrator joint() {
        DropOffUnit dropOffUnit = new DropOffUnit(dropOffSet);
        return new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(seaSet), new RailUnit(railSet), dropOffUnit),
                new SocSearchOrchestrator(new SeaUnit(socSet), new RailUnit(railSet),
                        new RentUnit(rentSet)),
                new SeaUnit(seaSet),
                new SingleRateUnit(RateSet.of(concat(direct, endToEnd))),
                new RoadUnit(carSet, dropOffUnit));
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

    private static long count(List<RouteCandidate> candidates, List<Integer> types) {
        return candidates.stream().filter(candidate -> candidate.deliveryTypes().equals(types))
                .count();
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(Collectors.toSet());
    }

    private static Set<Pair> difference(Set<Pair> left, Set<Pair> right) {
        Set<Pair> result = new HashSet<>(left);
        result.removeAll(right);
        return result;
    }

    private static Map<Integer, Rate> byId(List<Rate> rates) {
        return rates.stream().collect(Collectors.toMap(Rate::id, Function.identity()));
    }

    private static Map<Integer, List<Rate>> byPlaceFrom(List<Rate> rates) {
        Map<Integer, List<Rate>> grouped = new HashMap<>();
        for (Rate rate : rates) {
            grouped.computeIfAbsent(rate.placeFrom(), key -> new ArrayList<>()).add(rate);
        }
        Map<Integer, List<Rate>> immutable = new HashMap<>();
        grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
        return Map.copyOf(immutable);
    }

    private static Map<Integer, List<Rate>> byPlaceTo(List<Rate> rates) {
        Map<Integer, List<Rate>> grouped = new HashMap<>();
        for (Rate rate : rates) {
            grouped.computeIfAbsent(rate.placeTo(), key -> new ArrayList<>()).add(rate);
        }
        Map<Integer, List<Rate>> immutable = new HashMap<>();
        grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
        return Map.copyOf(immutable);
    }

    private static Map<Long, List<Rate>> byDirection(List<Rate> rates) {
        Map<Long, List<Rate>> grouped = new HashMap<>();
        for (Rate rate : rates) {
            grouped.computeIfAbsent(directionKey(rate.placeFrom(), rate.placeTo()),
                    key -> new ArrayList<>()).add(rate);
        }
        Map<Long, List<Rate>> immutable = new HashMap<>();
        grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
        return Map.copyOf(immutable);
    }

    private static long directionKey(int from, int to) {
        return ((long) from << 32) ^ (to & 0xffffffffL);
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

    private static String md5(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static TreeRow treeRow(Map<String, String> row) {
        List<Integer> ids = new ArrayList<>();
        for (String value : row.get("ids").replace("{", "").replace("}", "").split(",")) {
            ids.add(Integer.parseInt(value));
        }
        return new TreeRow(
                Integer.parseInt(row.get("id")),
                row.get("key"),
                List.copyOf(ids),
                row.get("services"),
                LocalDate.parse(row.get("date_from")),
                LocalDate.parse(row.get("date_to")),
                Integer.parseInt(row.get("place_from")),
                Integer.parseInt(row.get("place_to")),
                row.get("drop_off_rate_id"),
                row.get("rent_rate_id"),
                row.get("base_place_from_id"),
                row.get("base_place_to_id"),
                Integer.parseInt(row.get("unit_type")));
    }

    record Pair(int seaId, int roadId) {
    }

    record RoadResult(LocalDate dateFrom, LocalDate dateTo, Set<Integer> operationIds) {
    }

    record TreeRow(
            int treeId,
            String key,
            List<Integer> ids,
            String services,
            LocalDate dateFrom,
            LocalDate dateTo,
            int placeFrom,
            int placeTo,
            String dropOffRateId,
            String rentRateId,
            String basePlaceFrom,
            String basePlaceTo,
            int unitType) {
    }
}
