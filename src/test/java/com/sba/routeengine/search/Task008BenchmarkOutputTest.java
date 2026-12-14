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
        assertTrue(run.path("included").asBoolean());
        assertEquals(8, run.path("load").path("rows").size());
        assertEquals(8, run.path("load").path("sources").size());
        assertTrue(run.path("load").path("durationNanos").asLong() > 0);
        assertTrue(run.path("equivalence").path("passed").asBoolean());
        assertFalse(run.path("equivalence").path("checks").isEmpty());
        assertEquals(139, run.path("equivalence").path("candidateCounts")
                .path("sea-rail").asLong());
        assertEquals(330, run.path("equivalence").path("candidateCounts")
                .path("joint").asLong());
        assertTrue(run.path("completed").asLong() > 0);
        assertEquals(0, run.path("errors").asLong());
        assertTrue(run.path("p50Nanos").asLong() > 0);
        assertTrue(run.path("p99Nanos").asLong() >= run.path("p50Nanos").asLong());
        assertTrue(run.path("throughputPerSecond").asDouble() > 0);
        assertTrue(run.path("counters").has("215,214"));
        assertTrue(run.path("samples").isArray());
        assertFalse(run.path("samples").isEmpty());
        for (JsonNode sample : run.path("samples")) {
            assertNotNull(sample.get("worker"));
            assertNotNull(sample.get("threadId"));
            assertTrue(sample.path("startOffsetNanos").asLong() >= 0);
            assertTrue(sample.path("endOffsetNanos").asLong()
                    >= sample.path("startOffsetNanos").asLong());
            assertTrue(sample.path("durationNanos").asLong() > 0);
            assertTrue(sample.path("status").isTextual());
        }
        assertTrue(Files.isRegularFile(output.resolve("run.json")));
    }
}
