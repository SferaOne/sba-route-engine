package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-008 arithmetic and matrix checks on known inputs.
 *
 * <p>The model is deliberately independent of the JVM run: percentiles, throughput, accounting and
 * aggregation are computed here from fixed values, so a benchmark report can be recomputed by hand.
 */
class Task008BenchmarkTest {

    @Test
    void percentileUsesTheNearestRankRule() {
        List<Long> values = new ArrayList<>();
        for (long i = 1; i <= 1000; i++) {
            values.add(i);
        }

        assertEquals(500, Task008BenchmarkModel.percentile(values, 50));
        assertEquals(950, Task008BenchmarkModel.percentile(values, 95));
        assertEquals(990, Task008BenchmarkModel.percentile(values, 99));
        assertEquals(1000, Task008BenchmarkModel.percentile(values, 100));
    }

    @Test
    void percentileRejectsAnEmptySample() {
        assertThrows(IllegalArgumentException.class,
                () -> Task008BenchmarkModel.percentile(List.of(), 99));
    }

    @Test
    void accountingSeparatesCompletedOverWindowAndErrors() {
        List<Task008BenchmarkModel.RequestSample> samples = List.of(
                sample(1, 10, 40, Task008BenchmarkModel.Status.COMPLETED),
                sample(2, 30, 70, Task008BenchmarkModel.Status.COMPLETED),
                sample(1, 900_000_000, 1_100_000_000, Task008BenchmarkModel.Status.OVER_WINDOW),
                sample(2, 50, 60, Task008BenchmarkModel.Status.ERROR));

        Task008BenchmarkModel.Accounting accounting =
                Task008BenchmarkModel.accounting(samples, 1_000_000_000);

        assertEquals(2, accounting.completed());
        assertEquals(1, accounting.overWindow());
        assertEquals(1, accounting.errors());
        assertEquals(2.0, accounting.throughputPerSecond());
        assertEquals(30, accounting.p50Nanos());
        assertEquals(40, accounting.p95Nanos());
        assertEquals(40, accounting.p99Nanos());
    }

    @Test
    void fullMatrixHasThreeRotatedIndependentRunsPerConfiguration() {
        Task008BenchmarkModel.Profile full = Task008BenchmarkModel.Profile.full();
        List<Task008BenchmarkModel.RunSpec> matrix = Task008BenchmarkModel.matrix(full);

        assertEquals(36, matrix.size(), "2 scenarios x 3 modes x 2 concurrency x 3 runs");
        assertEquals(36, matrix.stream().map(Task008BenchmarkModel.RunSpec::id).distinct().count(),
                "every run is a separate process id");
        assertEquals(Set.of(1, 2, 3), matrix.stream()
                        .map(Task008BenchmarkModel.RunSpec::repeat)
                        .collect(Collectors.toSet()),
                "three independent runs");
        assertEquals(Set.of(1, 4), matrix.stream()
                        .map(Task008BenchmarkModel.RunSpec::concurrency)
                        .collect(Collectors.toSet()),
                "one and four concurrent requests");

        for (Task008BenchmarkModel.Scenario scenario : Task008BenchmarkModel.Scenario.values()) {
            for (int concurrency : List.of(1, 4)) {
                List<Task008BenchmarkModel.Mode> firstRun = modes(matrix, scenario, concurrency,
                        1);
                List<Task008BenchmarkModel.Mode> secondRun = modes(matrix, scenario, concurrency,
                        2);
                List<Task008BenchmarkModel.Mode> thirdRun = modes(matrix, scenario, concurrency,
                        3);
                assertEquals(3, firstRun.size(), "three modes per run");
                assertEquals(Task008BenchmarkModel.Mode.ACTIVE, firstRun.get(0));
                assertEquals(Task008BenchmarkModel.Mode.ACTIVE_INLINE, secondRun.get(0));
                assertEquals(Task008BenchmarkModel.Mode.SEQUENTIAL, thirdRun.get(0));
                assertFalse(firstRun.equals(secondRun), "mode order rotates");
                assertFalse(secondRun.equals(thirdRun), "mode order rotates");
            }
        }
    }

    @Test
    void smokeProfileIsShortAndStillChecksEveryMode() {
        Task008BenchmarkModel.Profile smoke = Task008BenchmarkModel.Profile.smoke();
        List<Task008BenchmarkModel.RunSpec> matrix = Task008BenchmarkModel.matrix(smoke);

        assertEquals(6, matrix.size(), "2 scenarios x 3 modes x 1 run");
        assertTrue(smoke.warmupMillis() < 2_000);
        assertTrue(smoke.initialWindowMillis() < 5_000);
        assertTrue(smoke.minSamples() < 1_000, "the smoke profile is not a performance proof");
        assertEquals(Set.of(1), matrix.stream()
                .map(Task008BenchmarkModel.RunSpec::concurrency).collect(Collectors.toSet()));
    }

    @Test
    void summaryUsesMedianAndRangeOfIndependentRuns() {
        Task008BenchmarkModel.Stats stats =
                Task008BenchmarkModel.stats(List.of(3.0, 1.0, 2.0));

        assertEquals(2.0, stats.median());
        assertEquals(1.0, stats.min());
        assertEquals(3.0, stats.max());
        assertTrue(Task008BenchmarkModel.overlaps(stats,
                new Task008BenchmarkModel.Stats(2.5, 2.0, 4.0)), "2..3 overlaps 2.5..4");
        assertFalse(Task008BenchmarkModel.overlaps(stats,
                new Task008BenchmarkModel.Stats(5.0, 4.0, 6.0)), "2..3 does not overlap 4..6");
    }

    @Test
    void summaryMetricSeriesKeepFractionsAndReadNestedLoadDuration() {
        Map<String, Object> first = run(63.333333, 2_687_499_337L);
        Map<String, Object> second = run(66.666667, 2_725_239_529L);

        Map<String, List<Double>> metrics =
                Task008Benchmark.summaryMetrics(List.of(first, second));

        assertEquals(List.of(63.333333, 66.666667), metrics.get("throughputPerSecond"));
        assertEquals(List.of(2_687_499_337.0, 2_725_239_529.0),
                metrics.get("loadDurationNanos"));
        assertEquals(List.of(156_293_104.0, 156_324_248.0), metrics.get("heapDeltaBytes"));
    }

    private static Map<String, Object> run(double throughput, long loadNanos) {
        Map<String, Object> load = new LinkedHashMap<>();
        load.put("durationNanos", loadNanos);
        load.put("heapDeltaBytes", throughput > 65 ? 156_324_248L : 156_293_104L);
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("p50Nanos", 15_000_000L);
        run.put("p95Nanos", 16_000_000L);
        run.put("p99Nanos", 17_000_000L);
        run.put("completed", 1_900L);
        run.put("throughputPerSecond", throughput);
        run.put("load", load);
        return run;
    }

    private static Task008BenchmarkModel.RequestSample sample(int worker, long start, long end,
            Task008BenchmarkModel.Status status) {
        return new Task008BenchmarkModel.RequestSample(worker, worker, start, end, end - start,
                status, null);
    }

    private static List<Task008BenchmarkModel.Mode> modes(
            List<Task008BenchmarkModel.RunSpec> matrix,
            Task008BenchmarkModel.Scenario scenario, int concurrency, int repeat) {
        return matrix.stream()
                .filter(spec -> spec.scenario() == scenario
                        && spec.concurrency() == concurrency
                        && spec.repeat() == repeat)
                .sorted(java.util.Comparator.comparingInt(Task008BenchmarkModel.RunSpec::order))
                .map(Task008BenchmarkModel.RunSpec::mode)
                .toList();
    }
}
