package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Search Orchestrator of the TASK-002 slice.
 *
 * <p>It owns only the order of the two branches and the final composition. Correlated fields stay
 * attached to the Sea row while a Rail row and then the Drop Off set are checked. Branch failures
 * are not caught: the exception reaches the caller unchanged.
 */
public final class SearchOrchestrator {

    private final SeaUnit sea;
    private final RailUnit rail;
    private final DropOffUnit dropOff;

    public SearchOrchestrator(SeaUnit sea, RailUnit rail, DropOffUnit dropOff) {
        this.sea = Objects.requireNonNull(sea, "sea");
        this.rail = Objects.requireNonNull(rail, "rail");
        this.dropOff = Objects.requireNonNull(dropOff, "dropOff");
    }

    public List<Candidate> search(SearchRequest request, SearchParameters parameters) {
        List<Candidate> candidates = new ArrayList<>();
        for (Rate seaRate : sea.roots(request, parameters)) {
            for (Rate railRate : rail.connections(seaRate, parameters)) {
                if (railRate.placeTo() != request.placeTo()) {
                    continue;
                }
                Set<Integer> dropOffIds = dropOff.matching(seaRate, railRate, parameters);
                if (dropOffIds.isEmpty()) {
                    continue;
                }
                candidates.add(Candidate.of(seaRate, railRate, dropOffIds));
            }
        }
        candidates.sort(Comparator.comparing(Candidate::key));
        return List.copyOf(candidates);
    }
}
