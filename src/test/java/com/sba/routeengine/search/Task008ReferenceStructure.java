package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * TASK-006 structural and presentation comparison against the saved SQL slice.
 *
 * <p>The expected side is derived from the already verified saved JSON, tree and the loaded
 * snapshot sources; the actual side is the joint candidate list of one mode. Every difference names
 * the key, field, expected and actual value (including multiplicity) so a series is rejected before
 * warmup instead of comparing only modes with each other.
 */
final class Task008ReferenceStructure {

    private static final ObjectMapper JSON = new ObjectMapper();

    private Task008ReferenceStructure() {
    }

    static List<String> differences(JsonNode manifest, Map<String, RateSet> sources,
            List<RouteCandidate> jointCandidates) throws IOException {
        return load(manifest, sources, jointCandidates).differences(jointCandidates);
    }

    static List<List<String>> differencesForModes(JsonNode manifest, Map<String, RateSet> sources,
            List<List<RouteCandidate>> candidatesByMode) throws IOException {
        List<RouteCandidate> all = new ArrayList<>();
        for (List<RouteCandidate> candidates : candidatesByMode) {
            all.addAll(candidates);
        }
        Reference reference = load(manifest, sources, all);
        List<List<String>> result = new ArrayList<>();
        for (List<RouteCandidate> candidates : candidatesByMode) {
            result.add(reference.differences(candidates));
        }
        return List.copyOf(result);
    }

    private static Reference load(JsonNode manifest, Map<String, RateSet> sources,
            List<RouteCandidate> candidatesForOperations) throws IOException {
        List<String> issues = new ArrayList<>();

        JsonNode resultJson = JSON.readTree(Path.of(
                manifest.path("expectedJson").path("path").asText()).toFile());
        if (!resultJson.isArray()) {
            issues.add("field=expectedJson expected=array actual=" + resultJson.getNodeType());
            return new Reference(Map.of(), Map.of(), Map.of(), List.copyOf(issues));
        }

        Map<String, JsonNode> publicJsonByKey = new LinkedHashMap<>();
        Map<String, Long> publicKeyCounts = new LinkedHashMap<>();
        for (JsonNode object : resultJson) {
            if (!isPublic(object)) {
                continue;
            }
            String key = object.path("key_orig").asText();
            if (key.isEmpty()) {
                issues.add(issue("", "key_orig", "non-empty", "empty"));
            }
            publicKeyCounts.merge(key, 1L, Long::sum);
            publicJsonByKey.putIfAbsent(key, object);
        }
        for (Map.Entry<String, Long> entry : publicKeyCounts.entrySet()) {
            if (entry.getValue() != 1) {
                issues.add(issue(entry.getKey(), "jsonKey", 1, "repeated x" + entry.getValue()));
            }
        }

        Path treePath = Path.of(manifest.path("expectedTree").path("path").asText());
        Map<String, List<TreeRow>> treeRows = new LinkedHashMap<>();
        Set<String> publicKeys = publicJsonByKey.keySet();
        Task004Csv.forEach(treePath, row -> {
            if (publicKeys.contains(row.get("key"))) {
                treeRows.computeIfAbsent(row.get("key"), key -> new ArrayList<>())
                        .add(treeRow(row));
            }
        });

        Set<Integer> requiredOperations = new HashSet<>();
        for (List<TreeRow> rows : treeRows.values()) {
            for (TreeRow tree : rows) {
                Integer dropOffId = optionalInt(tree.dropOffRateId());
                Integer rentId = optionalInt(tree.rentRateId());
                if (dropOffId != null) {
                    requiredOperations.add(dropOffId);
                }
                if (rentId != null) {
                    requiredOperations.add(rentId);
                }
            }
        }
        for (RouteCandidate candidate : candidatesForOperations) {
            requiredOperations.addAll(candidate.operationIds());
        }
        Map<Integer, Integer> operationTypes = operationTypeMap(sources, requiredOperations);

        Map<String, ExpectedRoute> expectedRoutes = new LinkedHashMap<>();
        for (String key : publicJsonByKey.keySet()) {
            List<TreeRow> matches = treeRows.getOrDefault(key, List.of());
            if (matches.size() != 1) {
                issues.add(issue(key, "treeRow", 1,
                        matches.isEmpty() ? "missing" : "repeated x" + matches.size()));
                continue;
            }
            expectedRoutes.put(key, expectedRoute(key, matches.get(0), operationTypes, issues));
        }
        return new Reference(publicJsonByKey, expectedRoutes, operationTypes,
                List.copyOf(issues));
    }

