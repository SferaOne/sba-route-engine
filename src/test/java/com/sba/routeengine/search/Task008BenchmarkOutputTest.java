package com.sba.routeengine.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-008 end-to-end check of one measured process in the smoke profile.
 *
 * <p>The benchmark runs in a child JVM, so its snapshot is not retained beside the static reference
 * data of the other suites. The check covers process launch, the equivalence guard, raw offsets and
 * the counter block. The full matrix is a separate {@code task008Benchmark} command.
 */
class Task008BenchmarkOutputTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void writesOneReproducibleMeasuredJournal(@TempDir Path output) throws Exception {
        Path log = output.resolve("process.log");
        List<String> command = new ArrayList<>();
        command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
        command.add("-XX:+UseG1GC");
        command.add("-Xms1g");
        command.add("-Xmx1g");
        command.add("-cp");
        command.add(System.getProperty("java.class.path"));
        command.add(Task008Benchmark.class.getName());
        command.addAll(List.of(
                "--single", "--profile=smoke", "--scenario=sea-rail", "--mode=ACTIVE",
                "--concurrency=1", "--repeat=1", "--order=0", "--warmup=0", "--window=600",
                "--output=" + output));
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();
        assertTrue(process.waitFor(180, TimeUnit.SECONDS), "benchmark process timed out");
        assertEquals(0, process.exitValue(), () -> {
            try {
                return Files.readString(log, StandardCharsets.UTF_8);
            } catch (Exception e) {
                return e.toString();
            }
        });

        JsonNode run = JSON.readTree(output.resolve("run.json").toFile());
        assertEquals("TASK-008", run.path("task").asText());
        assertEquals("sea-rail", run.path("scenario").asText());
        assertEquals("ACTIVE", run.path("mode").asText());
        assertEquals(8, run.path("load").path("rows").size());
        assertEquals(8, run.path("load").path("sources").size());
        assertTrue(run.path("load").path("durationNanos").asLong() > 0);
        assertTrue(run.path("equivalence").path("passed").asBoolean());
        assertFalse(run.path("equivalence").path("checks").isEmpty());
        assertTrue(run.path("equivalence").path("checks").toString()
                        .contains("TASK-006 SQL structure and presentation"),
                () -> "structural check missing: " + run.path("equivalence").path("checks"));
        assertEquals(139, run.path("equivalence").path("candidateCounts")
                .path("sea-rail").asLong());
        assertEquals(330, run.path("equivalence").path("candidateCounts")
                .path("joint").asLong());
        assertTrue(run.path("counters").has("215,214"));
        assertTrue(run.path("samples").isArray());

        List<Task008BenchmarkModel.RequestSample> samples = new ArrayList<>();
        for (JsonNode sample : run.path("samples")) {
            assertNotNull(sample.get("worker"));
            assertNotNull(sample.get("threadId"));
            long start = sample.path("startOffsetNanos").asLong();
            long end = sample.path("endOffsetNanos").asLong();
            long duration = sample.path("durationNanos").asLong();
            assertTrue(start >= 0);
            assertTrue(end >= start);
            assertTrue(duration > 0);
            assertTrue(sample.path("status").isTextual());
            samples.add(new Task008BenchmarkModel.RequestSample(
                    sample.path("worker").asInt(),
                    sample.path("threadId").asLong(),
                    start, end, duration,
                    Task008BenchmarkModel.Status.valueOf(sample.path("status").asText()),
                    sample.hasNonNull("error") ? sample.path("error").asText() : null));
        }

        long completed = run.path("completed").asLong();
        long errors = run.path("errors").asLong();
        assertEquals(0, errors);
        assertEquals(completed >= Task008BenchmarkModel.Profile.smoke().minSamples(),
                run.path("included").asBoolean());
        if (!run.path("included").asBoolean()) {
            assertTrue(run.path("exclusionReasons").toString()
                    .contains("sample below " + Task008BenchmarkModel.Profile.smoke().minSamples()));
        }

        Task008BenchmarkModel.Accounting accounting = Task008BenchmarkModel.accounting(
                samples, run.path("windowNanos").asLong());
        assertEquals(accounting.completed(), completed);
        assertEquals(accounting.overWindow(), run.path("overWindow").asLong());
        assertEquals(accounting.errors(), errors);
        assertEquals(accounting.p50Nanos(), run.path("p50Nanos").asLong());
        assertEquals(accounting.p95Nanos(), run.path("p95Nanos").asLong());
        assertEquals(accounting.p99Nanos(), run.path("p99Nanos").asLong());
        assertEquals(accounting.throughputPerSecond(),
                run.path("throughputPerSecond").asDouble(), 1e-9);
        assertTrue(Files.isRegularFile(output.resolve("run.json")));
    }
}
