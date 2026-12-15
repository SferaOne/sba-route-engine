package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-008 launch identity: the source tree hash, Git revision and effective runtime limits must be
 * recorded with the series, so an archive cannot point at a revision that does not contain it.
 */
class Task008EnvironmentTest {

    @Test
    void sourceTreeHashIsStableAndCoversTheBenchmarkSources() {
        String first = Task008Environment.sourceTreeSha256();
        String second = Task008Environment.sourceTreeSha256();

        assertEquals(first, second);
        assertTrue(first.matches("[0-9a-f]{64}"), "SHA-256 hex");
        Map<String, String> files = Task008Environment.sourceFiles();
        assertTrue(files.containsKey("build.gradle"));
        assertTrue(files.keySet().stream().anyMatch(path ->
                path.endsWith("Task008Benchmark.java")));
        assertTrue(files.keySet().stream().anyMatch(path ->
                path.endsWith("SearchStrategy.java")));
    }

    @Test
    void revisionRecordsTheHeadDirtyStateAndSourceHash() {
        Map<String, Object> revision = Task008Environment.revision();

        assertTrue(String.valueOf(revision.get("gitHead")).matches("[0-9a-f]{40}"));
        assertTrue(revision.get("workingTreeDirty") instanceof Boolean);
        assertTrue(revision.get("gitStatus") instanceof List<?>);
        assertTrue(String.valueOf(revision.get("sourceTreeSha256")).matches("[0-9a-f]{64}"));
        assertTrue(String.valueOf(revision.get("gitDiffSha256")).matches("[0-9a-f]{64}"));
    }

    @Test
    void limitsRecordTheEffectiveProcessorsHeapAndCgroupValues() {
        Map<String, Object> limits = Task008Environment.limits();

        assertTrue(((Number) limits.get("availableProcessors")).longValue() > 0);
        assertTrue(((Number) limits.get("maxHeapBytes")).longValue() > 0);
        Map<?, ?> cgroup = (Map<?, ?>) limits.get("cgroup");
        assertTrue(cgroup.containsKey("cpu.max"));
        assertTrue(cgroup.containsKey("memory.max"));
        Map<?, ?> status = (Map<?, ?>) limits.get("procStatus");
        assertTrue(status.containsKey("Cpus_allowed_list"));
        assertTrue(status.containsKey("Mems_allowed_list"));
    }
}
