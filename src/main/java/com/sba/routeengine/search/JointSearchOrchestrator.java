package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Joint TASK-004 search of all five topologies on one input.
 *
 * <p>The accepted TASK-002 and TASK-003 orchestrators keep their contracts and are composed
 * unchanged. ALT-01 adds the local 952/519 roots, and ALT-02–04 add Sea 215 → Road 1222
 * continuations. ALT-05 compares the result as a multiset, so the order is only deterministic.
 */
public final class JointSearchOrchestrator {

    private final SearchOrchestrator seaRail;
    private final SocSearchOrchestrator socSeaRail;
    private final SeaUnit sea;
    private final SingleRateUnit singles;
    private final RoadUnit road;

    public JointSearchOrchestrator(SearchOrchestrator seaRail, SocSearchOrchestrator socSeaRail,
            SeaUnit sea, SingleRateUnit singles, RoadUnit road) {
        this.seaRail = Objects.requireNonNull(seaRail, "seaRail");
        this.socSeaRail = Objects.requireNonNull(socSeaRail, "socSeaRail");
        this.sea = Objects.requireNonNull(sea, "sea");
        this.singles = Objects.requireNonNull(singles, "singles");
        this.road = Objects.requireNonNull(road, "road");
    }

    public List<RouteCandidate> search(SearchRequest request, SearchParameters parameters) {
        List<RouteCandidate> candidates = new ArrayList<>();
        for (Rate rate : singles.roots(Rate.DIRECT, request, parameters)) {
            candidates.add(RouteCandidate.single(rate));
        }
        for (Rate rate : singles.roots(Rate.END_TO_END, request, parameters)) {
            candidates.add(RouteCandidate.single(rate));
        }
        for (Candidate candidate : seaRail.search(request, parameters)) {
            candidates.add(RouteCandidate.seaRail(candidate));
        }
        for (SocResult result : socSeaRail.search(request, parameters)) {
            candidates.add(RouteCandidate.soc(result));
        }
        for (Rate seaRate : sea.roots(request, parameters)) {
            for (RoadConnection connection : road.connections(seaRate, request, parameters)) {
                candidates.add(RouteCandidate.seaRoad(seaRate, connection));
            }
        }
        candidates.sort(Comparator.comparing(RouteCandidate::key));
        return List.copyOf(candidates);
    }
}