    private static boolean isPublic(JsonNode object) {
        JsonNode clientId = object.path("client_id");
        return clientId.isNumber() && clientId.decimalValue().signum() == 0;
    }

    private static ExpectedRoute expectedRoute(String key, TreeRow tree,
            Map<Integer, Integer> operationTypes, List<String> issues) {
        List<Integer> types = tree.services();
        List<Integer> ids = tree.ids();
        if (types.size() != ids.size()) {
            issues.add(issue(key, "ids", types.size(), ids.size()));
        }
        Integer dropOffId = optionalInt(tree.dropOffRateId());
        Integer rentId = optionalInt(tree.rentRateId());
        boolean single = types.equals(List.of(952)) || types.equals(List.of(519));
        boolean soc = types.equals(List.of(995, 214));
        Integer operationId;
        int operationType;
        if (single) {
            if (dropOffId != null) {
                issues.add(issue(key, "dropOffRateId", "null", dropOffId));
            }
            if (rentId != null) {
                issues.add(issue(key, "rentRateId", "null", rentId));
            }
            operationId = null;
            operationType = 0;
        } else if (soc) {
            if (dropOffId != null) {
                issues.add(issue(key, "dropOffRateId", "null", dropOffId));
            }
            operationId = rentId;
            operationType = requireOperation(key, rentId, 996, operationTypes, issues);
        } else {
            if (rentId != null) {
                issues.add(issue(key, "rentRateId", "null", rentId));
            }
            operationId = dropOffId;
            operationType = requireOperation(key, dropOffId, 259, operationTypes, issues);
        }
        Integer operationPlace = types.equals(List.of(215, 1222)) ? tree.placeFrom() : null;
        return new ExpectedRoute(key, ids, types, tree.basePlaceFrom(), tree.basePlaceTo(),
                operationId, operationType, operationPlace, tree.dateTo(), tree.treeId());
    }

    private static int requireOperation(String key, Integer operationId, int expectedType,
            Map<Integer, Integer> operationTypes, List<String> issues) {
        if (operationId == null) {
            issues.add(issue(key, "operationId", "present", "missing"));
            return expectedType;
        }
        Integer actual = operationTypes.get(operationId);
        if (actual == null) {
            issues.add(issue(key, "operationType",
                    "id=" + operationId + " type=" + expectedType, "missing"));
            return expectedType;
        }
        if (actual != expectedType) {
            issues.add(issue(key, "operationType", expectedType, actual));
        }
        return actual;
    }

    private static Map<Integer, Integer> operationTypeMap(Map<String, RateSet> sources,
            Set<Integer> ids) {
        Map<Integer, Integer> types = new HashMap<>();
        addOperationTypes(types, sources.get("dropoff"), ids);
        addOperationTypes(types, sources.get("rent"), ids);
        return types;
    }

