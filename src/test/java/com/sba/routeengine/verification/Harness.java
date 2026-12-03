package com.sba.routeengine.verification;

import java.nio.file.Path;
import java.util.List;

/**
 * Entry point of the verification harness: compares the reference SQL result of a scenario with an
 * actual result JSON supplied through a separate path.
 *
 * <p>The reference side is loaded through the manifest, so its SHA-256, counts and shape are all
 * verified. The actual side goes through the same shape validation but is read from a path chosen
 * by the caller, so a reviewer can substitute a changed file without editing sources or touching
 * {@code reference/}.
 */
final class Harness {

    private Harness() {
    }

    static List<Difference> compare(Path manifestPath, Path actualPath) {
        var expected = ReferencePairLoader.load(manifestPath).expected();
        var actual = ReferencePairLoader.readResult(actualPath);
        return Comparator.compare(expected, actual);
    }
}
