package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-006 structural verification of the saved public-rate response.
 *
 * <p>The expected side is reparsed here from the saved JSON, the saved tree and the eight rate
 * extracts. The production joint search is called without a public-rate filter; the public key set
 * only scopes the comparison, and every candidate outside it is reported separately. Prices,
 * currencies, transit time, ranks and the final SQL selection are not compared.
 */
class Task006PublicRatesTest {

    private static final Path MANIFEST = Path.of("src/test/resources/task-004/sources.json");
    private static final String INDIVIDUAL_KEY = "4ba60002d85ccb7d3c63a3ad7ad51ac2";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static JsonNode manifest;
    private static Map<String, RateSet> sources;
    private static Map<Integer, Integer> operationTypes;
    private static SearchParameters parameters;
    private static SearchRequest request;
    private static List<JsonNode> resultObjects;
    private static List<JsonNode> publicObjects;
    private static List<JsonNode> nonPublicObjects;
    private static Map<String, JsonNode> publicJsonByKey;
    private static Map<String, List<TreeRow>> treeByPublicKey;
    private static Map<String, ExpectedRoute> expectedRoutes;
    private static List<RouteCandidate> jointCandidates;
    private static List<RuntimeRoute> publicRuntime;
    private static long treeRowCount;

    @BeforeAll
    static void loadReference() throws IOException {
        manifest = JSON.readTree(MANIFEST.toFile());
        assertEquals(8, manifest.path("sources").size(), "approved manifest sources");
        MissingColumns missing = new MissingColumns(
                manifest.path("controlledMissingValues").path("clientId").intValue(),
                manifest.path("controlledMissingValues").path("isAgent").booleanValue(),
                manifest.path("controlledMissingValues").path("conditionId").intValue());

        Map<String, RateSet> loaded = new HashMap<>();
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            String sha256 = source.path("sha256").asText();
            assertEquals(sha256, Task004Csv.sha256(path), "SHA-256 of " + path);
            RateSet set = RateCsvLoader.load(path, sha256, missing);
            assertEquals(source.path("rows").asInt(), set.rates().size(), "rows of " + path);
            loaded.put(source.path("key").asText(), set);
        }
        sources = Map.copyOf(loaded);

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
        Set<Integer> nak = new HashSet<>();
        paramNode.path("fullNakCharterers").forEach(node -> nak.add(node.intValue()));
        parameters = new SearchParameters(
                ZonedDateTime.parse(manifest.path("buildMoment").asText()),
                paramNode.path("dropOffDeliveryType").intValue(),
                paramNode.path("agentChartererId").intValue(), nak,
                ReferenceDirectories.assumeComplete());
        assertEquals(LocalDate.of(2024, 4, 5), parameters.buildDate());
        assertEquals(ZoneOffset.ofHours(3), parameters.buildMoment().getOffset());

        JsonNode requestNode = manifest.path("request");
        request = new SearchRequest(requestNode.path("placeFrom").intValue(),
                requestNode.hasNonNull("placeFromExtId")
                        ? requestNode.get("placeFromExtId").intValue() : null,
                requestNode.path("placeTo").intValue(),
                requestNode.path("unitType").intValue());

        JsonNode resultJson = JSON.readTree(Path.of(
                manifest.path("expectedJson").path("path").asText()).toFile());
        assertTrue(resultJson.isArray(), "the saved response must be one JSON array");
        List<JsonNode> objects = new ArrayList<>();
        resultJson.forEach(objects::add);
        resultObjects = List.copyOf(objects);
        assertEquals(manifest.path("expectedJson").path("objects").asInt(),
                resultObjects.size());

        publicObjects = resultObjects.stream()
                .filter(Task006PublicRatesTest::isPublic)
                .toList();
        nonPublicObjects = resultObjects.stream()
                .filter(object -> !isPublic(object))
                .toList();

        Map<String, JsonNode> publicByKey = new LinkedHashMap<>();
        for (JsonNode object : publicObjects) {
            String key = object.path("key_orig").asText();
            assertFalse(key.isEmpty(), "empty key_orig");
            assertNull(publicByKey.put(key, object), "duplicate public JSON key " + key);
        }
        publicJsonByKey = Map.copyOf(publicByKey);

        Map<String, List<TreeRow>> treeRows = new HashMap<>();
        long[] rows = {0};
        Path treePath = Path.of(manifest.path("expectedTree").path("path").asText());
        Set<String> publicKeys = publicJsonByKey.keySet();
        Task004Csv.forEach(treePath, row -> {
            rows[0]++;
            if (publicKeys.contains(row.get("key"))) {
                treeRows.computeIfAbsent(row.get("key"), key -> new ArrayList<>())
                        .add(treeRow(row));
            }
        });
        treeRowCount = rows[0];
        assertEquals(manifest.path("expectedTree").path("rows").asLong(), treeRowCount);
        Map<String, List<TreeRow>> frozenTree = new HashMap<>();
        treeRows.forEach((key, value) -> frozenTree.put(key, List.copyOf(value)));
        treeByPublicKey = Map.copyOf(frozenTree);

