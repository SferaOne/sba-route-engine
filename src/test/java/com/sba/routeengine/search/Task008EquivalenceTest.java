package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-008 detailed equivalence diagnostics.
 *
 * <p>The comparison mirrors the accepted TASK-007 full multiset check: it must name the topology,
 * key, field and multiplicity of a difference before a series is admitted.
 */
class Task008EquivalenceTest {

    @Test
    void acceptsTheSameMultisetInAnotherOrder() {
        RouteCandidate first = candidate("shared", 2, 72, Set.of(381));
        RouteCandidate second = candidate("shared", 2, 72, Set.of(382));

        assertTrue(Task008Equivalence.differences(
                List.of(first, second), List.of(second, first)).isEmpty());
    }

    @Test
    void reportsAMissingOrRepeatedKeyWithMultiplicity() {
        RouteCandidate first = candidate("shared", 2, 72, Set.of(381));
        RouteCandidate second = candidate("shared", 2, 72, Set.of(382));

        List<String> missing = Task008Equivalence.differences(
                List.of(first, second), List.of(first));
        assertTrue(missing.stream().anyMatch(issue -> issue.contains("topology=[215, 214]")
                        && issue.contains("key=shared")
                        && issue.contains("field=key expected=2 actual=1")),
                () -> "missing issue: " + missing);

        List<String> repeated = Task008Equivalence.differences(
                List.of(first), List.of(first, first));
        assertTrue(repeated.stream().anyMatch(issue -> issue.contains("key=shared")
                        && issue.contains("field=key expected=1 actual=2")),
                () -> "repeated issue: " + repeated);
    }

    @Test
    void reportsTheFieldAndValueOfAChangedCandidate() {
        RouteCandidate expected = candidate("shared", 2, 72, Set.of(381));
        RouteCandidate actual = candidate("shared", 204, 72, Set.of(383));

        List<String> issues = Task008Equivalence.differences(
                List.of(expected), List.of(actual));

        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=shared")
                        && issue.contains("field=placeFrom expected=2 actual=204")),
                () -> "placeFrom issue: " + issues);
        assertTrue(issues.stream().anyMatch(issue -> issue.contains("key=shared")
                        && issue.contains("field=operationIds expected=[381] actual=[383]")),
                () -> "operationIds issue: " + issues);
    }

    @Test
    void requireSameThrowsWithTheConcreteDifference() {
        RouteCandidate expected = candidate("shared", 2, 72, Set.of(381));
        RouteCandidate actual = candidate("shared", 2, 72, Set.of(382));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> Task008Equivalence.requireSame("ACTIVE vs SEQUENTIAL", List.of(expected),
                        List.of(actual)));
        assertTrue(failure.getMessage().contains("ACTIVE vs SEQUENTIAL"));
        assertTrue(failure.getMessage().contains("key=shared"));
        assertTrue(failure.getMessage().contains("field=operationIds"));
    }

    @Test
    void counterDifferencesNameTheTopologyAndField() {
        Map<List<Integer>, SearchCounters.Snapshot> expected = new LinkedHashMap<>();
        expected.put(List.of(215, 214), new SearchCounters.Snapshot(10, 4, 20, 5, 30, 6, 7, 1, 6));
        Map<List<Integer>, SearchCounters.Snapshot> actual = new LinkedHashMap<>();
        actual.put(List.of(215, 214), new SearchCounters.Snapshot(10, 4, 21, 5, 30, 6, 7, 1, 6));
        actual.put(List.of(995, 214), new SearchCounters.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0));

        List<String> issues = Task008Equivalence.counterDifferences(expected, actual);

        assertTrue(issues.stream().anyMatch(issue -> issue.contains("topology=[215, 214]")
                        && issue.contains("field=continuationsExamined expected=20 actual=21")),
                () -> "counter field issue: " + issues);
        assertTrue(issues.stream().anyMatch(issue -> issue.contains("topology=[995, 214]")
                        && issue.contains("field=topology expected=0 actual=1")),
                () -> "missing topology issue: " + issues);
    }

    private static RouteCandidate candidate(String key, int placeFrom, int placeTo,
            Set<Integer> operations) {
        return new RouteCandidate(List.of(215, 214), List.of(1, 2), key, placeFrom, placeTo,
                LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 20), operations, null);
    }
}
