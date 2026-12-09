package com.sba.routeengine.search;

import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

/**
 * Explicit TASK-003 diagnostic: more than one Rent applies to the same Sea/Rail pair.
 *
 * <p>The message names the pair legs and every matching Rent ID so the caller can trace the
 * ambiguity. This is the proposed first-slice boundary, not a claim about the SQL choice.
 */
public class SocAmbiguityException extends RuntimeException {

    private final int seaId;
    private final int railId;
    private final List<Integer> rentIds;

    public SocAmbiguityException(int seaId, int railId, Collection<Integer> rentIds) {
        super("Ambiguous SOC pair sea=" + seaId + ", rail=" + railId
                + "; matching Rent IDs " + new TreeSet<>(rentIds));
        this.seaId = seaId;
        this.railId = railId;
        this.rentIds = List.copyOf(new TreeSet<>(rentIds));
    }

    public int seaId() {
        return seaId;
    }

    public int railId() {
        return railId;
    }

    public List<Integer> rentIds() {
        return rentIds;
    }
}
