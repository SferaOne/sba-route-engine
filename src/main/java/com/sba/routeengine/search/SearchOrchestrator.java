package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Search Orchestrator of the TASK-002 slice.
 *
 * <p>It runs the Sea branch from the requested origin and the Drop Off branch from the requested
 * destination independently, then binds them through Rail. Correlated fields stay attached to the
 * Sea row while a Rail row and the Drop Off set are checked, and Drop Off operation dates are
 * applied only after the pair end is known. Branch failures are not caught: the exception reaches
 * the caller unchanged.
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
        List<Rate> seaRoots = sea.roots(request, parameters);
        List<Rate> destinationOperations = dropOff.atDestination(request, parameters);

        List<Candidate> candidates = new ArrayList<>();
        for (Rate seaRate : seaRoots) {
            List<Rate> compatible = dropOff.compatibleWith(seaRate, destinationOperations);
            Set<Integer> allowedPlaceAcross = compatible.stream()
                    .map(Rate::placeAcross)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toUnmodifiableSet());
            if (allowedPlaceAcross.isEmpty()) {
                continue;
            }
            for (Rate railRate : rail.connections(seaRate, request, allowedPlaceAcross, parameters)) {
                Set<Integer> dropOffIds = dropOff.matching(seaRate, railRate, compatible);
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
