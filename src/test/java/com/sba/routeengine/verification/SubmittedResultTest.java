package com.sba.routeengine.verification;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JUnit entry point for a reviewer to substitute an actual result file without editing sources
 * or the {@code reference/} materials.
 *
 * <p>Run without arguments — the test uses the manifest's expected file as actual and passes.
 * Run with a system property to compare the reference against an independently produced JSON:
 *
 * <pre>
 * ./gradlew test --tests '*SubmittedResultTest*' -Dverification.actual=/tmp/mutated.json
 * </pre>
 *
 * <p>When the actual file differs, the assertion message lists the first 20 paths and reasons.
 * This test is <b>not</b> a synthetic mutation test — it proves the harness accepts a file
 * chosen externally, exactly the way a reviewer supplies a Java-implementation result.
 */
class SubmittedResultTest {

    private static final String MANIFEST_PROPERTY = "verification.manifest";
    private static final String ACTUAL_PROPERTY = "verification.actual";
    private static final Path DEFAULT_MANIFEST = Path.of(
            "src/test/resources/manifests/TASK-001-first-call.json");

    @Test
    void submittedResultMatchesReference() {
        Path manifest = Path.of(System.getProperty(MANIFEST_PROPERTY, DEFAULT_MANIFEST.toString()));
        Manifest m = ManifestLoader.load(manifest);
        Path actual = Path.of(System.getProperty(ACTUAL_PROPERTY, m.expected().path()));

        List<Difference> differences = Harness.compare(manifest, actual);
        int limit = Math.min(differences.size(), 20);
        String summary = differences.stream()
                .limit(limit)
                .map(d -> d.path() + " : " + d.reason())
                .collect(Collectors.joining("\n  "));
        String suffix = differences.size() > limit ? (" ... and " + (differences.size() - limit) + " more") : "";
        assertTrue(differences.isEmpty(),
                summary.isEmpty() ? "submitted result differs from reference"
                        : "submitted result differs from reference (" + differences.size() + " differences, first " + limit + "):\n  " + summary + suffix);
    }
}
