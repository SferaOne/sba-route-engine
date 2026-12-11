package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-007 isolated checks of the sequential Sea → Rail strategy and its counters.
 *
 * <p>The fixtures are deliberately smaller than the reference snapshot: each test fixes one
 * sequential rule or one counter expectation, so a failure names the rule instead of an aggregate.
 */
class Task007SequentialStrategyTest {

    private static final SearchParameters PARAMETERS =
            SearchFixture.parameters(LocalDate.of(2024, 4, 5));
    private static final SearchRequest REQUEST = new SearchRequest(2, null, 72, 8);

    @Test
    void sequentialReturnsSameCandidateAsActiveForOnePair() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).build()),
                List.of(SearchFixture.dropOff(300).build()));

        List<RouteCandidate> active = joint.search(REQUEST, PARAMETERS);
        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);

        assertEquals(active, sequential.candidates());
        assertEquals(1, sequential.candidates().size());
        RouteCandidate candidate = sequential.candidates().get(0);
        assertEquals(List.of(215, 214), candidate.deliveryTypes());
        assertEquals(List.of(1, 200), candidate.rateIds());
        assertEquals(Set.of(300), candidate.operationIds());
        assertEquals(Candidate.keyFor(1, 200), candidate.key());
    }

    @Test
    void keepsEveryAdmissibleOperationOfOnePair() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).build()),
                List.of(SearchFixture.dropOff(300).build(),
                        SearchFixture.dropOff(301).build()));

        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);

        assertEquals(1, sequential.candidates().size());
        assertEquals(Set.of(300, 301), sequential.candidates().get(0).operationIds());
    }

    @Test
    void excludesPairWithoutDropOff() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).build()),
                List.of());

        SearchRun active = joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE);
        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);

        assertTrue(active.candidates().isEmpty());
        assertTrue(sequential.candidates().isEmpty());
        assertEquals(new SearchCounters.Snapshot(1, 1, 0, 0, 0, 0, 0, 0, 0),
                active.counters(List.of(215, 214)));
        assertEquals(new SearchCounters.Snapshot(1, 1, 1, 1, 0, 0, 1, 1, 0),
                sequential.counters(List.of(215, 214)));
    }

    @Test
    void keepsCorrelationBetweenEachSeaAndItsRail() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).ext(2, 7).parties(111, 111).build(),
                        SearchFixture.sea(2).ext(2, 8).parties(222, 222).build()),
                List.of(SearchFixture.rail(200).ext(7, 194).parties(111, 111).build(),
                        SearchFixture.rail(201).ext(8, 194).parties(222, 222).build()),
                List.of(SearchFixture.dropOff(300).parties(111, 111).build(),
                        SearchFixture.dropOff(301).parties(222, 222).build()));

        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);

        assertEquals(Set.of("1,200", "2,201"), sequential.candidates().stream()
                .map(candidate -> candidate.rateIds().get(0) + "," + candidate.rateIds().get(1))
                .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void appliesInclusiveOperationPeriodAroundPairEnd() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1)
                        .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 20)).build()),
                List.of(SearchFixture.rail(200)
                        .dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 4, 30)).build()),
                List.of(SearchFixture.dropOff(300)
                                .dates(LocalDate.of(2024, 4, 20), LocalDate.of(2024, 4, 30)).build(),
                        SearchFixture.dropOff(301)
                                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 19)).build(),
                        SearchFixture.dropOff(302)
                                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 20)).build()));

        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);

        assertEquals(1, sequential.candidates().size());
        assertEquals(Set.of(300, 302), sequential.candidates().get(0).operationIds());
    }

    @Test
    void requiresDropOffPlaceAcrossToMatchTheRail() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).placeAcross(215).build()),
                List.of(SearchFixture.dropOff(300).placeAcross(214).build()));

        assertTrue(joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE).candidates().isEmpty());
        assertTrue(joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL).candidates().isEmpty());
    }

    @Test
    void countsTheAgreedSmallScenarioForBothStrategies() {
        SearchRun active = smallScenario(SearchStrategy.ACTIVE);
        SearchRun sequential = smallScenario(SearchStrategy.SEQUENTIAL);

        // AC-004: active filters the third Rail by place_across; sequential tries all three pairs.
        assertEquals(new SearchCounters.Snapshot(1, 1, 3, 2, 12, 8, 2, 1, 1),
                active.counters(List.of(215, 214)), "active counters");
        assertEquals(new SearchCounters.Snapshot(1, 1, 3, 3, 12, 5, 3, 2, 1),
                sequential.counters(List.of(215, 214)), "sequential counters");

        assertEquals(1, active.candidates().size());
        assertEquals(1, sequential.candidates().size());
        assertEquals(Set.of(300, 301), active.candidates().get(0).operationIds());
        assertEquals(Set.of(300, 301), sequential.candidates().get(0).operationIds());

        for (List<Integer> topology : List.of(List.of(952), List.of(519),
                List.of(995, 214))) {
            assertEquals(new SearchCounters.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0),
                    active.counters(topology), "active " + topology);
            assertEquals(new SearchCounters.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0),
                    sequential.counters(topology), "sequential " + topology);
        }
        // The Road topology still searches the Sea roots before it finds no continuation.
        assertEquals(new SearchCounters.Snapshot(1, 1, 0, 0, 0, 0, 0, 0, 0),
                active.counters(List.of(215, 1222)), "active Sea -> Road");
        assertEquals(new SearchCounters.Snapshot(1, 1, 0, 0, 0, 0, 0, 0, 0),
                sequential.counters(List.of(215, 1222)), "sequential Sea -> Road");
    }

    @Test
    void countsSingleCandidatesAndKeepsTheirMergeCountersZero() {
        Rate direct = SearchFixture.rate(500, Rate.DIRECT, 2, 72).build();
        Rate endToEnd = SearchFixture.rate(501, Rate.END_TO_END, 2, 72).build();
        RateSet empty = RateSet.of(List.of());
        DropOffUnit dropOff = new DropOffUnit(empty);
        SingleRateUnit singles = new SingleRateUnit(RateSet.of(List.of(direct, endToEnd)));
        JointSearchOrchestrator joint = new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(empty), new RailUnit(empty), dropOff),
                new SocSearchOrchestrator(new SeaUnit(empty), new RailUnit(empty),
                        new RentUnit(empty)),
                new SeaUnit(empty), singles, new RoadUnit(empty, dropOff));

        for (SearchStrategy strategy : SearchStrategy.values()) {
            SearchRun run = joint.run(REQUEST, PARAMETERS, strategy);

            assertEquals(2, run.candidates().size(), "single candidates of " + strategy);
            // Both single types share the origin bucket, so each call examines both rows.
            assertEquals(new SearchCounters.Snapshot(2, 1, 0, 0, 0, 0, 0, 0, 1),
                    run.counters(List.of(Rate.DIRECT)), "direct " + strategy);
            assertEquals(new SearchCounters.Snapshot(2, 1, 0, 0, 0, 0, 0, 0, 1),
                    run.counters(List.of(Rate.END_TO_END)), "end-to-end " + strategy);
            assertEquals(0, run.counters(List.of(Rate.DIRECT)).mergeAttempts(),
                    "direct merge attempts");
            assertEquals(0, run.counters(List.of(Rate.DIRECT)).mergeRejections(),
                    "direct merge rejections");
        }
    }

    @Test
    void countsSocDirectionAndPairSelection() {
        SocSearchOrchestrator soc = new SocSearchOrchestrator(
                new SeaUnit(RateSet.of(List.of(SearchFixture.socSea(10).build()))),
                new RailUnit(RateSet.of(List.of(SearchFixture.rail(200).build()))),
                new RentUnit(RateSet.of(List.of(SearchFixture.rent(900).build(),
                        SearchFixture.rent(901).unit(9).build()))));

        SearchCounters counters = new SearchCounters();
        List<SocResult> results;
        try (SearchCounters.Scope ignored = SearchCounters.use(counters)) {
            results = soc.search(REQUEST, PARAMETERS);
        }

        assertEquals(1, results.size());
        assertEquals(new SearchCounters.Snapshot(1, 1, 1, 1, 3, 2, 1, 0, 1),
                counters.snapshot());
    }

    @Test
    void keepsSkippedStagesAtZero() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).build()),
                List.of(SearchFixture.dropOff(300).build()));
        JointSearchOrchestrator withoutRoots = joint(
                List.of(),
                List.of(SearchFixture.rail(200).build()),
                List.of(SearchFixture.dropOff(300).build()));

        SearchRun sequentialWithoutRoots = withoutRoots.run(
                REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);
        assertEquals(new SearchCounters.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0),
                sequentialWithoutRoots.counters(List.of(215, 214)));

        // SOC is skipped before any leg when the Rent direction is empty.
        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);
        assertEquals(new SearchCounters.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0),
                sequential.counters(List.of(995, 214)));
    }

    private static SearchRun smallScenario(SearchStrategy strategy) {
        Rate sea = SearchFixture.sea(1).build();
        Rate first = SearchFixture.rail(200).placeAcross(214).build();
        Rate second = SearchFixture.rail(201).placeAcross(215).build();
        Rate third = SearchFixture.rail(202).placeAcross(216).build();
        Rate validFirst = SearchFixture.dropOff(300)
                .placeAcross(214).build();
        Rate validSecond = SearchFixture.dropOff(301)
                .placeAcross(214).build();
        Rate expired = SearchFixture.dropOff(302)
                .placeAcross(215)
                .dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 3, 31))
                .build();
        return joint(List.of(sea), List.of(first, second, third),
                List.of(validFirst, validSecond, expired))
                .run(REQUEST, PARAMETERS, strategy);
    }

    private static JointSearchOrchestrator joint(List<Rate> sea, List<Rate> rail,
            List<Rate> dropOff) {
        RateSet empty = RateSet.of(List.of());
        DropOffUnit dropOffUnit = new DropOffUnit(RateSet.of(dropOff));
        return new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(RateSet.of(sea)),
                        new RailUnit(RateSet.of(rail)), dropOffUnit),
                new SocSearchOrchestrator(new SeaUnit(empty), new RailUnit(empty),
                        new RentUnit(empty)),
                new SeaUnit(RateSet.of(sea)),
                new SingleRateUnit(empty),
                new RoadUnit(empty, dropOffUnit));
    }

}
