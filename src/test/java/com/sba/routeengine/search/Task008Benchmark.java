package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sba.routeengine.search.Task008BenchmarkModel.Accounting;
import com.sba.routeengine.search.Task008BenchmarkModel.Mode;
import com.sba.routeengine.search.Task008BenchmarkModel.Profile;
import com.sba.routeengine.search.Task008BenchmarkModel.RequestSample;
import com.sba.routeengine.search.Task008BenchmarkModel.RunSpec;
import com.sba.routeengine.search.Task008BenchmarkModel.Scenario;
import com.sba.routeengine.search.Task008BenchmarkModel.Stats;
import com.sba.routeengine.search.Task008BenchmarkModel.Status;

import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * TASK-008 offline benchmark: one JVM per measured repeat, a separate diagnostic run, and an
 * aggregator over the raw per-request records.
 *
 * <p>The coordinator starts every child with {@code -XX:+UseG1GC -Xms1g -Xmx1g}. Every child loads
 * the approved eight-CSV snapshot, verifies all eleven SHA-256 values, checks equivalence of the
 * three modes and concurrent requests, warms up, and measures a common wall-clock window. The
 * diagnostic process enables {@link SearchDiagnostics}; latency and throughput processes keep the
 * timers off.
 */
public final class Task008Benchmark {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Path MANIFEST = Path.of("src/test/resources/task-004/sources.json");
    private static final List<String> JVM_ARGS =
            List.of("-XX:+UseG1GC", "-Xms1g", "-Xmx1g");
    private static final long MAX_CHILD_MILLIS = TimeUnit.MINUTES.toMillis(30);

    private Task008Benchmark() {
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> options = parse(args);
        if (options.containsKey("single")) {
            single(options);
        } else {
            coordinator(options);
        }
    }

