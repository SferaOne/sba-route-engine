package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * TASK-008 detailed comparison of full candidate multisets and accepted counters.
 *
 * <p>This mirrors the accepted TASK-007 comparison: candidates are grouped by tree key, an exact
 * instance match is removed first, and every remaining difference names the topology, key, field,
 * expected and actual value. A series is only admitted when the difference list is empty.
 */
final class Task008Equivalence {

    private Task008Equivalence() {
    }

    static List<String> differences(List<RouteCandidate> expected, List<RouteCandidate> actual) {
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
                        ? expectedList.get(0).deliveryTypes() : actualList.get(0).deliveryTypes();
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

    static List<String> counterDifferences(
            Map<List<Integer>, SearchCounters.Snapshot> expected,
            Map<List<Integer>, SearchCounters.Snapshot> actual) {
        Map<String, Map.Entry<List<Integer>, SearchCounters.Snapshot>> left = byTopology(expected);
        Map<String, Map.Entry<List<Integer>, SearchCounters.Snapshot>> right = byTopology(actual);
        Set<String> topologies = new TreeSet<>(left.keySet());
        topologies.addAll(right.keySet());
        List<String> issues = new ArrayList<>();
        for (String topology : topologies) {
            Map.Entry<List<Integer>, SearchCounters.Snapshot> expectedEntry = left.get(topology);
            Map.Entry<List<Integer>, SearchCounters.Snapshot> actualEntry = right.get(topology);
            if (expectedEntry == null || actualEntry == null) {
                issues.add("topology=" + topology + " field=topology expected="
                        + (expectedEntry == null ? 0 : 1)
                        + " actual=" + (actualEntry == null ? 0 : 1));
                continue;
            }
            SearchCounters.Snapshot leftValue = expectedEntry.getValue();
            SearchCounters.Snapshot rightValue = actualEntry.getValue();
            addCounterDifference(topology, "rootsExamined", leftValue.rootsExamined(),
                    rightValue.rootsExamined(), issues);
            addCounterDifference(topology, "rootsPassed", leftValue.rootsPassed(),
                    rightValue.rootsPassed(), issues);
            addCounterDifference(topology, "continuationsExamined",
                    leftValue.continuationsExamined(), rightValue.continuationsExamined(), issues);
            addCounterDifference(topology, "continuationsPassed",
                    leftValue.continuationsPassed(), rightValue.continuationsPassed(), issues);
            addCounterDifference(topology, "operationsExamined",
                    leftValue.operationsExamined(), rightValue.operationsExamined(), issues);
            addCounterDifference(topology, "operationsPassed",
                    leftValue.operationsPassed(), rightValue.operationsPassed(), issues);
            addCounterDifference(topology, "mergeAttempts", leftValue.mergeAttempts(),
                    rightValue.mergeAttempts(), issues);
            addCounterDifference(topology, "mergeRejections", leftValue.mergeRejections(),
                    rightValue.mergeRejections(), issues);
            addCounterDifference(topology, "candidates", leftValue.candidates(),
                    rightValue.candidates(), issues);
        }
        return List.copyOf(issues);
    }

    static void requireSame(String label, List<RouteCandidate> expected,
            List<RouteCandidate> actual) {
        List<String> issues = differences(expected, actual);
        if (!issues.isEmpty()) {
            throw new IllegalStateException(label + ": " + summarize(issues));
        }
    }

    static void requireSameCounters(String label,
            Map<List<Integer>, SearchCounters.Snapshot> expected,
            Map<List<Integer>, SearchCounters.Snapshot> actual) {
        List<String> issues = counterDifferences(expected, actual);
        if (!issues.isEmpty()) {
            throw new IllegalStateException(label + ": " + summarize(issues));
        }
    }

    private static String summarize(List<String> issues) {
        int shown = Math.min(issues.size(), 20);
        String message = String.join("; ", issues.subList(0, shown));
        return issues.size() > shown ? message + "; ... " + (issues.size() - shown) + " more"
                : message;
    }

    private static Map<String, List<RouteCandidate>> byKey(List<RouteCandidate> candidates) {
        Map<String, List<RouteCandidate>> byKey = new LinkedHashMap<>();
        for (RouteCandidate candidate : candidates) {
            byKey.computeIfAbsent(candidate.key(), key -> new ArrayList<>()).add(candidate);
        }
        return byKey;
    }

    private static Map<String, Map.Entry<List<Integer>, SearchCounters.Snapshot>> byTopology(
            Map<List<Integer>, SearchCounters.Snapshot> counters) {
        Map<String, Map.Entry<List<Integer>, SearchCounters.Snapshot>> result =
                new LinkedHashMap<>();
        counters.forEach((topology, snapshot) -> result.put(topology.toString(),
                Map.entry(topology, snapshot)));
        return result;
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

    private static void addCounterDifference(String topology, String field, long expected,
            long actual, List<String> issues) {
        if (expected != actual) {
            issues.add("topology=" + topology + " field=" + field
                    + " expected=" + expected + " actual=" + actual);
        }
    }
}
