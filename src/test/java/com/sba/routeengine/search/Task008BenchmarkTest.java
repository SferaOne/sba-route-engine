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

    @Test
    void completeSeriesProducesMetricsAndComparisons() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.full();
        Map<String, Object> summary = Task008Benchmark.summarize(profile,
                List.of(attempt(profile, "sea-rail-c1", 30_000, Set.of())), List.of());

        assertEquals(List.of(), summary.get("problems"));
        Map<String, Object> configuration = configuration(summary, "sea-rail-c1");
        assertEquals(true, configuration.get("included"));
        assertEquals(2, ((List<?>) configuration.get("comparisons")).size());
        Map<?, ?> active = (Map<?, ?>) ((Map<?, ?>) configuration.get("modes")).get("ACTIVE");
        assertTrue(((Map<?, ?>) active.get("metrics")).size() >= 5, "all metrics present");
    }

    @Test
    void missingJournalExcludesTheConfigurationAndSkipsComparisons() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.full();
        Map<String, Object> attempt = attempt(profile, "sea-rail-c1", 30_000, Set.of());
        removeRun(attempt, "sea-rail-ACTIVE-c1-r2");
        Map<String, Object> summary = Task008Benchmark.summarize(profile,
                List.of(attempt), List.of());

        Map<String, Object> configuration = configuration(summary, "sea-rail-c1");
        assertEquals(false, configuration.get("included"));
        assertEquals(List.of(), configuration.get("comparisons"));
        Map<?, ?> active = (Map<?, ?>) ((Map<?, ?>) configuration.get("modes")).get("ACTIVE");
        assertEquals(Map.of(), active.get("metrics"), "excluded runs never feed the metrics");
        assertFalse(((List<?>) summary.get("problems")).isEmpty());
        assertTrue(summary.get("problems").toString().contains("ACTIVE"));
    }

    @Test
    void excludedRunDoesNotContributeZeroPercentiles() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.full();
        Map<String, Object> attempt = attempt(profile, "sea-rail-c1", 30_000, Set.of());
        markExcluded(attempt, "sea-rail-ACTIVE-c1-r1");
        Map<String, Object> summary = Task008Benchmark.summarize(profile,
                List.of(attempt), List.of());

        Map<String, Object> configuration = configuration(summary, "sea-rail-c1");
        assertEquals(false, configuration.get("included"));
        assertEquals(List.of(), configuration.get("comparisons"));
        Map<?, ?> active = (Map<?, ?>) ((Map<?, ?>) configuration.get("modes")).get("ACTIVE");
        assertEquals(Map.of(), active.get("metrics"));
    }

    @Test
    void nonzeroChildExitCodeExcludesAnOtherwiseIncludedJournal() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.smoke();
        Map<String, Object> attempt = attempt(profile, "joint-c1", 2_000, Set.of());
        setExitCode(attempt, "joint-ACTIVE_INLINE-c1-r1", 1);
        Map<String, Object> summary = Task008Benchmark.summarize(profile,
                List.of(attempt), List.of());

        Map<String, Object> configuration = configuration(summary, "joint-c1");
        assertEquals(false, configuration.get("included"));
        assertEquals(List.of(), configuration.get("comparisons"));
        assertTrue(summary.get("problems").toString().contains("exitCode=1"));
    }

    @Test
    void shortSampleExcludesTheConfiguration() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.smoke();
        Map<String, Object> attempt = attempt(profile, "joint-c1", 2_000, Set.of());
        setCompleted(attempt, "joint-SEQUENTIAL-c1-r1", profile.minSamples() - 1);
        Map<String, Object> summary = Task008Benchmark.summarize(profile,
                List.of(attempt), List.of());

        Map<String, Object> configuration = configuration(summary, "joint-c1");
        assertEquals(false, configuration.get("included"));
        assertTrue(summary.get("problems").toString().contains("completed"));
    }

    @Test
    void pureSampleShortfallIsTheOnlyRetryableCondition() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.full();
        List<String> hardProblems = new ArrayList<>();

        boolean retry = Task008Benchmark.sampleShortfall(profile, List.of(result("run-1", 0,
                run(false, 17, List.of("sample below " + profile.minSamples())))), hardProblems);

        assertTrue(retry, "a low sample count alone is retried with a longer window");
        assertTrue(hardProblems.isEmpty(), () -> "unexpected hard problems: " + hardProblems);
    }

    @Test
    void requestErrorsExitCodesAndMissingJournalsBlockRetry() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.full();

        List<String> requestErrors = new ArrayList<>();
        assertFalse(Task008Benchmark.sampleShortfall(profile, List.of(result("run-1", 0,
                run(false, 0, List.of("request errors")))), requestErrors));
        assertTrue(requestErrors.toString().contains("request errors"),
                () -> "request error was not reported: " + requestErrors);

        List<String> exitCode = new ArrayList<>();
        assertFalse(Task008Benchmark.sampleShortfall(profile,
                List.of(result("run-2", 7, Map.of())), exitCode));
        assertTrue(exitCode.toString().contains("exitCode=7"),
                () -> "exit code was not reported: " + exitCode);

        List<String> missing = new ArrayList<>();
        Map<String, Object> missingJournal = new LinkedHashMap<>();
        missingJournal.put("id", "run-3");
        missingJournal.put("exitCode", 0);
        missingJournal.put("run", Map.of());
        missingJournal.put("error", "missing run.json");
        assertFalse(Task008Benchmark.sampleShortfall(profile, List.of(missingJournal), missing));
        assertTrue(missing.toString().contains("missing run.json"),
                () -> "missing journal was not reported: " + missing);

        List<String> mixed = new ArrayList<>();
        assertFalse(Task008Benchmark.sampleShortfall(profile, List.of(
                result("run-4", 0, run(false, 17,
                        List.of("sample below " + profile.minSamples()))),
                result("run-5", 0, run(false, 0, List.of("request errors")))), mixed),
                "a shortfall must not hide another failure");
        assertFalse(mixed.isEmpty());
    }

    @Test
    void completeRunNeedsNoExtension() {
        Task008BenchmarkModel.Profile profile = Task008BenchmarkModel.Profile.full();
        List<String> hardProblems = new ArrayList<>();

        assertFalse(Task008Benchmark.sampleShortfall(profile,
                List.of(result("run-1", 0, run(true, 1_500, List.of()))), hardProblems));
        assertTrue(hardProblems.isEmpty());
    }

    private static Map<String, Object> result(String id, int exitCode,
            Map<String, Object> run) {
        Map<String, Object> wrapper = new LinkedHashMap<>();
        wrapper.put("id", id);
        wrapper.put("exitCode", exitCode);
        wrapper.put("run", run);
        wrapper.put("included", run.getOrDefault("included", false));
        wrapper.put("completed", run.getOrDefault("completed", 0L));
        return wrapper;
    }

    private static Map<String, Object> run(boolean included, long completed,
            List<String> exclusionReasons) {
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("included", included);
        run.put("completed", completed);
        run.put("exclusionReasons", exclusionReasons);
        return run;
    }

    private static Map<String, Object> attempt(Task008BenchmarkModel.Profile profile, String group,
            int windowMillis, Set<String> excludedIds) {
        String scenario = group.substring(0, group.lastIndexOf("-c"));
        int concurrency = Integer.parseInt(group.substring(group.lastIndexOf("-c") + 2));
        List<Map<String, Object>> wrappers = new ArrayList<>();
        for (Task008BenchmarkModel.RunSpec spec : Task008BenchmarkModel.matrix(profile)) {
            if (!spec.scenario().key().equals(scenario) || spec.concurrency() != concurrency) {
                continue;
            }
            long completed = excludedIds.contains(spec.id()) ? 0 : 1_500;
            boolean included = !excludedIds.contains(spec.id());
            Map<String, Object> run = new LinkedHashMap<>();
            run.put("id", spec.id());
            run.put("profile", profile.name());
            run.put("scenario", spec.scenario().key());
            run.put("mode", spec.mode().name());
            run.put("concurrency", spec.concurrency());
            run.put("repeat", spec.repeat());
            run.put("order", spec.order());
            run.put("windowMillis", windowMillis);
            run.put("included", included);
            run.put("completed", completed);
            run.put("p50Nanos", included ? 16_000_000L : 0L);
            run.put("p95Nanos", included ? 17_000_000L : 0L);
            run.put("p99Nanos", included ? 18_000_000L : 0L);
            run.put("throughputPerSecond", included ? 50.0 : 0.0);
            run.put("errors", 0);
            run.put("counterMismatches", 0);
            run.put("resultMismatches", 0);
            run.put("equivalence", Map.of("passed", true, "violations", List.of()));
            run.put("load", Map.of("durationNanos", 2_700_000_000L,
                    "heapDeltaBytes", 160_000_000L));
            run.put("samples", List.of(Map.of("status", "COMPLETED")));
            Map<String, Object> wrapper = new LinkedHashMap<>();
            wrapper.put("id", spec.id());
            wrapper.put("exitCode", 0);
            wrapper.put("processLog", "process.log");
            wrapper.put("run", run);
            wrapper.put("included", included);
            wrapper.put("completed", completed);
            wrappers.add(wrapper);
        }
        Map<String, Object> attempt = new LinkedHashMap<>();
        attempt.put("group", group);
        attempt.put("windowMillis", windowMillis);
        attempt.put("runs", wrappers);
        return attempt;
    }

    private static void removeRun(Map<String, Object> attempt, String id) {
        List<?> runs = (List<?>) attempt.get("runs");
        runs.removeIf(value -> id.equals(((Map<?, ?>) value).get("id")));
    }

    private static void markExcluded(Map<String, Object> attempt, String id) {
        Map<String, Object> wrapper = wrapper(attempt, id);
        wrapper.put("included", false);
        wrapper.put("completed", 0L);
        Map<String, Object> run = run(wrapper);
        run.put("included", false);
        run.put("completed", 0L);
        run.put("p50Nanos", 0L);
        run.put("p95Nanos", 0L);
        run.put("p99Nanos", 0L);
        run.put("throughputPerSecond", 0.0);
    }

    private static void setExitCode(Map<String, Object> attempt, String id, int exitCode) {
        wrapper(attempt, id).put("exitCode", exitCode);
    }

    private static void setCompleted(Map<String, Object> attempt, String id, long completed) {
        Map<String, Object> wrapper = wrapper(attempt, id);
        wrapper.put("completed", completed);
        run(wrapper).put("completed", completed);
    }

    private static Map<String, Object> wrapper(Map<String, Object> attempt, String id) {
        for (Object value : (List<?>) attempt.get("runs")) {
            Map<String, Object> wrapper = (Map<String, Object>) value;
            if (id.equals(wrapper.get("id"))) {
                return wrapper;
            }
        }
        throw new IllegalArgumentException("No wrapper " + id);
    }

    private static Map<String, Object> run(Map<String, Object> wrapper) {
        return (Map<String, Object>) wrapper.get("run");
    }

    private static Map<String, Object> configuration(Map<String, Object> summary, String group) {
        for (Object value : (List<?>) summary.get("configurations")) {
            Map<String, Object> configuration = (Map<String, Object>) value;
            if (group.equals(configuration.get("group"))) {
                return configuration;
            }
        }
        throw new IllegalArgumentException("No configuration " + group);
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
