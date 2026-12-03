package com.sba.routeengine.verification;

import java.util.List;

/**
 * Parsed scenario manifest for a saved SQL reference pair.
 *
 * @param scenario       unique scenario id
 * @param vLang          language argument stored in the scenario metadata
 * @param sqlCall        the SQL call that produced the reference
 * @param request        request file reference (path + sha256)
 * @param expected       expected result file reference (path + sha256)
 * @param inputs         other SQL materials the scenario depends on, with their provenance
 * @param source         provenance and boundaries of the reference
 * @param expectedCounts expected object / key / detail counts
 */
record Manifest(
        String scenario,
        int vLang,
        String sqlCall,
        FileRef request,
        FileRef expected,
        List<Input> inputs,
        Source source,
        ExpectedCounts expectedCounts) {

    /** A file path with its expected SHA-256. */
    record FileRef(String path, String sha256) {
    }

    /** An input material of the scenario: the path, its SHA-256 and what it is. */
    record Input(String path, String sha256, String role) {
    }

    /** Provenance and boundaries of the reference snapshot. */
    record Source(String origin, String boundaries, String openQuestions) {
    }

    /** Expected counts used to validate the loaded pair. */
    record ExpectedCounts(int objects, int uniqueKeyOrig, int detailRows) {
    }
}
