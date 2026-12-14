package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Joint TASK-004 search of all five topologies on one input.
 *
 * <p>The accepted TASK-002 and TASK-003 orchestrators keep their contracts and are composed
 * unchanged. ALT-01 adds the local 952/519 roots, and ALT-02–04 add Sea 215 → Road 1222
 * continuations. ALT-05 compares the result as a multiset, so the order is only deterministic.
 *
 * <p>TASK-007 keeps the active Meet-in-the-Middle strategy on the standard entry point and adds an
 * internal {@link #run} entry that selects the sequential Sea → Rail strategy and returns the local
 * work counters of every topology. SOC Sea → Rail, Sea → Road, 952 and 519 keep the accepted search.
 */
final class JointSearchOrchestrator {

    private final SearchOrchestrator seaRail;
    private final SocSearchOrchestrator socSeaRail;
    private final SeaUnit sea;
    private final SingleRateUnit singles;
    private final RoadUnit road;

    JointSearchOrchestrator(SearchOrchestrator seaRail, SocSearchOrchestrator socSeaRail,
            SeaUnit sea, SingleRateUnit singles, RoadUnit road) {
        this.seaRail = Objects.requireNonNull(seaRail, "seaRail");
        this.socSeaRail = Objects.requireNonNull(socSeaRail, "socSeaRail");
        this.sea = Objects.requireNonNull(sea, "sea");
        this.singles = Objects.requireNonNull(singles, "singles");
        this.road = Objects.requireNonNull(road, "road");
    }

    List<RouteCandidate> search(SearchRequest request, SearchParameters parameters) {
        return run(request, parameters, SearchStrategy.ACTIVE).candidates();
    }

    SearchRun run(SearchRequest request, SearchParameters parameters, SearchStrategy strategy) {
        Objects.requireNonNull(strategy, "strategy");
        List<RouteCandidate> candidates = new ArrayList<>();
        Map<List<Integer>, SearchCounters.Snapshot> counters = new LinkedHashMap<>();

        SearchCounters directCounters = new SearchCounters();
        try (SearchCounters.Scope ignored = SearchCounters.use(directCounters)) {
            for (Rate rate : SearchDiagnostics.timed("952",
                    () -> singles.roots(Rate.DIRECT, request, parameters))) {
                candidates.add(RouteCandidate.single(rate));
                SearchCounters.candidate();
            }
        }
        counters.put(List.of(Rate.DIRECT), directCounters.snapshot());

        SearchCounters endToEndCounters = new SearchCounters();
        try (SearchCounters.Scope ignored = SearchCounters.use(endToEndCounters)) {
            for (Rate rate : SearchDiagnostics.timed("519",
                    () -> singles.roots(Rate.END_TO_END, request, parameters))) {
                candidates.add(RouteCandidate.single(rate));
                SearchCounters.candidate();
            }
        }
        counters.put(List.of(Rate.END_TO_END), endToEndCounters.snapshot());

        SearchCounters seaRailCounters = new SearchCounters();
        try (SearchCounters.Scope ignored = SearchCounters.use(seaRailCounters)) {
            for (Candidate candidate : SearchDiagnostics.timed("sea-rail",
                    () -> seaRail.search(request, parameters, strategy))) {
                candidates.add(RouteCandidate.seaRail(candidate));
            }
        }
        counters.put(List.of(Rate.SEA, Rate.RAIL), seaRailCounters.snapshot());

        SearchCounters socCounters = new SearchCounters();
        try (SearchCounters.Scope ignored = SearchCounters.use(socCounters)) {
            for (SocResult result : SearchDiagnostics.timed("soc",
                    () -> socSeaRail.search(request, parameters))) {
                candidates.add(RouteCandidate.soc(result));
            }
        }
        counters.put(List.of(Rate.SOC_SEA, Rate.RAIL), socCounters.snapshot());

        SearchCounters roadCounters = new SearchCounters();
        try (SearchCounters.Scope ignored = SearchCounters.use(roadCounters)) {
            List<RouteCandidate> roadCandidates = SearchDiagnostics.timed("road", () -> {
                List<RouteCandidate> result = new ArrayList<>();
                for (Rate seaRate : SearchDiagnostics.timed("road.sea",
                        () -> sea.roots(request, parameters))) {
                    for (RoadConnection connection : SearchDiagnostics.timed("road.connections",
                            () -> road.connections(seaRate, request, parameters))) {
                        result.add(RouteCandidate.seaRoad(seaRate, connection));
                    }
                }
                return result;
            });
            candidates.addAll(roadCandidates);
        }
        counters.put(List.of(Rate.SEA, Rate.ROAD), roadCounters.snapshot());

        candidates.sort(Comparator.comparing(RouteCandidate::key));
        return new SearchRun(candidates, counters);
    }
}