    private static void coordinator(Map<String, String> options) throws Exception {
        Profile profile = profile(options);
        Path output = Path.of(required(options, "output"));
        Files.createDirectories(output);
        writeEnvironment(output, profile);
        System.out.println("TASK-008 benchmark " + profile.name() + " -> " + output);

        Map<String, List<RunSpec>> groups = Task008BenchmarkModel.matrix(profile).stream()
                .collect(Collectors.groupingBy(spec -> spec.scenario().key()
                                + "-c" + spec.concurrency(),
                        LinkedHashMap::new, Collectors.toList()));
        List<Map<String, Object>> attempts = new ArrayList<>();
        for (Map.Entry<String, List<RunSpec>> group : groups.entrySet()) {
            int windowMillis = profile.initialWindowMillis();
            while (true) {
                Path attemptDirectory = output.resolve("attempts")
                        .resolve("w" + windowMillis);
                List<Map<String, Object>> results = new ArrayList<>();
                for (RunSpec spec : group.getValue()) {
                    RunSpec sized = withWindow(spec, windowMillis);
                    results.add(executeChild(sized, profile, attemptDirectory));
                }
                Map<String, Object> attempt = new LinkedHashMap<>();
                attempt.put("group", group.getKey());
                attempt.put("windowMillis", windowMillis);
                attempt.put("runs", results);
                attempts.add(attempt);

                boolean allIncluded = results.stream().allMatch(result ->
                        Boolean.TRUE.equals(result.get("included")));
                List<String> hardProblems = new ArrayList<>();
                boolean sampleShortfall = sampleShortfall(profile, results, hardProblems);
                if (!"full".equals(profile.name()) || allIncluded || !sampleShortfall
                        || !hardProblems.isEmpty() || windowMillis >= 240_000) {
                    if (!hardProblems.isEmpty()) {
                        System.out.println("TASK-008 " + group.getKey()
                                + " is not retryable: " + hardProblems);
                    }
                    break;
                }
                windowMillis = profile.nextWindowMillis(windowMillis);
                System.out.println("TASK-008 " + group.getKey()
                        + " below " + profile.minSamples()
                        + " samples; extending to " + windowMillis + " ms");
            }
        }

        List<Map<String, Object>> diagnostics = new ArrayList<>();
        if (profile.diagnostics()) {
            for (Scenario scenario : Scenario.values()) {
                for (Mode mode : Mode.values()) {
                    diagnostics.add(executeDiagnostic(scenario, mode, profile, output));
                }
            }
        }
        List<String> problems = writeSummary(output, profile, attempts, diagnostics);
        writeHashes(output);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("TASK-008 incomplete series: " + problems);
        }
        System.out.println("TASK-008 benchmark finished: " + output.resolve("summary.json"));
    }

    private static RunSpec withWindow(RunSpec spec, int windowMillis) {
        return new RunSpec(spec.id(), spec.scenario(), spec.mode(), spec.concurrency(),
                spec.repeat(), spec.order(), spec.warmupMillis(), windowMillis);
    }

    /**
     * False and non-empty when a series cannot be admitted even after a longer window; true only
     * for a pure sample-volume shortfall, which is the single retryable condition.
     */
    static boolean sampleShortfall(Profile profile, List<Map<String, Object>> results,
            List<String> hardProblems) {
        boolean shortfall = false;
        for (Map<String, Object> result : results) {
            String id = String.valueOf(result.get("id"));
            if (number(result, "exitCode") != 0) {
                hardProblems.add(id + " exitCode=" + number(result, "exitCode"));
                continue;
            }
            Map<String, Object> run = runMap(result);
            if (run.isEmpty()) {
                hardProblems.add(id + " missing run.json: " + result.get("error"));
                continue;
            }
            boolean sampleOnly = false;
            if (run.get("exclusionReasons") instanceof List<?> reasons) {
                for (Object reason : reasons) {
                    if (String.valueOf(reason).startsWith("sample below ")) {
                        sampleOnly = true;
                    } else {
                        hardProblems.add(id + " " + reason);
                    }
                }
            }
            if (!Boolean.TRUE.equals(run.get("included")) && !sampleOnly) {
                hardProblems.add(id + " is excluded without a sample-volume reason");
            }
            if (sampleOnly || number(run, "completed") < profile.minSamples()) {
                shortfall = true;
            }
        }
        return shortfall && hardProblems.isEmpty();
    }

    private static Map<String, Object> executeChild(RunSpec spec, Profile profile,
            Path attemptDirectory) throws Exception {
        Path runDirectory = attemptDirectory.resolve(spec.id());
        Files.createDirectories(runDirectory);
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(JVM_ARGS);
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Task008Benchmark.class.getName());
        command.add("--single");
        command.add("--profile=" + profile.name());
        command.add("--scenario=" + spec.scenario().key());
        command.add("--mode=" + spec.mode());
        command.add("--concurrency=" + spec.concurrency());
        command.add("--repeat=" + spec.repeat());
        command.add("--order=" + spec.order());
        command.add("--window=" + spec.windowMillis());
        command.add("--warmup=" + spec.warmupMillis());
        command.add("--output=" + runDirectory.toAbsolutePath());
        return execute(command, runDirectory, spec.id());
    }

    private static Map<String, Object> executeDiagnostic(Scenario scenario, Mode mode,
            Profile profile, Path output) throws Exception {
        Path directory = output.resolve("diagnostics")
                .resolve(scenario.key() + "-" + mode);
        Files.createDirectories(directory);
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.addAll(JVM_ARGS);
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Task008Benchmark.class.getName());
        command.add("--single");
        command.add("--diagnostic");
        command.add("--profile=" + profile.name());
        command.add("--scenario=" + scenario.key());
        command.add("--mode=" + mode);
        command.add("--concurrency=1");
        command.add("--repeat=1");
        command.add("--order=0");
        command.add("--window=0");
        command.add("--warmup=0");
        command.add("--output=" + directory.toAbsolutePath());
        return execute(command, directory, "diagnostic-" + scenario.key() + "-" + mode);
    }

    private static Map<String, Object> execute(List<String> command, Path directory,
            String id) throws Exception {
        Path log = directory.resolve("process.log");
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        boolean finished = process.waitFor(MAX_CHILD_MILLIS, TimeUnit.MILLISECONDS);
        if (!finished) {
            process.destroyForcibly();
            process.waitFor();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("exitCode", finished ? process.exitValue() : -1);
        result.put("processLog", log.toString());
        Path runFile = directory.resolve("run.json");
        if (Files.isRegularFile(runFile)) {
            @SuppressWarnings("unchecked")
            Map<String, Object> run = JSON.readValue(runFile.toFile(), Map.class);
            result.put("run", run);
            result.put("included", run.getOrDefault("included", false));
            result.put("completed", number(run, "completed"));
        } else {
            result.put("run", Map.of());
            result.put("included", false);
            result.put("completed", 0);
            result.put("error", "missing run.json; child log: " + tail(log));
        }
        if (!finished) {
            result.put("included", false);
            result.put("timeout", true);
            result.put("error", "child timed out after " + MAX_CHILD_MILLIS + " ms");
        } else if (process.exitValue() != 0) {
            result.put("included", false);
            if (!result.containsKey("error")) {
                Map<?, ?> run = (Map<?, ?>) result.get("run");
                Object error = run.get("error");
                result.put("error", error != null ? error : "exitCode=" + process.exitValue());
            }
        }
        return result;
    }

    private static String tail(Path log) {
        try {
            List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            int from = Math.max(0, lines.size() - 20);
            return String.join(" | ", lines.subList(from, lines.size()));
        } catch (IOException e) {
            return e.toString();
        }
    }

    private static void single(Map<String, String> options) throws Exception {
        Profile profile = profile(options);
        Scenario scenario = scenario(required(options, "scenario"));
        Mode mode = Mode.valueOf(required(options, "mode"));
        int concurrency = Integer.parseInt(required(options, "concurrency"));
        int repeat = Integer.parseInt(required(options, "repeat"));
        int order = Integer.parseInt(required(options, "order"));
        int warmupMillis = Integer.parseInt(required(options, "warmup"));
        int windowMillis = Integer.parseInt(required(options, "window"));
        Path output = Path.of(required(options, "output"));
        Files.createDirectories(output);

        Instant startedAt = Instant.now();
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("task", "TASK-008");
        run.put("id", scenario.key() + "-" + mode + "-c" + concurrency + "-r" + repeat);
        run.put("profile", profile.name());
        run.put("scenario", scenario.key());
        run.put("mode", mode.name());
        run.put("concurrency", concurrency);
        run.put("repeat", repeat);
        run.put("order", order);
        run.put("startedAt", startedAt.toString());
        run.put("pid", ProcessHandle.current().pid());
        run.put("jvmArgs", ManagementFactory.getRuntimeMXBean().getInputArguments());
        run.put("javaVersion", System.getProperty("java.version"));
        run.put("javaVendor", System.getProperty("java.vendor"));
        run.put("revision", Task008Environment.revisionSummary());
        run.put("limits", Task008Environment.limits());
        run.put("warmupMillis", warmupMillis);
        run.put("windowMillis", windowMillis);

        try {
            if (options.containsKey("diagnostic")) {
                run.putAll(diagnosticRun(scenario, mode));
                run.put("finishedAt", Instant.now().toString());
                writeJson(output.resolve("run.json"), run);
                return;
            }
            run.putAll(measuredRun(scenario, mode, concurrency, warmupMillis, windowMillis,
                    profile));
            run.put("finishedAt", Instant.now().toString());
            writeJson(output.resolve("run.json"), run);
        } catch (Throwable failure) {
            run.put("included", false);
            run.put("error", failure.toString());
            run.put("finishedAt", Instant.now().toString());
            writeJson(output.resolve("run.json"), run);
            throw failure;
        }
    }

    private static Map<String, Object> measuredRun(Scenario scenario, Mode mode,
            int concurrency, int warmupMillis, int windowMillis, Profile profile)
            throws Exception {
        Map<String, Object> output = new LinkedHashMap<>();
        Prepared prepared = prepare();
        output.put("load", prepared.loadReport());

        Guard guard = verifyEquivalence(prepared.snapshot(), prepared.orchestrators());
        output.put("equivalence", guard.report());
        output.put("counterMismatches", guard.counterViolations());
        output.put("resultMismatches", guard.resultViolations());
        if (!guard.passed()) {
            throw new IllegalStateException("Equivalence guard failed: " + guard.violations());
        }

        Orchestrators orchestrators = prepared.orchestrators();
        MeasuredRunner runner = measuredRunner(orchestrators, scenario, mode);

        GcSnapshot warmupGcBefore = gc();
        long warmupStart = System.nanoTime();
        long warmupCompleted = warmup(runner, concurrency, warmupMillis);
        long warmupNanos = System.nanoTime() - warmupStart;
        GcSnapshot warmupGcAfter = gc();

        Measurement measurement = measure(runner, concurrency, windowMillis);

        output.put("warmup", Map.of(
                "completed", warmupCompleted,
                "durationNanos", warmupNanos,
                "gcCount", warmupGcAfter.count() - warmupGcBefore.count(),
                "gcTimeMillis", warmupGcAfter.timeMillis() - warmupGcBefore.timeMillis()));
        output.put("windowNanos", measurement.windowNanos());
        output.put("window", windowReport(measurement));
        output.put("completed", measurement.accounting().completed());
        output.put("overWindow", measurement.accounting().overWindow());
        output.put("errors", measurement.accounting().errors());
        output.put("throughputPerSecond", measurement.accounting().throughputPerSecond());
        output.put("p50Nanos", measurement.accounting().p50Nanos());
        output.put("p95Nanos", measurement.accounting().p95Nanos());
        output.put("p99Nanos", measurement.accounting().p99Nanos());
        output.put("latencyUnit", "nanoseconds");
        output.put("measurementGc", gcReport(measurement.gcBefore(), measurement.gcAfter(),
                measurement.gcBeforeOffsetNanos(), measurement.gcAfterOffsetNanos()));
        output.put("measurementGcCount",
                measurement.gcAfter().count() - measurement.gcBefore().count());
        output.put("measurementGcTimeMillis",
                measurement.gcAfter().timeMillis() - measurement.gcBefore().timeMillis());
        output.put("counters", guard.counters(scenario, mode));
        output.put("samples", measurement.samples().stream()
                .map(Task008Benchmark::sampleMap).toList());

        List<String> reasons = new ArrayList<>();
        if (measurement.accounting().errors() > 0) {
            reasons.add("request errors");
        }
        if (guard.counterViolations() > 0) {
            reasons.add("counter mismatch");
        }
        if (guard.resultViolations() > 0) {
            reasons.add("result mismatch");
        }
        if (measurement.accounting().completed() < profile.minSamples()) {
            reasons.add("sample below " + profile.minSamples());
        }
        output.put("included", reasons.isEmpty());
        output.put("exclusionReasons", reasons);
        return output;
    }

    private static Map<String, Object> diagnosticRun(Scenario scenario, Mode mode)
            throws Exception {
        Map<String, Object> output = new LinkedHashMap<>();
        Prepared prepared = prepare();
        output.put("load", prepared.loadReport());

        Guard guard = verifyEquivalence(prepared.snapshot(), prepared.orchestrators());
        output.put("equivalence", guard.report());
        output.put("counterMismatches", guard.counterViolations());
        output.put("resultMismatches", guard.resultViolations());
        if (!guard.passed()) {
            throw new IllegalStateException("Equivalence guard failed: " + guard.violations());
        }

        Runner runner = runner(prepared.orchestrators(), scenario, mode);
        runner.run();
        List<Map<String, Object>> iterations = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            SearchDiagnostics.Collector collector = new SearchDiagnostics.Collector();
            long start = System.nanoTime();
            RunOutcome outcome;
            try (SearchDiagnostics.Scope ignored = SearchDiagnostics.use(collector)) {
                outcome = runner.run();
            }
            long elapsed = System.nanoTime() - start;
            Map<String, Object> iteration = new LinkedHashMap<>();
            iteration.put("elapsedNanos", elapsed);
            iteration.put("candidateCount", outcome.candidates().size());
            iteration.put("counters", counterReport(outcome.counters()));
            iteration.put("stages", stages(collector.snapshot()));
            iterations.add(iteration);
        }
        output.put("diagnosticIterations", iterations);
        output.put("diagnosticUnits", "nanoseconds");
        output.put("included", true);
        output.put("exclusionReasons", List.of());
        return output;
    }

    private static Map<String, Object> windowReport(Measurement measurement) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("windowNanos", measurement.windowNanos());
        report.put("firstRequestOffsetNanos", measurement.firstRequestOffsetNanos());
        report.put("firstRequestOffsetsNanos", measurement.firstRequestOffsets());
        report.put("startSpreadNanos", measurement.startSpreadNanos());
        report.put("gcBeforeOffsetNanos", measurement.gcBeforeOffsetNanos());
        report.put("gcAfterOffsetNanos", measurement.gcAfterOffsetNanos());
        return report;
    }

    private static Map<String, Object> gcReport(GcSnapshot before, GcSnapshot after,
            long beforeOffsetNanos, long afterOffsetNanos) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("count", after.count() - before.count());
        report.put("timeMillis", after.timeMillis() - before.timeMillis());
        report.put("beforeCount", before.count());
        report.put("beforeTimeMillis", before.timeMillis());
        report.put("afterCount", after.count());
        report.put("afterTimeMillis", after.timeMillis());
        report.put("beforeOffsetNanos", beforeOffsetNanos);
        report.put("afterOffsetNanos", afterOffsetNanos);
        return report;
    }

    private static Map<String, Object> stages(
            Map<String, SearchDiagnostics.StageTiming> snapshot) {
        Map<String, Object> result = new LinkedHashMap<>();
        snapshot.forEach((stage, timing) -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("count", timing.count());
            value.put("totalNanos", timing.totalNanos());
            result.put(stage, value);
        });
        return result;
    }

    private static long warmup(MeasuredRunner runner, int concurrency, int warmupMillis)
            throws Exception {
        if (warmupMillis <= 0) {
            return 0;
        }
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(warmupMillis);
        List<Thread> threads = new ArrayList<>();
        AtomicLong completed = new AtomicLong();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        for (int i = 0; i < concurrency; i++) {
            int worker = i;
            Thread thread = Thread.ofPlatform().name("task008-warmup-" + worker).start(() -> {
                try {
                    while (System.nanoTime() < deadline) {
                        runner.run();
                        completed.incrementAndGet();
                    }
                } catch (Throwable error) {
                    failure.compareAndSet(null, error);
                }
            });
            threads.add(thread);
        }
        for (Thread thread : threads) {
            thread.join();
        }
        if (failure.get() != null) {
            throw new IllegalStateException("Warmup failed", failure.get());
        }
        return completed.get();
    }

    private static Measurement measure(MeasuredRunner runner, int concurrency, int windowMillis)
            throws Exception {
        long windowNanos = TimeUnit.MILLISECONDS.toNanos(windowMillis);
        CountDownLatch ready = new CountDownLatch(concurrency);
        CountDownLatch start = new CountDownLatch(1);
        AtomicLong windowStart = new AtomicLong();
        List<RequestSample> samples = java.util.Collections.synchronizedList(new ArrayList<>());
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < concurrency; i++) {
            int worker = i;
            Thread thread = Thread.ofPlatform().name("task008-measure-" + worker).start(() -> {
                ready.countDown();
                try {
                    start.await();
                    long window = windowStart.get();
                    while (true) {
                        long requestStart = System.nanoTime();
                        long startOffset = requestStart - window;
                        if (startOffset >= windowNanos) {
                            break;
                        }
                        String error = null;
                        try {
                            runner.run();
                        } catch (Throwable requestFailure) {
                            error = requestFailure.toString();
                        }
                        long requestEnd = System.nanoTime();
                        Status status;
                        if (error != null) {
                            status = Status.ERROR;
                        } else if (requestEnd - window > windowNanos) {
                            status = Status.OVER_WINDOW;
                        } else {
                            status = Status.COMPLETED;
                        }
                        samples.add(new RequestSample(worker,
                                Thread.currentThread().threadId(),
                                startOffset,
                                requestEnd - window,
                                requestEnd - requestStart, status, error));
                    }
                } catch (Throwable threadFailure) {
                    failure.compareAndSet(null, threadFailure);
                }
            });
            threads.add(thread);
        }
        ready.await();
        GcSnapshot gcBefore = gc();
        long gcBeforeNanos = System.nanoTime();
        long startNanos = System.nanoTime();
        windowStart.set(startNanos);
        start.countDown();
        parkUntil(startNanos + windowNanos);
        long gcAfterNanos = System.nanoTime();
        GcSnapshot gcAfter = gc();
        for (Thread thread : threads) {
            thread.join();
        }
        if (failure.get() != null) {
            throw new IllegalStateException("Measurement failed", failure.get());
        }
        List<RequestSample> ordered = new ArrayList<>(samples);
        ordered.sort(Comparator.comparingLong(RequestSample::startOffsetNanos));
        Accounting accounting = Task008BenchmarkModel.accounting(ordered, windowNanos);
        Map<Integer, Long> firstRequestOffsets = new LinkedHashMap<>();
        for (RequestSample sample : ordered) {
            firstRequestOffsets.putIfAbsent(sample.worker(), sample.startOffsetNanos());
        }
        long first = firstRequestOffsets.values().stream().mapToLong(Long::longValue).min()
                .orElse(-1);
        long last = firstRequestOffsets.values().stream().mapToLong(Long::longValue).max()
                .orElse(-1);
        return new Measurement(windowNanos, accounting, ordered, gcBefore, gcAfter,
                gcBeforeNanos - startNanos, gcAfterNanos - startNanos,
                firstRequestOffsets, first, last - first);
    }

    private static void parkUntil(long deadline) {
        long remaining;
        while ((remaining = deadline - System.nanoTime()) > 0) {
            LockSupport.parkNanos(remaining);
            if (Thread.currentThread().isInterrupted()) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Measurement window interrupted");
            }
        }
    }

    private static Runner runner(Orchestrators orchestrators, Scenario scenario, Mode mode) {
        SearchStrategy strategy = SearchStrategy.valueOf(mode.name());
        if (scenario == Scenario.SEA_RAIL) {
            return () -> {
                SearchCounters counters = new SearchCounters();
                List<Candidate> candidates;
                try (SearchCounters.Scope ignored = SearchCounters.use(counters)) {
                    candidates = orchestrators.seaRail()
                            .search(orchestrators.request(), orchestrators.parameters(),
                                    strategy);
                }
                return new RunOutcome(candidates,
                        Map.of(List.of(Rate.SEA, Rate.RAIL), counters.snapshot()),
                        () -> candidates.stream().map(RouteCandidate::seaRail).toList());
            };
        }
        return () -> {
            SearchRun run = orchestrators.joint().run(orchestrators.request(),
                    orchestrators.parameters(), strategy);
            return new RunOutcome(run.candidates(), run.counters(), run::candidates);
        };
    }

    /**
     * The measured path. Only the accepted search call runs inside the request interval; counter
     * snapshots, result projections and report maps are built by the guard runner outside the
     * window, so latency and throughput measure search work and nothing else.
     */
    private static MeasuredRunner measuredRunner(Orchestrators orchestrators, Scenario scenario,
            Mode mode) {
        SearchStrategy strategy = SearchStrategy.valueOf(mode.name());
        if (scenario == Scenario.SEA_RAIL) {
            return () -> orchestrators.seaRail().search(orchestrators.request(),
                    orchestrators.parameters(), strategy);
        }
        return () -> orchestrators.joint().run(orchestrators.request(),
                orchestrators.parameters(), strategy);
    }

    private static Map<String, Object> counterReport(
            Map<List<Integer>, SearchCounters.Snapshot> counters) {
        Map<String, Object> result = new LinkedHashMap<>();
        counters.forEach((topology, snapshot) ->
                result.put(topology.stream().map(String::valueOf)
                        .collect(Collectors.joining(",")), counterMap(snapshot)));
        return result;
    }

    private static Map<String, Object> counterMap(SearchCounters.Snapshot snapshot) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("rootsExamined", snapshot.rootsExamined());
        value.put("rootsPassed", snapshot.rootsPassed());
        value.put("continuationsExamined", snapshot.continuationsExamined());
        value.put("continuationsPassed", snapshot.continuationsPassed());
        value.put("operationsExamined", snapshot.operationsExamined());
        value.put("operationsPassed", snapshot.operationsPassed());
        value.put("mergeAttempts", snapshot.mergeAttempts());
        value.put("mergeRejections", snapshot.mergeRejections());
        value.put("candidates", snapshot.candidates());
        return value;
    }

    private static Map<String, Object> sampleMap(RequestSample sample) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("worker", sample.worker());
        value.put("threadId", sample.threadId());
        value.put("startOffsetNanos", sample.startOffsetNanos());
        value.put("endOffsetNanos", sample.endOffsetNanos());
        value.put("durationNanos", sample.durationNanos());
        value.put("status", sample.status().name());
        if (sample.error() != null) {
            value.put("error", sample.error());
        }
        return value;
    }

    private static Guard verifyEquivalence(Snapshot snapshot, Orchestrators orchestrators)
            throws Exception {
        List<String> checks = new ArrayList<>();
        List<String> violations = new ArrayList<>();
        AtomicInteger counterViolations = new AtomicInteger();
        AtomicInteger resultViolations = new AtomicInteger();

        Map<Scenario, Map<Mode, RunOutcome>> results = new LinkedHashMap<>();
        for (Scenario scenario : Scenario.values()) {
            Map<Mode, RunOutcome> byMode = new LinkedHashMap<>();
            for (Mode mode : Mode.values()) {
                byMode.put(mode, runner(orchestrators, scenario, mode).run());
            }
            results.put(scenario, byMode);
        }

        for (Scenario scenario : Scenario.values()) {
            Map<Mode, RunOutcome> byMode = results.get(scenario);
            RunOutcome active = byMode.get(Mode.ACTIVE);
            RunOutcome inline = byMode.get(Mode.ACTIVE_INLINE);
            RunOutcome sequential = byMode.get(Mode.SEQUENTIAL);
            checkResult(scenario.key() + " ACTIVE vs ACTIVE_INLINE",
                    active.candidates(), inline.candidates(), checks, violations,
                    resultViolations);
            checkCounters(scenario.key() + " ACTIVE vs ACTIVE_INLINE counters",
                    active.counters(), inline.counters(), checks, violations,
                    counterViolations);
            checkResult(scenario.key() + " ACTIVE vs SEQUENTIAL",
                    active.candidates(), sequential.candidates(), checks, violations,
                    resultViolations);
            List<Candidate> standardRaw = scenario == Scenario.SEA_RAIL
                    ? castCandidates(orchestrators.seaRail().search(orchestrators.request(),
                            orchestrators.parameters()))
                    : null;
            List<RouteCandidate> standard = scenario == Scenario.SEA_RAIL
                    ? standardRaw.stream().map(RouteCandidate::seaRail).toList()
                    : orchestrators.joint().search(orchestrators.request(),
                            orchestrators.parameters());
            checkResult(scenario.key() + " standard entry equals ACTIVE",
                    active.candidates(), standard, checks, violations, resultViolations);
            if (scenario == Scenario.SEA_RAIL) {
                long activeContinuations = active.counters().get(List.of(Rate.SEA, Rate.RAIL))
                        .continuationsExamined();
                long sequentialContinuations = sequential.counters()
                        .get(List.of(Rate.SEA, Rate.RAIL)).continuationsExamined();
                if (sequentialContinuations <= activeContinuations) {
                    counterViolations.incrementAndGet();
                    violations.add("SEQUENTIAL must examine more Sea -> Rail continuations than "
                            + "ACTIVE: active=" + activeContinuations
                            + " sequential=" + sequentialContinuations);
                } else {
                    checks.add("SEQUENTIAL examines the accepted additional continuations");
                }
            }
            for (Mode mode : Mode.values()) {
                checkMergeSums(scenario.key() + " " + mode, byMode.get(mode).counters(),
                        violations, counterViolations);
            }
        }

        List<RouteCandidate> seaRailActive = results.get(Scenario.SEA_RAIL)
                .get(Mode.ACTIVE).candidates();
        List<RouteCandidate> jointActive = results.get(Scenario.JOINT)
                .get(Mode.ACTIVE).candidates();
        Map<List<Integer>, Long> topology = jointActive.stream()
                .collect(Collectors.groupingBy(RouteCandidate::deliveryTypes,
                        LinkedHashMap::new, Collectors.counting()));
        if (!topology.equals(Map.of(
                List.of(952), 10L,
                List.of(519), 2L,
                List.of(215, 214), 139L,
                List.of(995, 214), 121L,
                List.of(215, 1222), 58L))) {
            resultViolations.incrementAndGet();
            violations.add("Joint topology split differs: " + topology);
        } else {
            checks.add("joint topology split 10/2/139/121/58");
        }
        if (jointActive.size() != 330 || seaRailActive.size() != 139) {
            resultViolations.incrementAndGet();
            violations.add("Controlled candidate counts differ: joint=" + jointActive.size()
                    + " sea-rail=" + seaRailActive.size());
        } else {
            checks.add("joint 330 and Sea -> Rail 139 candidates");
        }

        JsonNode manifest = snapshot.manifest();
        JsonNode resultJson = JSON.readTree(Path.of(
                manifest.path("expectedJson").path("path").asText()).toFile());
        List<JsonNode> publicObjects = new ArrayList<>();
        resultJson.forEach(object -> {
            JsonNode clientId = object.path("client_id");
            if (clientId.isNumber() && clientId.decimalValue().signum() == 0) {
                publicObjects.add(object);
            }
        });
        Map<String, Long> publicKeys = publicObjects.stream()
                .map(object -> object.path("key_orig").asText())
                .collect(Collectors.groupingBy(key -> key, LinkedHashMap::new,
                        Collectors.counting()));
        long details = publicObjects.stream()
                .mapToLong(object -> object.path("detail").size()).sum();
        Map<String, Long> candidateKeys = jointActive.stream()
                .map(RouteCandidate::key)
                .collect(Collectors.groupingBy(key -> key, LinkedHashMap::new,
                        Collectors.counting()));
        boolean publicKeysValid = publicObjects.size() == 253 && publicKeys.size() == 253
                && publicKeys.values().stream().allMatch(count -> count == 1)
                && publicKeys.keySet().stream().allMatch(key -> candidateKeys.containsKey(key)
                        && candidateKeys.get(key) == 1);
        if (!publicKeysValid || details != 735) {
            resultViolations.incrementAndGet();
            violations.add("Public slice differs: objects=" + publicObjects.size()
                    + " uniqueKeys=" + publicKeys.size() + " details=" + details
                    + " missingOrRepeated=" + publicKeys.keySet().stream()
                            .filter(key -> !Long.valueOf(1L).equals(candidateKeys.get(key)))
                            .toList());
        } else {
            checks.add("253 public keys are present once and 735 details are preserved");
        }

        List<List<RouteCandidate>> jointByMode = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            jointByMode.add(results.get(Scenario.JOINT).get(mode).candidates());
        }
        try {
            List<List<String>> structuralIssuesByMode = Task008ReferenceStructure
                    .differencesForModes(snapshot.manifest(), snapshot.sources(), jointByMode);
            for (Mode mode : Mode.values()) {
                String label = "joint " + mode + " TASK-006 SQL structure and presentation";
                List<String> structuralIssues = structuralIssuesByMode.get(mode.ordinal());
                if (structuralIssues.isEmpty()) {
                    checks.add(label);
                } else {
                    for (String issue : structuralIssues) {
                        violations.add(label + ": " + issue);
                    }
                    resultViolations.incrementAndGet();
                }
            }
        } catch (Exception failure) {
            for (Mode mode : Mode.values()) {
                violations.add("joint " + mode
                        + " TASK-006 SQL structure and presentation failed: " + failure);
                resultViolations.incrementAndGet();
            }
        }

        for (Scenario scenario : Scenario.values()) {
            for (Mode mode : Mode.values()) {
                RunOutcome baseline = results.get(scenario).get(mode);
                Runner runner = runner(orchestrators, scenario, mode);
                for (int concurrency : List.of(1, 4)) {
                    List<RunOutcome> concurrent = concurrentRuns(runner, concurrency);
                    for (int worker = 0; worker < concurrent.size(); worker++) {
                        String label = scenario.key() + " " + mode + " c" + concurrency
                                + " worker " + worker;
                        checkResult(label, baseline.candidates(),
                                concurrent.get(worker).candidates(), checks, violations,
                                resultViolations);
                        checkCounters(label + " counters", baseline.counters(),
                                concurrent.get(worker).counters(), checks, violations,
                                counterViolations);
                    }
                }
            }
        }

        Map<String, Map<String, Object>> counters = new LinkedHashMap<>();
        results.forEach((scenario, byMode) -> byMode.forEach((mode, run) ->
                counters.put(scenario.key() + ":" + mode, counterReport(run.counters()))));
        boolean passed = violations.isEmpty();
        if (passed) {
            checks.add("all result and counter equivalence checks passed before warmup");
        }
        return new Guard(passed, List.copyOf(checks), List.copyOf(violations),
                counterViolations.get(), resultViolations.get(), counters,
                Map.of(Scenario.SEA_RAIL, 139L, Scenario.JOINT, 330L));
    }

    private static void checkResult(String label, List<RouteCandidate> expected,
            List<RouteCandidate> actual, List<String> checks, List<String> violations,
            AtomicInteger resultViolations) {
        try {
            Task008Equivalence.requireSame(label, expected, actual);
            checks.add(label);
        } catch (IllegalStateException failure) {
            violations.add(failure.getMessage());
            resultViolations.incrementAndGet();
        }
    }

    private static void checkCounters(String label,
            Map<List<Integer>, SearchCounters.Snapshot> expected,
            Map<List<Integer>, SearchCounters.Snapshot> actual, List<String> checks,
            List<String> violations, AtomicInteger counterViolations) {
        try {
            Task008Equivalence.requireSameCounters(label, expected, actual);
            checks.add(label);
        } catch (IllegalStateException failure) {
            violations.add(failure.getMessage());
            counterViolations.incrementAndGet();
        }
    }

    private static void checkMergeSums(String label,
            Map<List<Integer>, SearchCounters.Snapshot> counters, List<String> violations,
            AtomicInteger counterViolations) {
        for (List<Integer> composite : List.of(List.of(215, 214), List.of(995, 214),
                List.of(215, 1222))) {
            SearchCounters.Snapshot value = counters.get(composite);
            if (value != null && value.mergeAttempts() != value.candidates()
                    + value.mergeRejections()) {
                counterViolations.incrementAndGet();
                violations.add(label + " Merge sum differs topology=" + composite
                        + " attempts=" + value.mergeAttempts()
                        + " candidates=" + value.candidates()
                        + " rejections=" + value.mergeRejections());
            }
        }
        for (List<Integer> single : List.of(List.of(952), List.of(519))) {
            SearchCounters.Snapshot value = counters.get(single);
            if (value != null && (value.mergeAttempts() != 0
                    || value.mergeRejections() != 0)) {
                counterViolations.incrementAndGet();
                violations.add(label + " single topology has Merge work topology=" + single);
            }
        }
    }

    private static List<RunOutcome> concurrentRuns(Runner runner, int count) throws Exception {
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        RunOutcome[] results = new RunOutcome[count];
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int worker = i;
            Thread thread = Thread.ofPlatform().name("task008-guard-" + worker).start(() -> {
                ready.countDown();
                try {
                    start.await();
                    results[worker] = runner.run();
                } catch (Throwable error) {
                    failure.compareAndSet(null, error);
                }
            });
            threads.add(thread);
        }
        ready.await();
        start.countDown();
        for (Thread thread : threads) {
            thread.join();
        }
        if (failure.get() != null) {
            throw new IllegalStateException("Concurrent guard failed", failure.get());
        }
        for (int i = 0; i < count; i++) {
            if (results[i] == null) {
                throw new IllegalStateException("Concurrent guard worker " + i + " has no result");
            }
        }
        return List.of(results);
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> castCandidates(List<?> candidates) {
        return (List<T>) candidates;
    }

    private static Prepared prepare() throws Exception {
        JsonNode manifest = JSON.readTree(MANIFEST.toFile());
        long referenceStart = System.nanoTime();
        verifyReferenceHashes(manifest);
        long referenceNanos = System.nanoTime() - referenceStart;

        // The heap snapshot procedure requests GC itself, so its collections are measured apart
        // from the collections that belong to the load phase. The load phase covers the eight CSV
        // reads and the working search structures built from them, which is the ready snapshot.
        GcSnapshot gcBeforeHeap = gc();
        HeapSample heapBefore = heapSample();
        GcSnapshot gcBeforeLoad = gc();
        long loadStart = System.nanoTime();
        Snapshot snapshot = loadSnapshot(manifest);
        Orchestrators orchestrators = new Orchestrators(snapshot);
        long loadNanos = System.nanoTime() - loadStart;
        GcSnapshot gcAfterLoad = gc();
        HeapSample heapAfter = heapSample();
        GcSnapshot gcAfterHeap = gc();

        Map<String, Object> report = loadReport(snapshot, loadNanos, heapBefore, heapAfter,
                gcBeforeLoad, gcAfterLoad, gcBeforeHeap, gcAfterHeap);
        report.put("referenceVerificationNanos", referenceNanos);
        report.put("referenceVerificationFiles", 3);
        report.put("searchStructures", List.of("SeaUnit", "RailUnit", "DropOffUnit",
                "SocSearchOrchestrator", "RentUnit.byDirection", "SingleRateUnit",
                "RoadUnit"));
        report.put("structuresBuilt", true);
        return new Prepared(snapshot, orchestrators, report);
    }

    private static void verifyReferenceHashes(JsonNode manifest) {
        for (String reference : List.of("savedRequest", "expectedTree", "expectedJson")) {
            JsonNode node = manifest.path(reference);
            Path path = Path.of(node.path("path").asText());
            if (!node.path("sha256").asText().equals(Task004Csv.sha256(path))) {
                throw new IllegalStateException("SHA-256 mismatch " + path);
            }
        }
    }

    private static Snapshot loadSnapshot(JsonNode manifest) {
        if (manifest.path("sources").size() != 8) {
            throw new IllegalStateException("Expected eight manifest sources");
        }
        MissingColumns missing = new MissingColumns(
                manifest.path("controlledMissingValues").path("clientId").intValue(),
                manifest.path("controlledMissingValues").path("isAgent").booleanValue(),
                manifest.path("controlledMissingValues").path("conditionId").intValue());
        Map<String, RateSet> sources = new LinkedHashMap<>();
        Map<String, Long> rows = new LinkedHashMap<>();
        for (JsonNode source : manifest.path("sources")) {
            Path path = Path.of(source.path("path").asText());
            String sha256 = source.path("sha256").asText();
            RateSet set = RateCsvLoader.load(path, sha256, missing);
            if (set.rates().size() != source.path("rows").asInt()) {
                throw new IllegalStateException("Row count mismatch " + path);
            }
            sources.put(source.path("key").asText(), set);
            rows.put(source.path("key").asText(), (long) set.rates().size());
        }
        JsonNode parametersNode = manifest.path("parameters");
        Set<Integer> nak = new HashSet<>();
        parametersNode.path("fullNakCharterers").forEach(node -> nak.add(node.intValue()));
        SearchParameters parameters = new SearchParameters(
                ZonedDateTime.parse(manifest.path("buildMoment").asText()),
                parametersNode.path("dropOffDeliveryType").intValue(),
                parametersNode.path("agentChartererId").intValue(), nak,
                ReferenceDirectories.assumeComplete());
        JsonNode requestNode = manifest.path("request");
        SearchRequest request = new SearchRequest(
                requestNode.path("placeFrom").intValue(),
                requestNode.hasNonNull("placeFromExtId")
                        ? requestNode.get("placeFromExtId").intValue() : null,
                requestNode.path("placeTo").intValue(),
                requestNode.path("unitType").intValue());
        return new Snapshot(manifest, sources, rows, request, parameters, missing);
    }

    private static Map<String, Object> loadReport(Snapshot snapshot, long loadNanos,
            HeapSample before, HeapSample after, GcSnapshot gcBeforeLoad, GcSnapshot gcAfterLoad,
            GcSnapshot gcBeforeHeap, GcSnapshot gcAfterHeap) {
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("durationNanos", loadNanos);
        report.put("durationUnit", "nanoseconds");
        report.put("rows", snapshot.rows());
        List<Map<String, Object>> sources = new ArrayList<>();
        snapshot.manifest().path("sources").forEach(source -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("key", source.path("key").asText());
            value.put("path", source.path("path").asText());
            value.put("sha256", source.path("sha256").asText());
            value.put("rows", source.path("rows").asLong());
            sources.add(value);
        });
        report.put("sources", sources);
        report.put("heapBefore", heapMap(before));
        report.put("heapAfter", heapMap(after));
        report.put("heapDeltaBytes", after.usedAfter() - before.usedAfter());
        report.put("gcCount", gcAfterLoad.count() - gcBeforeLoad.count());
        report.put("gcTimeMillis", gcAfterLoad.timeMillis() - gcBeforeLoad.timeMillis());
        report.put("gcScope", "load phase only, between the two heap snapshots");
        report.put("heapBeforeSnapshotGcCount",
                gcBeforeLoad.count() - gcBeforeHeap.count());
        report.put("heapBeforeSnapshotGcTimeMillis",
                gcBeforeLoad.timeMillis() - gcBeforeHeap.timeMillis());
        report.put("heapAfterSnapshotGcCount", gcAfterHeap.count() - gcAfterLoad.count());
        report.put("heapAfterSnapshotGcTimeMillis",
                gcAfterHeap.timeMillis() - gcAfterLoad.timeMillis());
        return report;
    }

    private static Map<String, Object> heapMap(HeapSample sample) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("usedBeforeGcBytes", sample.usedBefore());
        value.put("usedAfterGcBytes", sample.usedAfter());
        value.put("maxBytes", sample.max());
        value.put("gcRequested", true);
        value.put("procedure", sample.procedure());
        return value;
    }

    private static HeapSample heapSample() throws InterruptedException {
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        long usedBefore = memory.getHeapMemoryUsage().getUsed();
        memory.gc();
        Thread.sleep(50);
        long usedAfter = memory.getHeapMemoryUsage().getUsed();
        return new HeapSample(usedBefore, usedAfter, memory.getHeapMemoryUsage().getMax(),
                "MemoryMXBean.gc() then 50 ms pause");
    }

    private static GcSnapshot gc() {
        long count = 0;
        long time = 0;
        for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (collector.getCollectionCount() > 0) {
                count += collector.getCollectionCount();
            }
            if (collector.getCollectionTime() > 0) {
                time += collector.getCollectionTime();
            }
        }
        return new GcSnapshot(count, time);
    }

    private static List<String> writeSummary(Path output, Profile profile,
            List<Map<String, Object>> attempts, List<Map<String, Object>> diagnostics)
            throws IOException {
        Map<String, Object> summary = summarize(profile, attempts, diagnostics);
        writeJson(output.resolve("summary.json"), summary);
        @SuppressWarnings("unchecked")
        List<String> problems = (List<String>) summary.get("problems");
        return problems;
    }

    /**
     * Aggregates only complete, valid series. Incomplete groups keep their per-run diagnostics but
     * contribute no metrics or comparisons and are returned as launch problems.
     */
    static Map<String, Object> summarize(Profile profile, List<Map<String, Object>> attempts,
            List<Map<String, Object>> diagnostics) {
        Map<String, List<Map<String, Object>>> finalAttempts = new LinkedHashMap<>();
        for (Map<String, Object> attempt : attempts) {
            finalAttempts.computeIfAbsent((String) attempt.get("group"),
                    key -> new ArrayList<>()).add(attempt);
        }
        List<Map<String, Object>> configurations = new ArrayList<>();
        List<Map<String, Object>> excluded = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> group : finalAttempts.entrySet()) {
            Map<String, Object> attempt = group.getValue().get(group.getValue().size() - 1);
            int windowMillis = (int) number(attempt, "windowMillis");
            List<Map<String, Object>> wrappers = wrappers(attempt);
            Map<String, List<Map<String, Object>>> byMode = new LinkedHashMap<>();
            for (Mode mode : Mode.values()) {
                byMode.put(mode.name(), new ArrayList<>());
            }
            List<Map<String, Object>> unassigned = new ArrayList<>();
            for (Map<String, Object> wrapper : wrappers) {
                String mode = string(runMap(wrapper), "mode");
                if (byMode.containsKey(mode)) {
                    byMode.get(mode).add(wrapper);
                } else {
                    unassigned.add(wrapper);
                }
            }
            List<String> reasons = new ArrayList<>();
            for (Map<String, Object> wrapper : unassigned) {
                reasons.add(wrapper.get("id") + " has no valid mode");
            }
            for (Mode mode : Mode.values()) {
                List<Map<String, Object>> modeWrappers = byMode.get(mode.name());
                Set<Integer> repeats = new TreeSet<>();
                for (Map<String, Object> wrapper : modeWrappers) {
                    int repeat = (int) number(runMap(wrapper), "repeat");
                    if (!repeats.add(repeat)) {
                        reasons.add(mode + " repeat " + repeat + " is duplicated");
                    }
                }
                if (modeWrappers.size() != profile.repeats()) {
                    reasons.add(mode + " has " + modeWrappers.size() + " runs, expected "
                            + profile.repeats());
                }
                for (int repeat = 1; repeat <= profile.repeats(); repeat++) {
                    Map<String, Object> wrapper = find(modeWrappers, repeat);
                    if (wrapper == null) {
                        reasons.add(mode + " repeat " + repeat + " is missing");
                    } else {
                        validateRun(group.getKey(), profile, mode, repeat, windowMillis,
                                wrapper, reasons);
                    }
                }
            }
            boolean included = reasons.isEmpty();
            Map<String, Object> configuration = new LinkedHashMap<>();
            configuration.put("group", group.getKey());
            configuration.put("windowMillis", windowMillis);
            Map<String, Map<String, List<Double>>> metrics = new LinkedHashMap<>();
            Map<String, Object> modeSummary = new LinkedHashMap<>();
            for (Mode mode : Mode.values()) {
                List<Map<String, Object>> modeRuns = byMode.get(mode.name()).stream()
                        .map(Task008Benchmark::runMap)
                        .filter(run -> !run.isEmpty())
                        .toList();
                if (included) {
                    metrics.put(mode.name(), summaryMetrics(modeRuns));
                } else {
                    metrics.put(mode.name(), Map.of());
                }
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("runs", byMode.get(mode.name()).stream()
                        .map(Task008Benchmark::runSummary)
                        .toList());
                Map<String, Object> stats = new LinkedHashMap<>();
                metrics.get(mode.name()).forEach((metric, values) -> {
                    Stats value = Task008BenchmarkModel.stats(values);
                    stats.put(metric, Map.of("median", value.median(),
                            "min", value.min(), "max", value.max()));
                });
                summary.put("metrics", stats);
                modeSummary.put(mode.name(), summary);
            }
            configuration.put("modes", modeSummary);
            configuration.put("comparisons", included ? comparisons(metrics) : List.of());
            configuration.put("included", included);
            if (!included) {
                excluded.add(Map.of("group", group.getKey(), "reasons", reasons));
                problems.add(group.getKey() + ": " + String.join("; ", reasons));
            }
            configurations.add(configuration);
        }
        for (Map<String, Object> wrapper : diagnostics) {
            Map<String, Object> run = runMap(wrapper);
            String id = String.valueOf(wrapper.get("id"));
            if (number(wrapper, "exitCode") != 0) {
                problems.add("diagnostic " + id + " exitCode=" + number(wrapper, "exitCode"));
            } else if (run.isEmpty()) {
                problems.add("diagnostic " + id + " has no run.json");
            } else if (!Boolean.TRUE.equals(run.get("included"))) {
                problems.add("diagnostic " + id + " is excluded");
            } else if (run.get("diagnosticIterations") instanceof List<?> iterations
                    && iterations.size() < 3) {
                problems.add("diagnostic " + id + " has " + iterations.size()
                        + " iterations, expected 3");
            }
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("task", "TASK-008");
        summary.put("profile", profile.name());
        summary.put("minSamples", profile.minSamples());
        summary.put("latencyUnit", "nanoseconds");
        summary.put("attempts", attempts);
        summary.put("configurations", configurations);
        summary.put("excluded", excluded);
        summary.put("problems", problems);
        summary.put("diagnostics", diagnostics);
        return summary;
    }

    private static void validateRun(String group, Profile profile, Mode mode, int repeat,
            int windowMillis, Map<String, Object> wrapper, List<String> reasons) {
        String id = String.valueOf(wrapper.get("id"));
        if (number(wrapper, "exitCode") != 0) {
            reasons.add(id + " exitCode=" + number(wrapper, "exitCode"));
            return;
        }
        Map<String, Object> run = runMap(wrapper);
        if (run.isEmpty()) {
            reasons.add(id + " has no run.json");
            return;
        }
        String scenario = group.substring(0, group.lastIndexOf("-c"));
        int concurrency = Integer.parseInt(group.substring(group.lastIndexOf("-c") + 2));
        requireEquals(id, "id", id, string(run, "id"), reasons);
        requireEquals(id, "profile", profile.name(), string(run, "profile"), reasons);
        requireEquals(id, "scenario", scenario, string(run, "scenario"), reasons);
        requireEquals(id, "mode", mode.name(), string(run, "mode"), reasons);
        requireEquals(id, "concurrency", (long) concurrency,
                number(run, "concurrency"), reasons);
        requireEquals(id, "repeat", (long) repeat, number(run, "repeat"), reasons);
        requireEquals(id, "windowMillis", (long) windowMillis,
                number(run, "windowMillis"), reasons);
        requireEquals(id, "included", true, Boolean.TRUE.equals(run.get("included")), reasons);
        requireEquals(id, "wrapper included", true,
                Boolean.TRUE.equals(wrapper.get("included")), reasons);
        requireEquals(id, "errors", 0L, number(run, "errors"), reasons);
        requireEquals(id, "counterMismatches", 0L,
                number(run, "counterMismatches"), reasons);
        requireEquals(id, "resultMismatches", 0L,
                number(run, "resultMismatches"), reasons);
        Map<String, Object> equivalence = nested(run, "equivalence");
        requireEquals(id, "equivalence.passed", true,
                Boolean.TRUE.equals(equivalence.get("passed")), reasons);
        if (equivalence.get("violations") instanceof List<?> violations
                && !violations.isEmpty()) {
            reasons.add(id + " equivalence violations=" + violations);
        }
        long completed = number(run, "completed");
        if (completed < profile.minSamples()) {
            reasons.add(id + " completed=" + completed + " below minSamples="
                    + profile.minSamples());
        }
        if (number(run, "p50Nanos") <= 0) {
            reasons.add(id + " has no positive p50Nanos");
        }
        if (number(run, "p99Nanos") < number(run, "p50Nanos")) {
            reasons.add(id + " has p99Nanos below p50Nanos");
        }
        if (decimal(run, "throughputPerSecond") <= 0) {
            reasons.add(id + " has no positive throughput");
        }
        if (!(run.get("samples") instanceof List<?> samples) || samples.isEmpty()) {
            reasons.add(id + " has no raw samples");
        }
        if (run.get("exclusionReasons") instanceof List<?> exclusionReasons
                && !exclusionReasons.isEmpty()) {
            reasons.add(id + " exclusionReasons=" + exclusionReasons);
        }
    }

    private static void requireEquals(String id, String field, Object expected, Object actual,
            List<String> reasons) {
        if (!Objects.equals(expected, actual)) {
            reasons.add(id + " " + field + " expected=" + expected + " actual=" + actual);
        }
    }

    private static Map<String, Object> find(List<Map<String, Object>> wrappers, int repeat) {
        for (Map<String, Object> wrapper : wrappers) {
            if (number(runMap(wrapper), "repeat") == repeat) {
                return wrapper;
            }
        }
        return null;
    }

    private static Map<String, Object> runSummary(Map<String, Object> wrapper) {
        Map<String, Object> run = runMap(wrapper);
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("id", wrapper.get("id"));
        value.put("exitCode", wrapper.get("exitCode"));
        value.put("included", wrapper.get("included"));
        value.put("completed", wrapper.get("completed"));
        if (run.isEmpty()) {
            value.put("missing", true);
            if (wrapper.containsKey("error")) {
                value.put("error", wrapper.get("error"));
            }
            return value;
        }
        for (String key : List.of("mode", "concurrency", "repeat", "windowMillis", "included",
                "completed", "p50Nanos", "p95Nanos", "p99Nanos", "throughputPerSecond",
                "errors", "counterMismatches", "exclusionReasons")) {
            if (run.containsKey(key)) {
                value.put(key, run.get(key));
            }
        }
        if (run.containsKey("error")) {
            value.put("error", run.get("error"));
        }
        if (wrapper.containsKey("error")) {
            value.put("error", wrapper.get("error"));
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> wrappers(Map<String, Object> attempt) {
        List<Map<String, Object>> wrappers = new ArrayList<>();
        for (Object value : (List<Object>) attempt.get("runs")) {
            wrappers.add((Map<String, Object>) value);
        }
        return wrappers;
    }

    private static Map<String, Object> runMap(Map<String, Object> wrapper) {
        Object run = wrapper.get("run");
        if (run instanceof Map<?, ?> map && !map.isEmpty()) {
            @SuppressWarnings("unchecked")
            Map<String, Object> cast = (Map<String, Object>) map;
            return cast;
        }
        return Map.of();
    }

    private static String string(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? null : value.toString();
    }

    private static List<Map<String, Object>> comparisons(
            Map<String, Map<String, List<Double>>> metrics) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (List<String> pair : List.of(
                List.of("ACTIVE", "ACTIVE_INLINE"),
                List.of("ACTIVE_INLINE", "SEQUENTIAL"))) {
            Map<String, Object> comparison = new LinkedHashMap<>();
            comparison.put("left", pair.get(0));
            comparison.put("right", pair.get(1));
            Map<String, Object> values = new LinkedHashMap<>();
            for (String metric : List.of("p50Nanos", "p95Nanos", "p99Nanos",
                    "throughputPerSecond")) {
                Stats left = Task008BenchmarkModel.stats(metrics.get(pair.get(0)).get(metric));
                Stats right = Task008BenchmarkModel.stats(metrics.get(pair.get(1)).get(metric));
                Map<String, Object> value = new LinkedHashMap<>();
                value.put("leftMedian", left.median());
                value.put("rightMedian", right.median());
                value.put("deltaMedian", right.median() - left.median());
                value.put("rangesOverlap", Task008BenchmarkModel.overlaps(left, right));
                values.put(metric, value);
            }
            comparison.put("metrics", values);
            result.add(comparison);
        }
        return result;
    }

    private static void writeEnvironment(Path output, Profile profile) throws IOException {
        Map<String, Object> environment = new LinkedHashMap<>();
        environment.put("task", "TASK-008");
        environment.put("profile", profile.name());
        environment.put("generatedAt", Instant.now().toString());
        environment.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        environment.put("arch", System.getProperty("os.arch"));
        environment.put("availableProcessors", Runtime.getRuntime().availableProcessors());
        environment.put("jvmVersion", System.getProperty("java.version"));
        environment.put("jvmVendor", System.getProperty("java.vendor"));
        environment.put("coordinatorJvmArgs",
                ManagementFactory.getRuntimeMXBean().getInputArguments());
        environment.put("coordinatorMaxHeapBytes", Runtime.getRuntime().maxMemory());
        environment.put("measuredJvmArgsPerRun", "each run.json records the actual "
                + "ManagementFactory.getRuntimeMXBean().getInputArguments() of that measured JVM");
        Map<String, Object> revision = Task008Environment.revision();
        environment.put("gitHead", revision.get("gitHead"));
        environment.put("sourceTreeSha256", revision.get("sourceTreeSha256"));
        environment.put("workingTreeDirty", revision.get("workingTreeDirty"));
        environment.put("revision", revision);
        environment.put("limits", Task008Environment.limits());
        environment.put("measuredJvmArgs", JVM_ARGS);
        environment.put("fileCache", "OS page cache is not cleared; first load of each process "
                + "reads local files, later processes may benefit from the warm cache");
        JsonNode manifest = JSON.readTree(MANIFEST.toFile());
        Map<String, Object> hashes = new LinkedHashMap<>();
        manifest.path("sources").forEach(source -> hashes.put(source.path("path").asText(),
                source.path("sha256").asText()));
        for (String reference : List.of("savedRequest", "expectedTree", "expectedJson")) {
            hashes.put(manifest.path(reference).path("path").asText(),
                    manifest.path(reference).path("sha256").asText());
        }
        environment.put("inputHashes", hashes);
        writeJson(output.resolve("environment.json"), environment);
        System.out.println("TASK-008 revision: HEAD=" + revision.get("gitHead")
                + " dirty=" + revision.get("workingTreeDirty")
                + " sourceTree=" + revision.get("sourceTreeSha256"));
    }

    private static void writeHashes(Path output) throws IOException {
        List<String> lines = new ArrayList<>();
        try (var files = Files.walk(output)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> !path.getFileName().toString().equals("sha256.txt"))
                    .sorted()
                    .forEach(path -> lines.add(Task004Csv.sha256(path) + "  "
                            + output.relativize(path)));
        }
        Files.write(output.resolve("sha256.txt"), lines, StandardCharsets.UTF_8);
    }

    private static void writeJson(Path path, Object value) throws IOException {
        Files.createDirectories(path.getParent());
        JSON.writerWithDefaultPrettyPrinter().writeValue(path.toFile(), value);
    }

    private static Profile profile(Map<String, String> options) {
        return switch (required(options, "profile")) {
            case "smoke" -> Profile.smoke();
            case "full" -> Profile.full();
            default -> throw new IllegalArgumentException("Unknown profile");
        };
    }

    private static Scenario scenario(String value) {
        for (Scenario scenario : Scenario.values()) {
            if (scenario.key().equals(value)) {
                return scenario;
            }
        }
        throw new IllegalArgumentException("Unknown scenario " + value);
    }

    /** Metric series for one mode; keeps fractional throughput and reads load data where stored. */
    static Map<String, List<Double>> summaryMetrics(List<Map<String, Object>> runs) {
        Map<String, List<Double>> metrics = new LinkedHashMap<>();
        for (String metric : List.of("p50Nanos", "p95Nanos", "p99Nanos",
                "throughputPerSecond", "completed")) {
            metrics.put(metric, runs.stream().map(run -> decimal(run, metric)).toList());
        }
        metrics.put("loadDurationNanos", runs.stream()
                .map(run -> decimal(nested(run, "load"), "durationNanos")).toList());
        metrics.put("heapDeltaBytes", runs.stream()
                .map(run -> decimal(nested(run, "load"), "heapDeltaBytes")).toList());
        return metrics;
    }

    private static double decimal(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Number number ? number.doubleValue() : 0;
    }

    private static long number(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Number number ? number.longValue() : 0;
    }

    private static Map<String, Object> nested(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Map<?, ?> nested) {
            @SuppressWarnings("unchecked")
            Map<String, Object> cast = (Map<String, Object>) nested;
            return cast;
        }
        return Map.of();
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (String arg : args) {
            if (arg.startsWith("--")) {
                String body = arg.substring(2);
                int separator = body.indexOf('=');
                if (separator < 0) {
                    options.put(body, "true");
                } else {
                    options.put(body.substring(0, separator), body.substring(separator + 1));
                }
            }
        }
        return options;
    }

    private static String required(Map<String, String> options, String key) {
        String value = options.get(key);
        if (value == null) {
            throw new IllegalArgumentException("Missing --" + key);
        }
        return value;
    }

    @FunctionalInterface
    private interface Runner {
        RunOutcome run();
    }

    /** One measured request: the accepted search call only, with no report representation. */
    @FunctionalInterface
    private interface MeasuredRunner {
        void run();
    }

    /**
     * One executed request. The raw search result is kept as returned; the TASK-008 comparison
     * projection is built lazily only in the pre-window guard, never inside the measured window.
     */
    private record RunOutcome(List<?> raw, Map<List<Integer>, SearchCounters.Snapshot> counters,
            Supplier<List<RouteCandidate>> projection) {

        List<RouteCandidate> candidates() {
            return projection.get();
        }
    }

    private record HeapSample(long usedBefore, long usedAfter, long max, String procedure) {
    }

    private record GcSnapshot(long count, long timeMillis) {
    }

    private record Prepared(Snapshot snapshot, Orchestrators orchestrators,
            Map<String, Object> loadReport) {
    }

    private record Snapshot(JsonNode manifest, Map<String, RateSet> sources,
            Map<String, Long> rows, SearchRequest request, SearchParameters parameters,
            MissingColumns missing) {
    }

    private record Measurement(long windowNanos, Accounting accounting,
            List<RequestSample> samples, GcSnapshot gcBefore, GcSnapshot gcAfter,
            long gcBeforeOffsetNanos, long gcAfterOffsetNanos,
            Map<Integer, Long> firstRequestOffsets, long firstRequestOffsetNanos,
            long startSpreadNanos) {
    }

    private record Guard(boolean passed, List<String> checks, List<String> violations,
            int counterViolations, int resultViolations,
            Map<String, Map<String, Object>> counters,
            Map<Scenario, Long> candidateCounts) {

        Map<String, Object> counters(Scenario scenario, Mode mode) {
            return counters.get(scenario.key() + ":" + mode);
        }

        long candidateCount(Scenario scenario) {
            return candidateCounts.get(scenario);
        }

        Map<String, Object> report() {
            Map<String, Object> report = new LinkedHashMap<>();
            report.put("passed", passed);
            report.put("checks", checks);
            report.put("violations", violations);
            report.put("counterViolations", counterViolations);
            report.put("resultViolations", resultViolations);
            report.put("candidateCounts", Map.of(
                    "sea-rail", candidateCount(Scenario.SEA_RAIL),
                    "joint", candidateCount(Scenario.JOINT)));
            report.put("counters", counters);
            return report;
        }
    }

    private static final class Orchestrators {
        private final DropOffUnit dropOff;
        private final SearchOrchestrator seaRail;
        private final JointSearchOrchestrator joint;
        private final SearchRequest request;
        private final SearchParameters parameters;

        private Orchestrators(Snapshot snapshot) {
            Map<String, RateSet> sources = snapshot.sources();
            dropOff = new DropOffUnit(sources.get("dropoff"));
            seaRail = new SearchOrchestrator(new SeaUnit(sources.get("sea")),
                    new RailUnit(sources.get("rail")), dropOff);
            joint = new JointSearchOrchestrator(seaRail,
                    new SocSearchOrchestrator(new SeaUnit(sources.get("socsea")),
                            new RailUnit(sources.get("rail")),
                            new RentUnit(sources.get("rent"))),
                    new SeaUnit(sources.get("sea")),
                    new SingleRateUnit(RateSet.of(concat(
                            sources.get("direct").rates(), sources.get("endtoend").rates()))),
                    new RoadUnit(sources.get("car"), dropOff));
            request = snapshot.request();
            parameters = snapshot.parameters();
        }

        SearchOrchestrator seaRail() {
            return seaRail;
        }

        JointSearchOrchestrator joint() {
            return joint;
        }

        SearchRequest request() {
            return request;
        }

        SearchParameters parameters() {
            return parameters;
        }

        private static List<Rate> concat(List<Rate> first, List<Rate> second) {
            List<Rate> result = new ArrayList<>(first);
            result.addAll(second);
            return result;
        }
    }
}
