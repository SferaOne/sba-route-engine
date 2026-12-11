package com.sba.routeengine.search;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * TASK-007 result of one strategy: the full candidate list and the counters of every topology.
 *
 * <p>The counters are returned separately and never take part in filtering.
 */
record SearchRun(
        List<RouteCandidate> candidates,
        Map<List<Integer>, SearchCounters.Snapshot> counters) {

    SearchRun {
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(counters, "counters");
        candidates = List.copyOf(candidates);
        counters = Collections.unmodifiableMap(new LinkedHashMap<>(counters));
    }

    SearchCounters.Snapshot counters(List<Integer> topology) {
        SearchCounters.Snapshot counters = this.counters.get(topology);
        if (counters == null) {
            throw new IllegalArgumentException("Unknown topology " + topology);
        }
        return counters;
    }
}