        Set<Integer> referencedOperations = new HashSet<>();
        for (List<TreeRow> rowsForKey : treeByPublicKey.values()) {
            for (TreeRow tree : rowsForKey) {
                Integer dropOffId = optionalInt(tree.dropOffRateId());
                Integer rentId = optionalInt(tree.rentRateId());
                if (dropOffId != null) {
                    referencedOperations.add(dropOffId);
                }
                if (rentId != null) {
                    referencedOperations.add(rentId);
                }
            }
        }
        operationTypes = operationTypeMap(referencedOperations);

        Map<String, ExpectedRoute> expected = new LinkedHashMap<>();
        for (String key : publicJsonByKey.keySet()) {
            List<TreeRow> matches = treeByPublicKey.get(key);
            assertNotNull(matches, "tree row for public key " + key);
            assertEquals(1, matches.size(), "tree rows for public key " + key);
            expected.put(key, expectedRoute(key, matches.get(0)));
        }
        expectedRoutes = Map.copyOf(expected);

        jointCandidates = joint().search(request, parameters);
        List<RuntimeRoute> runtime = new ArrayList<>();
        for (RouteCandidate candidate : jointCandidates) {
            JsonNode json = publicJsonByKey.get(candidate.key());
            if (json != null) {
                runtime.add(runtimeRoute(candidate, json));
            }
        }
        publicRuntime = List.copyOf(runtime);

        Set<Integer> requiredOperations = new HashSet<>();
        for (RouteCandidate candidate : jointCandidates) {
            requiredOperations.addAll(candidate.operationIds());
        }
        for (ExpectedRoute route : expectedRoutes.values()) {
            if (route.operationId() != null) {
                requiredOperations.add(route.operationId());
            }
        }
        Set<Integer> missingTypes = new HashSet<>(requiredOperations);
        missingTypes.removeAll(operationTypes.keySet());
        if (!missingTypes.isEmpty()) {
            Map<Integer, Integer> extended = new HashMap<>(operationTypes);
            extended.putAll(operationTypeMap(missingTypes));
            operationTypes = Map.copyOf(extended);
        }
        assertEquals(requiredOperations, operationTypes.keySet(),
                "referenced operation rates");