    private static void addOperationTypes(Map<Integer, Integer> types, RateSet set,
            Set<Integer> ids) {
        if (set == null) {
            return;
        }
        for (Rate rate : set.rates()) {
            if (ids.contains(rate.id())) {
                types.put(rate.id(), rate.deliveryType());
            }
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

    private static List<String> compareStructure(Map<String, ExpectedRoute> expected,
            List<RuntimeRoute> actual) {
        List<String> issues = new ArrayList<>();
        Map<String, List<RuntimeRoute>> byKey = byKey(actual);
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
        return issues;
    }

    private static List<String> comparePresentation(Map<String, ExpectedRoute> expected,
            List<RuntimeRoute> actual) {
        List<String> issues = new ArrayList<>();
        Map<String, List<RuntimeRoute>> byKey = byKey(actual);
        for (ExpectedRoute route : expected.values()) {
            List<RuntimeRoute> matches = byKey.getOrDefault(route.key(), List.of());
            if (matches.isEmpty()) {
                issues.add(issue(route.key(), "key", "present", "missing"));
                continue;
            }
            RuntimeRoute runtime = matches.get(0);
            RouteCandidate candidate = runtime.candidate();
            check(issues, route.key(), "jsonBasePlaceFrom",
                    candidate.placeFrom(), runtime.jsonBasePlaceFrom());
            check(issues, route.key(), "jsonBasePlaceTo",
                    projectedPlace(candidate), runtime.jsonBasePlaceTo());
            check(issues, route.key(), "dateTo", route.dateTo(), runtime.jsonDateTo());
            List<Detail> expectedDetails = expectedDetails(route, candidate);
            if (!multiset(expectedDetails).equals(multiset(runtime.jsonDetails()))) {
                issues.add(issue(route.key(), "details", expectedDetails,
                        detailDifference(expectedDetails, runtime.jsonDetails())));
            }
        }
        return issues;
    }

    private static Integer projectedPlace(RouteCandidate candidate) {
        if (candidate.deliveryTypes().equals(List.of(215, 1222))) {
            return candidate.operationPlace();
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

    private static void checkOperationSourceTypes(RouteCandidate candidate,
            Map<Integer, Integer> operationTypes, List<String> issues) {
        List<Integer> types = candidate.deliveryTypes();
        if (types.equals(List.of(952)) || types.equals(List.of(519))) {
            if (!candidate.operationIds().isEmpty()) {
                issues.add(issue(candidate.key(), "operationIds",
                        "empty", candidate.operationIds()));
            }
            return;
        }
        boolean soc = types.equals(List.of(995, 214));
        int expectedType = soc ? 996 : 259;
        for (int operationId : candidate.operationIds()) {
            Integer actual = operationTypes.get(operationId);
            if (actual == null) {
                issues.add(issue(candidate.key(), "operationType",
                        expectedType, "missing for id=" + operationId));
            } else if (actual != expectedType) {
                issues.add(issue(candidate.key(), "operationType",
                        expectedType, actual));
            }
        }
    }

    private static Map<String, List<RuntimeRoute>> byKey(List<RuntimeRoute> actual) {
        Map<String, List<RuntimeRoute>> byKey = new LinkedHashMap<>();
        for (RuntimeRoute route : actual) {
            byKey.computeIfAbsent(route.candidate().key(), key -> new ArrayList<>()).add(route);
        }
        return byKey;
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

    private record Detail(String id, int typeId) {
        Detail {
            Objects.requireNonNull(id, "id");
        }
    }

    private record TreeRow(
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

    private record ExpectedRoute(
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

    private record RuntimeRoute(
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

    private record Reference(
            Map<String, JsonNode> publicJsonByKey,
            Map<String, ExpectedRoute> expectedRoutes,
            Map<Integer, Integer> operationTypes,
            List<String> baseIssues) {

        List<String> differences(List<RouteCandidate> jointCandidates) {
            List<String> issues = new ArrayList<>(baseIssues);
            Map<String, Long> candidateKeyCounts = jointCandidates.stream()
                    .collect(Collectors.groupingBy(RouteCandidate::key, LinkedHashMap::new,
                            Collectors.counting()));
            for (Map.Entry<String, Long> entry : candidateKeyCounts.entrySet()) {
                if (entry.getValue() != 1) {
                    issues.add(issue(entry.getKey(), "key", "exactly one candidate",
                            "repeated x" + entry.getValue()));
                }
            }

            List<RuntimeRoute> publicRuntime = new ArrayList<>();
            for (RouteCandidate candidate : jointCandidates) {
                JsonNode json = publicJsonByKey.get(candidate.key());
                if (json != null) {
                    publicRuntime.add(runtimeRoute(candidate, json));
                }
            }
            issues.addAll(compareStructure(expectedRoutes, publicRuntime));
            issues.addAll(comparePresentation(expectedRoutes, publicRuntime));
            for (RouteCandidate candidate : jointCandidates) {
                checkOperationSourceTypes(candidate, operationTypes, issues);
            }
            return List.copyOf(issues);
        }
    }
}
