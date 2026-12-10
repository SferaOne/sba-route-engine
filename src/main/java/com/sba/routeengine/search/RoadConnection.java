package com.sba.routeengine.search;

import java.util.Objects;
import java.util.Set;

/**
 * TASK-004 Sea 215 → Road 1222 continuation with the Drop Off operations admitted for the pair.
 *
 * <p>ALT-04: the operation does not change the pair identity or interval; one pair carries every
 * admissible Drop Off ID and the operation place is the Road origin.
 */
public record RoadConnection(Rate road, Set<Integer> dropOffIds) {

    public RoadConnection {
        Objects.requireNonNull(road, "road");
        Objects.requireNonNull(dropOffIds, "dropOffIds");
        if (dropOffIds.isEmpty()) {
            throw new IllegalArgumentException("A Road connection requires at least one Drop Off ID");
        }
        dropOffIds = Set.copyOf(dropOffIds);
    }
}
