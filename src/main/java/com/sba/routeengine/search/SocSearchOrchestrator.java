package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Search Orchestrator of the TASK-003 SOC slice.
 *
 * <p>It is a separate entry beside the TASK-002 Drop Off search. Rent 996 for the requested base
 * places and equipment is selected first and fixes the whole-route direction; an empty direction
 * stops before any leg is searched. SOC Sea 995 roots are then linked to Rail 214 by the common
 * joint. A pair with no applicable Rent is excluded, one Rent forms a composite result, and several
 * matching rents raise an explicit ambiguity diagnostic to the caller.
 */
public final class SocSearchOrchestrator {

    private final SeaUnit socSea;
    private final RailUnit rail;
    private final RentUnit rent;

    public SocSearchOrchestrator(SeaUnit socSea, RailUnit rail, RentUnit rent) {
        this.socSea = Objects.requireNonNull(socSea, "socSea");
        this.rail = Objects.requireNonNull(rail, "rail");
        this.rent = Objects.requireNonNull(rent, "rent");
    }

    public List<SocResult> search(SearchRequest request, SearchParameters parameters) {
        List<Rate> directionRents = SearchDiagnostics.timed("rent.direction",
                () -> rent.direction(request));
        if (directionRents.isEmpty()) {
            return List.of();
        }
        long mergeStart = SearchDiagnostics.start();
        try {
            List<SocResult> results = new ArrayList<>();
            for (Rate seaRate : SearchDiagnostics.timed("soc.sea",
                    () -> socSea.roots(Rate.SOC_SEA, request, parameters))) {
                for (Rate railRate : SearchDiagnostics.timed("soc.rail",
                        () -> rail.joint(seaRate, request, parameters))) {
                    SearchCounters.mergeAttempt();
                    List<Rate> rents = SearchDiagnostics.timed("rent.matching",
                            () -> rent.matching(directionRents, seaRate, railRate));
                    if (rents.size() > 1) {
                        Set<Integer> ids = new TreeSet<>();
                        rents.forEach(rate -> ids.add(rate.id()));
                        throw new SocAmbiguityException(seaRate.id(), railRate.id(), ids);
                    }
                    if (rents.size() == 1) {
                        SearchCounters.candidate();
                        results.add(SocResult.of(seaRate, railRate, rents.get(0)));
                    } else {
                        SearchCounters.mergeRejected();
                    }
                }
            }
            results.sort(Comparator.comparing(SocResult::key));
            return List.copyOf(results);
        } finally {
            SearchDiagnostics.recordSince("soc.merge", mergeStart);
        }
    }
}
