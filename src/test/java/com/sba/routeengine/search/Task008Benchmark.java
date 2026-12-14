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
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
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

                boolean enough = results.stream().allMatch(result ->
                        Boolean.TRUE.equals(result.get("included"))
                                && number(result, "completed") >= profile.minSamples());
                if (!"full".equals(profile.name()) || enough
                        || windowMillis >= 240_000) {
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
        writeSummary(output, profile, attempts, diagnostics);
        writeHashes(output);
        System.out.println("TASK-008 benchmark finished: " + output.resolve("summary.json"));
    }

    private static RunSpec withWindow(RunSpec spec, int windowMillis) {
        return new RunSpec(spec.id(), spec.scenario(), spec.mode(), spec.concurrency(),
                spec.repeat(), spec.order(), spec.warmupMillis(), windowMillis);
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
        }
        if (!finished) {
            result.put("included", false);
            result.put("timeout", true);
        }
        return result;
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
        GcSnapshot gcBeforeLoad = gc();
        HeapSample heapBefore = heapSample();
        long loadStart = System.nanoTime();
        Snapshot snapshot = loadSnapshot();
        long loadNanos = System.nanoTime() - loadStart;
        HeapSample heapAfter = heapSample();
        GcSnapshot gcAfterLoad = gc();

        output.put("load", loadReport(snapshot, loadNanos, heapBefore, heapAfter,
                gcBeforeLoad, gcAfterLoad));
        Guard guard = verifyEquivalence(snapshot);
        output.put("equivalence", guard.report());
        if (!guard.passed()) {
            throw new IllegalStateException("Equivalence guard failed: " + guard.checks());
        }

        Orchestrators orchestrators = new Orchestrators(snapshot);
        Runner runner = runner(orchestrators, scenario, mode);
        Map<String, Object> expectedCounters = guard.counters(scenario, mode);
        long expectedCount = guard.candidateCount(scenario);

        GcSnapshot warmupGcBefore = gc();
        long warmupStart = System.nanoTime();
        long warmupCompleted = warmup(runner, concurrency, warmupMillis);
        long warmupNanos = System.nanoTime() - warmupStart;
        GcSnapshot warmupGcAfter = gc();

        GcSnapshot measureGcBefore = gc();
        Measurement measurement = measure(runner, concurrency, windowMillis,
                expectedCounters, expectedCount);
        GcSnapshot measureGcAfter = gc();

        output.put("warmup", Map.of(
                "completed", warmupCompleted,
                "durationNanos", warmupNanos,
                "gcCount", warmupGcAfter.count() - warmupGcBefore.count(),
                "gcTimeMillis", warmupGcAfter.timeMillis() - warmupGcBefore.timeMillis()));
        output.put("windowNanos", measurement.windowNanos());
        output.put("completed", measurement.accounting().completed());
        output.put("overWindow", measurement.accounting().overWindow());
        output.put("errors", measurement.accounting().errors());
        output.put("throughputPerSecond", measurement.accounting().throughputPerSecond());
        output.put("p50Nanos", measurement.accounting().p50Nanos());
        output.put("p95Nanos", measurement.accounting().p95Nanos());
        output.put("p99Nanos", measurement.accounting().p99Nanos());
        output.put("latencyUnit", "nanoseconds");
        output.put("measurementGcCount", measureGcAfter.count() - measureGcBefore.count());
        output.put("measurementGcTimeMillis",
                measureGcAfter.timeMillis() - measureGcBefore.timeMillis());
        output.put("counters", expectedCounters);
        output.put("counterMismatches", measurement.counterMismatches());
        output.put("samples", measurement.samples().stream()
                .map(Task008Benchmark::sampleMap).toList());

        List<String> reasons = new ArrayList<>();
        if (measurement.accounting().errors() > 0) {
            reasons.add("request errors");
        }
        if (measurement.counterMismatches() > 0) {
            reasons.add("counter mismatch");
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
        GcSnapshot gcBeforeLoad = gc();
        HeapSample heapBefore = heapSample();
        long loadStart = System.nanoTime();
        Snapshot snapshot = loadSnapshot();
        long loadNanos = System.nanoTime() - loadStart;
        HeapSample heapAfter = heapSample();
        GcSnapshot gcAfterLoad = gc();
        output.put("load", loadReport(snapshot, loadNanos, heapBefore, heapAfter,
                gcBeforeLoad, gcAfterLoad));

        Orchestrators orchestrators = new Orchestrators(snapshot);
        Runner runner = runner(orchestrators, scenario, mode);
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
            iteration.put("candidateCount", outcome.result().size());
            iteration.put("counters", outcome.counters());
            iteration.put("stages", stages(collector.snapshot()));
            iterations.add(iteration);
        }
        output.put("diagnosticIterations", iterations);
        output.put("diagnosticUnits", "nanoseconds");
        output.put("included", true);
        output.put("exclusionReasons", List.of());
        return output;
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

    private static long warmup(Runner runner, int concurrency, int warmupMillis)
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

    private static Measurement measure(Runner runner, int concurrency, int windowMillis,
            Map<String, Object> expectedCounters, long expectedCount) throws Exception {
        long windowNanos = TimeUnit.MILLISECONDS.toNanos(windowMillis);
        long windowStart = System.nanoTime();
        CountDownLatch ready = new CountDownLatch(concurrency);
        CountDownLatch start = new CountDownLatch(1);
        List<RequestSample> samples = java.util.Collections.synchronizedList(new ArrayList<>());
        AtomicLong counterMismatches = new AtomicLong();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < concurrency; i++) {
            int worker = i;
            Thread thread = Thread.ofPlatform().name("task008-measure-" + worker).start(() -> {
                ready.countDown();
                try {
                    start.await();
                    while (true) {
                        long startOffset = System.nanoTime() - windowStart;
                        if (startOffset >= windowNanos) {
                            break;
                        }
                        long requestStart = System.nanoTime();
                        String error = null;
                        RunOutcome outcome = null;
                        try {
                            outcome = runner.run();
                        } catch (Throwable requestFailure) {
                            error = requestFailure.toString();
                        }
                        long requestEnd = System.nanoTime();
                        if (outcome != null) {
                            if (!expectedCounters.equals(outcome.counters())) {
                                counterMismatches.incrementAndGet();
                                error = "counter mismatch";
                            } else if (outcome.result().size() != expectedCount) {
                                counterMismatches.incrementAndGet();
                                error = "candidate count mismatch: expected " + expectedCount
                                        + ", got " + outcome.result().size();
                            }
                        }
                        Status status;
                        if (error != null) {
                            status = Status.ERROR;
                        } else if (requestEnd - windowStart > windowNanos) {
                            status = Status.OVER_WINDOW;
                        } else {
                            status = Status.COMPLETED;
                        }
                        samples.add(new RequestSample(worker,
                                Thread.currentThread().threadId(),
                                requestStart - windowStart,
                                requestEnd - windowStart,
                                requestEnd - requestStart, status, error));
                    }
                } catch (Throwable threadFailure) {
                    failure.compareAndSet(null, threadFailure);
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
            throw new IllegalStateException("Measurement failed", failure.get());
        }
        List<RequestSample> ordered = new ArrayList<>(samples);
        ordered.sort(Comparator.comparingLong(RequestSample::startOffsetNanos));
        Accounting accounting = Task008BenchmarkModel.accounting(ordered, windowNanos);
        return new Measurement(windowNanos, accounting, ordered, counterMismatches.get());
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
                        Map.of("215,214", counterMap(counters.snapshot())));
            };
        }
        return () -> {
            SearchRun run = orchestrators.joint().run(orchestrators.request(),
                    orchestrators.parameters(), strategy);
            return new RunOutcome(run.candidates(), counters(run));
        };
    }

    private static Map<String, Object> counters(SearchRun run) {
        Map<String, Object> result = new LinkedHashMap<>();
        run.counters().forEach((topology, snapshot) ->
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

    private static Guard verifyEquivalence(Snapshot snapshot) throws Exception {
        List<String> checks = new ArrayList<>();
        Orchestrators orchestrators = new Orchestrators(snapshot);
        Map<Mode, RunOutcome> seaRail = new LinkedHashMap<>();
        Map<Mode, RunOutcome> joint = new LinkedHashMap<>();
        for (Mode mode : Mode.values()) {
            SearchStrategy strategy = SearchStrategy.valueOf(mode.name());
            seaRail.put(mode, runner(orchestrators, Scenario.SEA_RAIL, mode).run());
            joint.put(mode, runner(orchestrators, Scenario.JOINT, mode).run());
        }
        for (Scenario scenario : Scenario.values()) {
            Map<Mode, RunOutcome> results = scenario == Scenario.SEA_RAIL ? seaRail : joint;
            if (!results.get(Mode.ACTIVE).result().equals(results.get(Mode.ACTIVE_INLINE).result())) {
                throw new IllegalStateException(scenario + " ACTIVE and ACTIVE_INLINE differ");
            }
            if (!results.get(Mode.ACTIVE).result().equals(results.get(Mode.SEQUENTIAL).result())) {
                throw new IllegalStateException(scenario + " ACTIVE and SEQUENTIAL differ");
            }
            if (!results.get(Mode.ACTIVE).counters()
                    .equals(results.get(Mode.ACTIVE_INLINE).counters())) {
                throw new IllegalStateException(scenario
                        + " ACTIVE and ACTIVE_INLINE counters differ");
            }
            checks.add(scenario.key() + ": three modes have the same full multiset; "
                    + "ACTIVE and ACTIVE_INLINE counters are equal");
        }
        if (!orchestrators.joint().search(orchestrators.request(), orchestrators.parameters())
                .equals(joint.get(Mode.ACTIVE).result())) {
            throw new IllegalStateException("Standard entry differs from ACTIVE");
        }
        checks.add("standard entry equals ACTIVE");

        List<RouteCandidate> jointActive = castCandidates(joint.get(Mode.ACTIVE).result());
        Map<List<Integer>, Long> topology = jointActive.stream()
                .collect(Collectors.groupingBy(RouteCandidate::deliveryTypes,
                        LinkedHashMap::new, Collectors.counting()));
        if (!topology.equals(Map.of(
                List.of(952), 10L,
                List.of(519), 2L,
                List.of(215, 214), 139L,
                List.of(995, 214), 121L,
                List.of(215, 1222), 58L))) {
            throw new IllegalStateException("Joint topology split differs: " + topology);
        }
        if (jointActive.size() != 330
                || castCandidates(seaRail.get(Mode.ACTIVE).result()).size() != 139) {
            throw new IllegalStateException("Controlled candidate counts differ");
        }
        checks.add("joint 330 and Sea -> Rail 139 candidates");

        JsonNode manifest = JSON.readTree(MANIFEST.toFile());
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
        if (publicObjects.size() != 253 || publicKeys.size() != 253
                || publicKeys.values().stream().anyMatch(count -> count != 1)) {
            throw new IllegalStateException("Public slice keys differ");
        }
        long details = publicObjects.stream()
                .mapToLong(object -> object.path("detail").size()).sum();
        if (details != 735) {
            throw new IllegalStateException("Public detail count differs: " + details);
        }
        Map<String, Long> candidateKeys = jointActive.stream()
                .map(RouteCandidate::key)
                .collect(Collectors.groupingBy(key -> key, LinkedHashMap::new,
                        Collectors.counting()));
        for (String key : publicKeys.keySet()) {
            if (!candidateKeys.containsKey(key)) {
                throw new IllegalStateException("Missing public key " + key);
            }
        }
        checks.add("253 public keys and 735 details are present once");
        Map<String, Object> activeCounters = joint.get(Mode.ACTIVE).counters();
        for (String key : List.of("215,214", "995,214", "215,1222")) {
            Map<?, ?> counters = (Map<?, ?>) activeCounters.get(key);
            long attempts = ((Number) counters.get("mergeAttempts")).longValue();
            long candidates = ((Number) counters.get("candidates")).longValue();
            long rejections = ((Number) counters.get("mergeRejections")).longValue();
            if (attempts != candidates + rejections) {
                throw new IllegalStateException("Merge sum differs for " + key);
            }
        }
        for (String key : List.of("952", "519")) {
            Map<?, ?> counters = (Map<?, ?>) activeCounters.get(key);
            if (((Number) counters.get("mergeAttempts")).longValue() != 0
                    || ((Number) counters.get("mergeRejections")).longValue() != 0) {
                throw new IllegalStateException("Single topology has Merge work " + key);
            }
        }
        checks.add("composite Merge sums hold and 952/519 have zero Merge");

        for (Scenario scenario : Scenario.values()) {
            Runner runner = runner(orchestrators, scenario, Mode.ACTIVE);
            RunOutcome serial = runner.run();
            try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
                List<Future<RunOutcome>> futures = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    futures.add(executor.submit(runner::run));
                }
                for (Future<RunOutcome> future : futures) {
                    RunOutcome concurrent = future.get();
                    if (!serial.result().equals(concurrent.result())
                            || !serial.counters().equals(concurrent.counters())) {
                        throw new IllegalStateException(scenario
                                + " concurrent result or counters differ");
                    }
                }
            }
            checks.add(scenario.key() + ": four concurrent requests keep result and counters");
        }

        Map<String, Map<String, Object>> counters = new LinkedHashMap<>();
        for (Scenario scenario : Scenario.values()) {
            Map<Mode, RunOutcome> results = scenario == Scenario.SEA_RAIL ? seaRail : joint;
            for (Mode mode : Mode.values()) {
                counters.put(scenario.key() + ":" + mode, results.get(mode).counters());
            }
        }
        return new Guard(true, List.copyOf(checks), counters,
                Map.of(Scenario.SEA_RAIL, 139L, Scenario.JOINT, 330L));
    }

    @SuppressWarnings("unchecked")
    private static List<RouteCandidate> castCandidates(List<?> candidates) {
        return (List<RouteCandidate>) candidates;
    }

    private static Snapshot loadSnapshot() throws IOException {
        JsonNode manifest = JSON.readTree(MANIFEST.toFile());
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
            String actual = Task004Csv.sha256(path);
            if (!sha256.equals(actual)) {
                throw new IllegalStateException("SHA-256 mismatch " + path);
            }
            RateSet set = RateCsvLoader.load(path, sha256, missing);
            if (set.rates().size() != source.path("rows").asInt()) {
                throw new IllegalStateException("Row count mismatch " + path);
            }
            sources.put(source.path("key").asText(), set);
            rows.put(source.path("key").asText(), (long) set.rates().size());
        }
        for (String reference : List.of("savedRequest", "expectedTree", "expectedJson")) {
            JsonNode node = manifest.path(reference);
            Path path = Path.of(node.path("path").asText());
            if (!node.path("sha256").asText().equals(Task004Csv.sha256(path))) {
                throw new IllegalStateException("SHA-256 mismatch " + path);
            }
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
            HeapSample before, HeapSample after, GcSnapshot gcBefore, GcSnapshot gcAfter) {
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
        report.put("gcCount", gcAfter.count() - gcBefore.count());
        report.put("gcTimeMillis", gcAfter.timeMillis() - gcBefore.timeMillis());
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

    private static void writeSummary(Path output, Profile profile,
            List<Map<String, Object>> attempts, List<Map<String, Object>> diagnostics)
            throws IOException {
        Map<String, List<Map<String, Object>>> finalAttempts = new LinkedHashMap<>();
        for (Map<String, Object> attempt : attempts) {
            finalAttempts.computeIfAbsent((String) attempt.get("group"),
                    key -> new ArrayList<>()).add(attempt);
        }
        List<Map<String, Object>> configurations = new ArrayList<>();
        List<Map<String, Object>> excluded = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> group : finalAttempts.entrySet()) {
            Map<String, Object> attempt = group.getValue().get(group.getValue().size() - 1);
            List<Map<String, Object>> runs = runs(attempt);
            Map<String, Map<String, List<Double>>> metrics = new LinkedHashMap<>();
            Map<String, List<Map<String, Object>>> byMode = new LinkedHashMap<>();
            for (Mode mode : Mode.values()) {
                List<Map<String, Object>> modeRuns = runs.stream()
                        .filter(run -> mode.name().equals(run.get("mode")))
                        .toList();
                byMode.put(mode.name(), modeRuns);
                metrics.put(mode.name(), summaryMetrics(modeRuns));
            }
            Map<String, Object> configuration = new LinkedHashMap<>();
            configuration.put("group", group.getKey());
            configuration.put("windowMillis", attempt.get("windowMillis"));
            Map<String, Object> modeSummary = new LinkedHashMap<>();
            for (Mode mode : Mode.values()) {
                Map<String, Object> summary = new LinkedHashMap<>();
                summary.put("runs", byMode.get(mode.name()).stream()
                        .map(run -> Map.of(
                                "id", run.get("id"),
                                "completed", run.get("completed"),
                                "p50Nanos", run.get("p50Nanos"),
                                "p95Nanos", run.get("p95Nanos"),
                                "p99Nanos", run.get("p99Nanos"),
                                "throughputPerSecond", run.get("throughputPerSecond"),
                                "included", run.get("included")))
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
            configuration.put("comparisons", comparisons(metrics));
            boolean included = byMode.values().stream().flatMap(List::stream)
                    .allMatch(run -> Boolean.TRUE.equals(run.get("included")));
            configuration.put("included", included);
            if (!included) {
                excluded.add(Map.of("group", group.getKey(),
                        "reason", "one or more runs is excluded"));
            }
            configurations.add(configuration);
        }
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("task", "TASK-008");
        summary.put("profile", profile.name());
        summary.put("minSamples", profile.minSamples());
        summary.put("latencyUnit", "nanoseconds");
        summary.put("attempts", attempts);
        summary.put("configurations", configurations);
        summary.put("excluded", excluded);
        summary.put("diagnostics", diagnostics);
        writeJson(output.resolve("summary.json"), summary);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> runs(Map<String, Object> attempt) {
        List<Map<String, Object>> runs = new ArrayList<>();
        for (Object value : (List<Object>) attempt.get("runs")) {
            Map<String, Object> wrapper = (Map<String, Object>) value;
            Object run = wrapper.get("run");
            if (run instanceof Map<?, ?> map && !map.isEmpty()) {
                runs.add((Map<String, Object>) map);
            }
        }
        return runs;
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
        environment.put("jvmArgs", ManagementFactory.getRuntimeMXBean().getInputArguments());
        environment.put("maxHeapBytes", Runtime.getRuntime().maxMemory());
        environment.put("gitSha", gitSha());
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
    }

    private static String gitSha() {
        try {
            Process process = new ProcessBuilder("git", "rev-parse", "HEAD")
                    .redirectErrorStream(true).start();
            String value = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).trim();
            return process.waitFor() == 0 ? value : null;
        } catch (Exception e) {
            return null;
        }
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

    private record HeapSample(long usedBefore, long usedAfter, long max, String procedure) {
    }

    private record GcSnapshot(long count, long timeMillis) {
    }

    private record Snapshot(JsonNode manifest, Map<String, RateSet> sources,
            Map<String, Long> rows, SearchRequest request, SearchParameters parameters,
            MissingColumns missing) {
    }

    private record RunOutcome(List<?> result, Map<String, Object> counters) {
    }

    private record Measurement(long windowNanos, Accounting accounting,
            List<RequestSample> samples, long counterMismatches) {
    }

    private record Guard(boolean passed, List<String> checks,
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
