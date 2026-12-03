package com.sba.routeengine.verification;

/**
 * A single difference found by {@link Comparator}.
 *
 * @param path   JSON path to the differing value, including array indices and field names
 * @param reason human-readable reason for the mismatch
 */
record Difference(String path, String reason) {
}