        // The eight full extracts are no longer needed and must not stay referenced in the shared
        // Gradle test JVM after the compact expected/runtime state has been built.
        sources = null;
    }

    @Test
    void verifiesManifestPublicFilterAndTreeControls() throws IOException {
        assertEquals(254, resultObjects.size(), "JSON objects before the filter");
        assertEquals(738, detailCount(resultObjects), "JSON details before the filter");
        assertEquals(253, publicObjects.size(), "public JSON objects");
        assertEquals(735, detailCount(publicObjects), "public JSON details");
        assertEquals(publicObjects.size(), publicJsonByKey.size(), "unique public keys");

        Set<String> excluded = nonPublicObjects.stream()
                .map(object -> object.path("key_orig").asText())
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(1, nonPublicObjects.size(), "individual objects");
        assertEquals(Set.of(INDIVIDUAL_KEY), excluded, "excluded individual key");
        assertEquals(112, nonPublicObjects.get(0).path("client_id").asInt());

        JsonNode savedRequest = JSON.readTree(Path.of(
                manifest.path("savedRequest").path("path").asText()).toFile());
        LocalDate requestDate = LocalDate.parse(savedRequest.path("on_date").asText());
        assertEquals(LocalDate.of(2024, 4, 3), requestDate, "saved request date");
        assertNotEquals(requestDate, parameters.buildDate(),
                "request date and controlled build moment stay separate");
        assertEquals(LocalDate.of(2024, 4, 5), parameters.buildDate());
        assertEquals(ZonedDateTime.parse("2024-04-05T00:00:00+03:00"),
                parameters.buildMoment(), "controlled build moment");

        assertEquals(253, treeByPublicKey.size(), "tree keys matching the public JSON");
        Map<Integer, Long> rowsPerKey = new TreeMap<>();
        for (Map.Entry<String, List<TreeRow>> entry : treeByPublicKey.entrySet()) {
            String key = entry.getKey();
            assertEquals(1, entry.getValue().size(), "tree row multiplicity for " + key);
            rowsPerKey.merge(entry.getValue().size(), 1L, Long::sum);
            TreeRow tree = entry.getValue().get(0);
            assertEquals(72, tree.basePlaceTo(), "base delivery of " + key);
            assertEquals(tree.dateTo(),
                    LocalDate.parse(publicJsonByKey.get(key).path("date_to").asText()),
                    "date_to link of " + key);
        }
        assertEquals(Map.of(1, 253L), rowsPerKey, "rows per public tree key");

        System.out.println("TASK-006 AC-001: digests of 8 sources, tree, JSON and request verified;"
                + " JSON 254 objects / 738 details; public 253 / 735;"
                + " excluded " + excluded + "; tree rows per key " + rowsPerKey
                + "; date_to matches 253; base delivery 72 for 253; tree rows " + treeRowCount);
    }

    @Test
    void filtersClientIdByExactNumericZero() throws IOException {
        assertTrue(isPublic(JSON.readTree("{\"client_id\":0}")), "integer zero");
        assertTrue(isPublic(JSON.readTree("{\"client_id\":0.0}")), "decimal zero");
        assertFalse(isPublic(JSON.readTree("{\"client_id\":0.5}")), "fraction must not truncate");
        assertFalse(isPublic(JSON.readTree("{\"client_id\":4294967296}")),
                "value beyond the int range must not truncate");
        assertFalse(isPublic(JSON.readTree("{\"client_id\":\"0\"}")),
                "a numeric string is not a numeric client_id");
        assertFalse(isPublic(JSON.readTree("{\"client_id\":1}")), "non-zero client");
    }

    @Test
    void matchesEveryPublicKeyWithExactlyOneJointCandidate() {
        Map<String, List<RouteCandidate>> byKey = jointCandidates.stream()
                .collect(Collectors.groupingBy(RouteCandidate::key, LinkedHashMap::new,
                        Collectors.toList()));

        // Report each missing or repeated key before the aggregate counts: a removed or doubled
        // candidate must name its key and multiplicity instead of only changing 330.
        Set<String> expectedKeys = expectedRoutes.keySet();
        List<String> keyIssues = candidateKeyIssues(expectedKeys, byKey);
        assertTrue(keyIssues.isEmpty(), () -> "candidate key differences:\n"
                + String.join("\n", keyIssues));

        assertEquals(330, jointCandidates.size(), "full controlled candidate set");
        assertEquals(jointCandidates.size(), byKey.size(), "joint candidate keys must be unique");
        assertEquals(253, publicRuntime.size(), "public runtime candidates");

        Set<String> outside = new TreeSet<>(byKey.keySet());
        outside.removeAll(expectedKeys);
        assertEquals(77, outside.size(), "candidate keys outside the public slice " + outside);
        assertTrue(outside.contains(INDIVIDUAL_KEY),
                "the individual key stays outside the public slice");
        Map<List<Integer>, Long> outsideByTopology = outside.stream()
                .map(key -> byKey.get(key).get(0))
                .collect(Collectors.groupingBy(RouteCandidate::deliveryTypes,
                        Collectors.counting()));
        assertEquals(Map.of(
                List.of(215, 214), 32L,
                List.of(995, 214), 25L,
                List.of(215, 1222), 20L), outsideByTopology, "outside candidates by topology");

        assertClean(compareStructure(expectedRoutes, publicRuntime));
        for (RouteCandidate candidate : jointCandidates) {
            assertOperationSourceType(candidate);
        }

        System.out.println("TASK-006 AC-002: joint candidates " + jointCandidates.size()
                + "; public matched " + publicRuntime.size()
                + "; outside " + outside.size() + " " + outside);
    }

    @Test
    void matchesDeliveryProjectionAndDetailMultisets() {
        assertEquals(253, publicRuntime.size(), "public runtime candidates");
        assertClean(comparePresentation(expectedRoutes, publicRuntime));
        assertEquals(735, expectedRoutes.values().stream()
                .mapToInt(route -> route.deliveryTypes().size()
                        + (route.operationId() == null ? 0 : 1)).sum(), "expected details");

        Map<Integer, Long> projected = publicRuntime.stream()
                .collect(Collectors.groupingBy(RuntimeRoute::jsonBasePlaceTo,
                        TreeMap::new, Collectors.counting()));
        assertEquals(Map.of(59, 17L, 65, 21L, 72, 215L), projected,
                "saved base_place_to projection");

        Map<List<Integer>, Long> topology = expectedRoutes.values().stream()
                .collect(Collectors.groupingBy(ExpectedRoute::deliveryTypes,
                        LinkedHashMap::new, Collectors.counting()));
        List<List<Integer>> matrixOrder = List.of(
                List.of(215, 214), List.of(995, 214), List.of(215, 1222),
                List.of(952), List.of(519));
        List<Long> counts = matrixOrder.stream().map(topology::get).toList();
        assertEquals(List.of(107L, 96L, 38L, 10L, 2L), counts,
                "topology counts in matrix order");

        long seaRoad = topology.get(List.of(215, 1222));
        assertEquals(38, seaRoad, "Sea -> Road public routes");
        assertEquals(215, publicRuntime.size() - seaRoad, "remaining public projections");
        long projected59 = publicRuntime.stream()
                .filter(runtime -> runtime.jsonBasePlaceTo() == 59).count();
        long projected65 = publicRuntime.stream()
                .filter(runtime -> runtime.jsonBasePlaceTo() == 65).count();
        assertEquals(17, projected59, "Sea -> Road projection 59");
        assertEquals(21, projected65, "Sea -> Road projection 65");

        long dropOffLinks = treeByPublicKey.values().stream()
                .flatMap(List::stream)
                .filter(tree -> !tree.dropOffRateId().isEmpty())
                .count();
        long rentLinks = treeByPublicKey.values().stream()
                .flatMap(List::stream)
                .filter(tree -> !tree.rentRateId().isEmpty())
                .count();
        assertEquals(145, dropOffLinks, "Drop Off links");
        assertEquals(96, rentLinks, "Rent links");
        assertEquals(145, expectedRoutes.values().stream()
                .filter(route -> Integer.valueOf(259).equals(route.operationType())).count());
        assertEquals(96, expectedRoutes.values().stream()
                .filter(route -> Integer.valueOf(996).equals(route.operationType())).count());

        System.out.println("TASK-006 AC-003: details 735; projection " + projected
                + "; topologies " + counts + "; Sea->Road 38, others 215;"
                + " drop off links 145; rent links 96");
    }

    @Test
    void acceptsPermutationOfObjectsAndDetailRows() {
        Map<String, ExpectedRoute> expected = sampleExpected();
        List<RuntimeRoute> actual = sampleActual(expected);

        List<RuntimeRoute> permuted = new ArrayList<>();
        for (int i = actual.size() - 1; i >= 0; i--) {
            RuntimeRoute route = actual.get(i);
            List<Detail> details = new ArrayList<>(route.jsonDetails());
            Collections.reverse(details);
            permuted.add(new RuntimeRoute(route.candidate(), details,
                    route.jsonBasePlaceFrom(), route.jsonBasePlaceTo(), route.jsonDateTo()));
        }

        assertClean(compareStructure(expected, permuted));
        assertClean(comparePresentation(expected, permuted));
    }

    @Test
    void rejectsMissingAndRepeatedKeysWithKeyAndField() {
        Map<String, ExpectedRoute> expected = sampleExpected();
        List<RuntimeRoute> actual = sampleActual(expected);

        List<RuntimeRoute> missing = actual.stream()
                .filter(route -> !route.candidate().key().equals("route-direct"))
                .toList();
        assertIssue(compareStructure(expected, missing), "route-direct", "key");

        List<RuntimeRoute> repeated = new ArrayList<>(actual);
        repeated.add(actual.get(0));
        assertIssue(compareStructure(expected, repeated),
                actual.get(0).candidate().key(), "key");
    }

    @Test
    void reportsMissingAndRepeatedCandidateKeysWithMultiplicity() {
        RouteCandidate direct = new RouteCandidate(List.of(952), List.of(1001), "route-direct",
                2, 72, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30), Set.of(), null);
        RouteCandidate road = new RouteCandidate(List.of(215, 1222), List.of(2001, 2002),
                "route-road", 2, 72, LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30),
                Set.of(259), 59);
        Set<String> expected = Set.of("route-direct", "route-road");

        Map<String, List<RouteCandidate>> withoutDirect = new LinkedHashMap<>();
        withoutDirect.put("route-road", List.of(road));
        List<String> missing = candidateKeyIssues(expected, withoutDirect);
        assertIssue(missing, "route-direct", "key");
        assertTrue(missing.get(0).contains("actual=missing"), () -> missing.toString());

        Map<String, List<RouteCandidate>> doubledDirect = new LinkedHashMap<>();
        doubledDirect.put("route-direct", List.of(direct, direct));
        doubledDirect.put("route-road", List.of(road));
        List<String> repeated = candidateKeyIssues(expected, doubledDirect);
        assertIssue(repeated, "route-direct", "key");
        assertTrue(repeated.get(0).contains("actual=repeated x2"), () -> repeated.toString());
    }

    @Test
    void rejectsOperationPlaceAndDetailMismatchesWithKeyAndField() {
        Map<String, ExpectedRoute> expected = sampleExpected();
        List<RuntimeRoute> actual = sampleActual(expected);
        RuntimeRoute road = actual.get(1);
        assertEquals("route-road", road.candidate().key());

        RouteCandidate wrongOperations = new RouteCandidate(road.candidate().deliveryTypes(),
                road.candidate().rateIds(), road.candidate().key(),
                road.candidate().placeFrom(), road.candidate().placeTo(),
                road.candidate().dateFrom(), road.candidate().dateTo(),
                Set.of(260), road.candidate().operationPlace());
        RuntimeRoute wrongOperation = new RuntimeRoute(wrongOperations,
                road.jsonDetails(), road.jsonBasePlaceFrom(), road.jsonBasePlaceTo(),
                road.jsonDateTo());
        assertIssue(compareStructure(expected, replace(actual, "route-road", wrongOperation)),
                "route-road", "operationIds");

        RuntimeRoute wrongPlace = new RuntimeRoute(road.candidate(), road.jsonDetails(),
                road.jsonBasePlaceFrom(), 72, road.jsonDateTo());
        assertIssue(comparePresentation(expected, replace(actual, "route-road", wrongPlace)),
                "route-road", "jsonBasePlaceTo");

        // Java-side projection: the saved JSON value must be checked against the candidate.
        RouteCandidate shiftedPlace = new RouteCandidate(road.candidate().deliveryTypes(),
                road.candidate().rateIds(), road.candidate().key(),
                road.candidate().placeFrom(), road.candidate().placeTo(),
                road.candidate().dateFrom(), road.candidate().dateTo(),
                road.candidate().operationIds(), 65);
        RuntimeRoute wrongJavaPlace = new RuntimeRoute(shiftedPlace, road.jsonDetails(),
                road.jsonBasePlaceFrom(), road.jsonBasePlaceTo(), road.jsonDateTo());
        assertIssue(comparePresentation(expected, replace(actual, "route-road", wrongJavaPlace)),
                "route-road", "jsonBasePlaceTo");

        // Java-side detail types: the tree no longer supplies the leg types for presentation.
        RouteCandidate shiftedTypes = new RouteCandidate(List.of(215, 214),
                road.candidate().rateIds(), road.candidate().key(),
                road.candidate().placeFrom(), road.candidate().placeTo(),
                road.candidate().dateFrom(), road.candidate().dateTo(),
                road.candidate().operationIds(), road.candidate().operationPlace());
        RuntimeRoute wrongJavaTypes = new RuntimeRoute(shiftedTypes, road.jsonDetails(),
                road.jsonBasePlaceFrom(), road.jsonBasePlaceTo(), road.jsonDateTo());
        assertIssue(comparePresentation(expected, replace(actual, "route-road", wrongJavaTypes)),
                "route-road", "details");

        List<Detail> wrongTypes = new ArrayList<>(road.jsonDetails());
        Detail first = wrongTypes.get(0);
        wrongTypes.set(0, new Detail(first.id(), 999));
        RuntimeRoute wrongType = new RuntimeRoute(road.candidate(), wrongTypes,
                road.jsonBasePlaceFrom(), road.jsonBasePlaceTo(), road.jsonDateTo());
        assertIssue(comparePresentation(expected, replace(actual, "route-road", wrongType)),
                "route-road", "details");

        List<Detail> repeatedDetail = new ArrayList<>(road.jsonDetails());
        repeatedDetail.add(repeatedDetail.get(0));
        RuntimeRoute extraDetail = new RuntimeRoute(road.candidate(), repeatedDetail,
                road.jsonBasePlaceFrom(), road.jsonBasePlaceTo(), road.jsonDateTo());
        assertIssue(comparePresentation(expected, replace(actual, "route-road", extraDetail)),
                "route-road", "details");
    }

    private static boolean isPublic(JsonNode object) {
        JsonNode clientId = object.path("client_id");
        // Compare the exact numeric value: asInt() would truncate 0.5 and 4294967296 to zero.
        return clientId.isNumber() && clientId.decimalValue().signum() == 0;
    }

    private static int detailCount(List<JsonNode> objects) {
        return objects.stream().mapToInt(object -> object.path("detail").size()).sum();
    }

    private static void assertDigest(JsonNode reference, String name) throws IOException {
        Path path = Path.of(reference.path("path").asText());
        assertEquals(reference.path("sha256").asText(), Task004Csv.sha256(path),
                name + " SHA-256 of " + path);
    }

    private static ExpectedRoute expectedRoute(String key, TreeRow tree) {
        List<Integer> types = tree.services();
        List<Integer> ids = tree.ids();
        assertEquals(types.size(), ids.size(), "leg count of " + key);

        Integer dropOffId = optionalInt(tree.dropOffRateId());
        Integer rentId = optionalInt(tree.rentRateId());
        boolean single = types.equals(List.of(952)) || types.equals(List.of(519));
        boolean soc = types.equals(List.of(995, 214));
        Integer operationId;
        int operationType;
        if (single) {
            assertNull(dropOffId, "unexpected Drop Off column of " + key);
            assertNull(rentId, "unexpected Rent column of " + key);
            operationId = null;
            operationType = 0;
        } else if (soc) {
            assertNull(dropOffId, "unexpected Drop Off column of " + key);
            assertNotNull(rentId, "missing Rent column of " + key);
            assertOperation(rentId, 996, key);
            operationId = rentId;
            operationType = operationTypes.get(rentId);
        } else {
            assertNotNull(dropOffId, "missing Drop Off column of " + key);
            assertNull(rentId, "unexpected Rent column of " + key);
            assertOperation(dropOffId, 259, key);
            operationId = dropOffId;
            operationType = operationTypes.get(dropOffId);
        }

        Integer operationPlace = types.equals(List.of(215, 1222)) ? tree.placeFrom() : null;
        return new ExpectedRoute(key, ids, types, tree.basePlaceFrom(), tree.basePlaceTo(),
                operationId, operationType, operationPlace, tree.dateTo(), tree.treeId());
    }

    private static void assertOperation(int operationId, int expectedType, String key) {
        Integer actualType = operationTypes.get(operationId);
        assertNotNull(actualType, "operation " + operationId + " is absent for " + key);
        assertEquals(expectedType, actualType.intValue(),
                "operation type of " + operationId + " for " + key);
    }

    private static Map<Integer, Integer> operationTypeMap(Set<Integer> ids) {
        Map<Integer, Integer> types = new HashMap<>();
        addOperationTypes(types, sources.get("dropoff").rates(), ids);
        addOperationTypes(types, sources.get("rent").rates(), ids);
        return Map.copyOf(types);
    }

    private static void addOperationTypes(Map<Integer, Integer> types, List<Rate> rates,
            Set<Integer> ids) {
        for (Rate rate : rates) {
            if (ids.contains(rate.id())) {
                Integer previous = types.put(rate.id(), rate.deliveryType());
                assertNull(previous, "operation id in two extracts " + rate.id());
            }
        }
    }

    private static void assertOperationSourceType(RouteCandidate candidate) {
        List<Integer> types = candidate.deliveryTypes();
        if (types.equals(List.of(952)) || types.equals(List.of(519))) {
            assertEquals(Set.of(), candidate.operationIds(),
                    "operation set of " + candidate.key());
            return;
        }
        boolean soc = types.equals(List.of(995, 214));
        int expectedType = soc ? 996 : 259;
        for (int operationId : candidate.operationIds()) {
            Integer actualType = operationTypes.get(operationId);
            assertNotNull(actualType, "operation " + operationId + " of " + candidate.key());
            assertEquals(expectedType, actualType.intValue(),
                    "operation type of " + operationId + " for " + candidate.key());
        }
    }

    private static RuntimeRoute runtimeRoute(RouteCandidate candidate, JsonNode json) {
        List<Detail> details = new ArrayList<>();
        json.path("detail").forEach(detail -> details.add(
                new Detail(detail.path("id").asText(), detail.path("type_id").asInt())));
        return new RuntimeRoute(candidate, details, json.path("base_place_from").asInt(),
                json.path("base_place_to").asInt(),
                LocalDate.parse(json.path("date_to").asText()));
    }

    private static JointSearchOrchestrator joint() {
        DropOffUnit dropOffUnit = new DropOffUnit(sources.get("dropoff"));
        return new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(sources.get("sea")),
                        new RailUnit(sources.get("rail")), dropOffUnit),
                new SocSearchOrchestrator(new SeaUnit(sources.get("socsea")),
                        new RailUnit(sources.get("rail")), new RentUnit(sources.get("rent"))),
                new SeaUnit(sources.get("sea")),
                new SingleRateUnit(RateSet.of(concat(
                        sources.get("direct").rates(), sources.get("endtoend").rates()))),
                new RoadUnit(sources.get("car"), dropOffUnit));
    }

    private static List<Rate> concat(List<Rate> first, List<Rate> second) {
        List<Rate> result = new ArrayList<>(first);
        result.addAll(second);
        return result;
    }

    private static TreeRow treeRow(Map<String, String> row) {
        return new TreeRow(
                Integer.parseInt(row.get("id")),
                parseList(row.get("ids")),
                parseList(row.get("services")),
                LocalDate.parse(row.get("date_to")),
                Integer.parseInt(row.get("place_from")),
                Integer.parseInt(row.get("base_place_from_id")),
                Integer.parseInt(row.get("base_place_to_id")),
                row.get("drop_off_rate_id"),
                row.get("rent_rate_id"));
    }

    private static List<Integer> parseList(String text) {
        List<Integer> values = new ArrayList<>();
        for (String value : text.replace("{", "").replace("}", "").split(",")) {
            values.add(Integer.parseInt(value.trim()));
        }
        return List.copyOf(values);
    }

    private static Integer optionalInt(String text) {
        return text == null || text.isEmpty() ? null : Integer.valueOf(text);
    }

    private static List<String> compareStructure(Map<String, ExpectedRoute> expected,
            List<RuntimeRoute> actual) {
        List<String> issues = new ArrayList<>();
        Map<String, List<RuntimeRoute>> byKey = byKey(actual);
        addDuplicateIssues(issues, byKey);
        for (ExpectedRoute route : expected.values()) {
            List<RuntimeRoute> matches = byKey.getOrDefault(route.key(), List.of());
            if (matches.isEmpty()) {
                issues.add(issue(route.key(), "key", "present", "missing"));
                continue;
            }
            RouteCandidate candidate = matches.get(0).candidate();
            check(issues, route.key(), "rateIds", route.rateIds(), candidate.rateIds());
            check(issues, route.key(), "deliveryTypes",
                    route.deliveryTypes(), candidate.deliveryTypes());
            check(issues, route.key(), "basePlaceFrom",
                    route.basePlaceFrom(), candidate.placeFrom());
            check(issues, route.key(), "basePlaceTo",
                    route.basePlaceTo(), candidate.placeTo());
            check(issues, route.key(), "operationPlace",
                    route.operationPlace(), candidate.operationPlace());
            if (route.operationId() == null) {
                if (!candidate.operationIds().isEmpty()) {
                    issues.add(issue(route.key(), "operationIds",
                            "empty", candidate.operationIds()));
                }
            } else if (!candidate.operationIds().contains(route.operationId())) {
                issues.add(issue(route.key(), "operationIds",
                        "contains " + route.operationId(), candidate.operationIds()));
            }
        }
        return List.copyOf(issues);
    }

    private static List<String> comparePresentation(Map<String, ExpectedRoute> expected,
            List<RuntimeRoute> actual) {
        List<String> issues = new ArrayList<>();
        Map<String, List<RuntimeRoute>> byKey = byKey(actual);
        addDuplicateIssues(issues, byKey);
        for (ExpectedRoute route : expected.values()) {
            List<RuntimeRoute> matches = byKey.getOrDefault(route.key(), List.of());
            if (matches.isEmpty()) {
                issues.add(issue(route.key(), "key", "present", "missing"));
                continue;
            }
            RuntimeRoute runtime = matches.get(0);
            RouteCandidate candidate = runtime.candidate();
            // Rule 3: the saved JSON projection is derived from the Java candidate, not the tree.
            check(issues, route.key(), "jsonBasePlaceFrom",
                    candidate.placeFrom(), runtime.jsonBasePlaceFrom());
            check(issues, route.key(), "jsonBasePlaceTo",
                    projectedPlace(candidate), runtime.jsonBasePlaceTo());
            check(issues, route.key(), "dateTo", route.dateTo(), runtime.jsonDateTo());
            // Rule 4: detail types come from the Java legs; the tree row only gives the ID prefix
            // and the SQL-selected operation ID.
            List<Detail> expectedDetails = expectedDetails(route, candidate);
            if (!multiset(expectedDetails).equals(multiset(runtime.jsonDetails()))) {
                issues.add(issue(route.key(), "details", expectedDetails,
                        detailDifference(expectedDetails, runtime.jsonDetails())));
            }
        }
        return List.copyOf(issues);
    }

    private static int projectedPlace(RouteCandidate candidate) {
        if (candidate.deliveryTypes().equals(List.of(215, 1222))) {
            Integer operationPlace = candidate.operationPlace();
            assertNotNull(operationPlace, "operationPlace of " + candidate.key());
            return operationPlace;
        }
        return candidate.placeTo();
    }

    private static List<Detail> expectedDetails(ExpectedRoute route, RouteCandidate candidate) {
        List<Detail> details = new ArrayList<>();
        for (int type : candidate.deliveryTypes()) {
            details.add(new Detail(route.treeId() + "_" + type, type));
        }
        if (route.operationId() != null) {
            details.add(new Detail(route.treeId() + "_" + route.operationType(),
                    route.operationType()));
        }
        return List.copyOf(details);
    }

    private static List<String> candidateKeyIssues(Set<String> expectedKeys,
            Map<String, List<RouteCandidate>> byKey) {
        List<String> issues = new ArrayList<>();
        for (String key : new TreeSet<>(expectedKeys)) {
            if (!byKey.containsKey(key)) {
                issues.add(issue(key, "key", "exactly one candidate", "missing"));
            }
        }
        for (Map.Entry<String, List<RouteCandidate>> entry : byKey.entrySet()) {
            if (entry.getValue().size() != 1) {
                issues.add(issue(entry.getKey(), "key", "exactly one candidate",
                        "repeated x" + entry.getValue().size()));
            }
        }
        return List.copyOf(issues);
    }

    private static Map<String, List<RuntimeRoute>> byKey(List<RuntimeRoute> actual) {
        Map<String, List<RuntimeRoute>> byKey = new LinkedHashMap<>();
        for (RuntimeRoute route : actual) {
            byKey.computeIfAbsent(route.candidate().key(), key -> new ArrayList<>()).add(route);
        }
        return byKey;
    }

    private static void addDuplicateIssues(List<String> issues,
            Map<String, List<RuntimeRoute>> byKey) {
        for (Map.Entry<String, List<RuntimeRoute>> entry : byKey.entrySet()) {
            if (entry.getValue().size() > 1) {
                issues.add(issue(entry.getKey(), "key",
                        "one", "repeated " + entry.getValue().size()));
            }
        }
    }

    private static void check(List<String> issues, String key, String field,
            Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) {
            issues.add(issue(key, field, expected, actual));
        }
    }

    private static String issue(String key, String field, Object expected, Object actual) {
        return "key=" + key + " field=" + field
                + " expected=" + expected + " actual=" + actual;
    }

    private static Map<Detail, Long> multiset(List<Detail> details) {
        return details.stream().collect(Collectors.groupingBy(Function.identity(),
                Collectors.counting()));
    }

    private static String detailDifference(List<Detail> expected, List<Detail> actual) {
        Map<Detail, Long> left = multiset(expected);
        Map<Detail, Long> right = multiset(actual);
        Set<Detail> all = new LinkedHashSet<>(left.keySet());
        all.addAll(right.keySet());
        List<String> differences = new ArrayList<>();
        for (Detail detail : all) {
            long expectedCount = left.getOrDefault(detail, 0L);
            long actualCount = right.getOrDefault(detail, 0L);
            if (expectedCount != actualCount) {
                differences.add(detail + " expected " + expectedCount
                        + " actual " + actualCount);
            }
        }
        return String.join("; ", differences);
    }

    private static void assertClean(List<String> issues) {
        assertTrue(issues.isEmpty(), () -> "comparison differences:\n"
                + String.join("\n", issues));
    }

    private static void assertIssue(List<String> issues, String key, String field) {
        assertTrue(issues.stream().anyMatch(issue ->
                        issue.contains("key=" + key + " field=" + field)),
                () -> "expected " + key + " / " + field + " in " + issues);
    }

    private static Map<String, ExpectedRoute> sampleExpected() {
        Map<String, ExpectedRoute> expected = new LinkedHashMap<>();
        expected.put("route-direct", new ExpectedRoute(
                "route-direct", List.of(1001), List.of(952), 2, 72,
                null, 0, null, LocalDate.of(2024, 4, 30), 11));
        expected.put("route-road", new ExpectedRoute(
                "route-road", List.of(2001, 2002), List.of(215, 1222), 2, 72,
                259, 259, 59, LocalDate.of(2024, 4, 30), 22));
        return expected;
    }

    private static List<RuntimeRoute> sampleActual(Map<String, ExpectedRoute> expected) {
        List<RuntimeRoute> actual = new ArrayList<>();
        for (ExpectedRoute route : expected.values()) {
            Set<Integer> operations = route.operationId() == null
                    ? Set.of() : Set.of(route.operationId());
            RouteCandidate candidate = new RouteCandidate(route.deliveryTypes(),
                    route.rateIds(), route.key(), route.basePlaceFrom(), route.basePlaceTo(),
                    LocalDate.of(2024, 4, 1), route.dateTo(), operations,
                    route.operationPlace());
            List<Detail> jsonDetails = new ArrayList<>();
            for (int type : route.deliveryTypes()) {
                jsonDetails.add(new Detail(route.treeId() + "_" + type, type));
            }
            if (route.operationId() != null) {
                jsonDetails.add(new Detail(route.treeId() + "_" + route.operationType(),
                        route.operationType()));
            }
            actual.add(new RuntimeRoute(candidate, jsonDetails, candidate.placeFrom(),
                    projectedPlace(candidate), route.dateTo()));
        }
        return actual;
    }

    private static List<RuntimeRoute> replace(List<RuntimeRoute> routes, String key,
            RuntimeRoute replacement) {
        List<RuntimeRoute> result = new ArrayList<>();
        for (RuntimeRoute route : routes) {
            result.add(route.candidate().key().equals(key) ? replacement : route);
        }
        return result;
    }

    record Detail(String id, int typeId) {
        Detail {
            Objects.requireNonNull(id, "id");
        }
    }

    record TreeRow(
            int treeId,
            List<Integer> ids,
            List<Integer> services,
            LocalDate dateTo,
            int placeFrom,
            int basePlaceFrom,
            int basePlaceTo,
            String dropOffRateId,
            String rentRateId) {

        TreeRow {
            ids = List.copyOf(ids);
            services = List.copyOf(services);
            Objects.requireNonNull(dateTo, "dateTo");
            Objects.requireNonNull(dropOffRateId, "dropOffRateId");
            Objects.requireNonNull(rentRateId, "rentRateId");
        }
    }

    record ExpectedRoute(
            String key,
            List<Integer> rateIds,
            List<Integer> deliveryTypes,
            int basePlaceFrom,
            int basePlaceTo,
            Integer operationId,
            int operationType,
            Integer operationPlace,
            LocalDate dateTo,
            int treeId) {

        ExpectedRoute {
            Objects.requireNonNull(key, "key");
            rateIds = List.copyOf(rateIds);
            deliveryTypes = List.copyOf(deliveryTypes);
            Objects.requireNonNull(dateTo, "dateTo");
        }
    }

    record RuntimeRoute(
            RouteCandidate candidate,
            List<Detail> jsonDetails,
            int jsonBasePlaceFrom,
            int jsonBasePlaceTo,
            LocalDate jsonDateTo) {

        RuntimeRoute {
            Objects.requireNonNull(candidate, "candidate");
            jsonDetails = List.copyOf(jsonDetails);
            Objects.requireNonNull(jsonDateTo, "jsonDateTo");
        }
    }
}
