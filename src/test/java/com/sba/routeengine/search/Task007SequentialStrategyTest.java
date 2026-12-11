package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    @Test
    void standardEntryHonorsOverriddenCommonRailJoint() {
        Rate sea = SearchFixture.sea(29).build();
        Rate rail = SearchFixture.rail(245).build();
        Rate operation = SearchFixture.dropOff(381).build();

        RailUnit emptyOverride = new RailUnit(RateSet.of(List.of(rail))) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                return List.of();
            }
        };
        SearchOrchestrator withEmptyOverride = new SearchOrchestrator(
                new SeaUnit(RateSet.of(List.of(sea))), emptyOverride,
                new DropOffUnit(RateSet.of(List.of(operation))));
        assertTrue(withEmptyOverride.search(REQUEST, PARAMETERS).isEmpty(),
                "an empty override must suppress the original Rail rows");

        RailUnit suppliedOverride = new RailUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                return List.of(rail);
            }
        };
        SearchOrchestrator withSuppliedOverride = new SearchOrchestrator(
                new SeaUnit(RateSet.of(List.of(sea))), suppliedOverride,
                new DropOffUnit(RateSet.of(List.of(operation))));
        List<Candidate> candidates = withSuppliedOverride.search(REQUEST, PARAMETERS);
        assertEquals(1, candidates.size(), "the override supplies the admitted pair");
        assertEquals(29, candidates.get(0).seaId());
        assertEquals(245, candidates.get(0).railId());
        assertEquals(Set.of(381), candidates.get(0).dropOffIds());
    }

    @Test
    void sequentialLoadsDestinationOnlyAfterAnAdmittedPair() {
        Rate root = SearchFixture.sea(29)
                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 20)).build();
        Rate rail = SearchFixture.rail(248).unit(77).build();
        List<String> trace = new ArrayList<>();
        RailUnit rails = new RailUnit(RateSet.of(List.of(rail))) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                trace.add("Rail");
                return super.connections(ignored, ignoredRequest, ignoredParameters);
            }
        };
        DropOffUnit catalog = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(381).build()))) {
            @Override
            public List<Rate> atDestination(SearchRequest ignored, SearchParameters ignoredParameters) {
                trace.add("Drop Off");
                return super.atDestination(ignored, ignoredParameters);
            }
        };

        SearchRun run = joint(new SeaUnit(RateSet.of(List.of(root))), rails, catalog)
                .run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);

        assertTrue(run.candidates().isEmpty(), "incompatible Rail equipment excludes the pair");
        assertEquals(List.of("Rail"), trace, "Drop Off is not read without an admitted pair");
        assertEquals(new SearchCounters.Snapshot(1, 1, 1, 0, 0, 0, 0, 0, 0),
                run.counters(List.of(215, 214)));
    }

    @Test
    void sequentialLoadsDestinationOnceAndReusesIt() {
        Rate root = SearchFixture.sea(29).build();
        Rate first = SearchFixture.rail(245).build();
        Rate second = SearchFixture.rail(246).build();
        AtomicInteger loads = new AtomicInteger();
        DropOffUnit catalog = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(381).build()))) {
            @Override
            public List<Rate> atDestination(SearchRequest ignored, SearchParameters ignoredParameters) {
                loads.incrementAndGet();
                return super.atDestination(ignored, ignoredParameters);
            }
        };
        SearchOrchestrator orchestrator = new SearchOrchestrator(
                new SeaUnit(RateSet.of(List.of(root))),
                new RailUnit(RateSet.of(List.of(first, second))), catalog);
        SearchCounters counters = new SearchCounters();
        List<Candidate> candidates;
        try (SearchCounters.Scope ignored = SearchCounters.use(counters)) {
            candidates = orchestrator.search(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);
        }

        assertEquals(2, candidates.size(), "both admitted pairs produce a result");
        assertEquals(1, loads.get(), "the destination catalog is loaded once");
        assertEquals(new SearchCounters.Snapshot(1, 1, 2, 2, 3, 3, 2, 0, 2),
                counters.snapshot());
    }

    @Test
    void sequentialReportsRailFailureBeforeDropOff() {
        Rate root = SearchFixture.sea(29).build();
        AtomicInteger catalogs = new AtomicInteger();
        DropOffUnit catalog = new DropOffUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> atDestination(SearchRequest ignored, SearchParameters ignoredParameters) {
                catalogs.incrementAndGet();
                throw new IllegalStateException("drop-off");
            }
        };
        RailUnit rails = new RailUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                throw new IllegalStateException("rail");
            }
        };
        SearchOrchestrator orchestrator = new SearchOrchestrator(
                new SeaUnit(RateSet.of(List.of(root))), rails, catalog);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> orchestrator.search(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL));

        assertEquals("rail", error.getMessage());
        assertEquals(0, catalogs.get(), "the catalog is not touched when Rail fails");
    }

    @Test
    void countersAccumulatePastIntRange() {
        SearchCounters counters = new SearchCounters();
        SearchCounters.counted(counters, () -> {
            SearchCounters.continuationsStage().examined();
            return null;
        });
        for (int i = 0; i < 31; i++) {
            SearchCounters copy = new SearchCounters();
            copy.add(counters);
            counters.add(copy);
        }

        SearchCounters.Snapshot snapshot = counters.snapshot();
        assertEquals(2_147_483_648L, snapshot.continuationsExamined());
        assertEquals(0L, snapshot.continuationsPassed());
    }

    @Test
    void countsOverriddenRailJointByItsActualOutput() {
        Rate sea = SearchFixture.sea(29).build();
        Rate admitted = SearchFixture.rail(245).placeAcross(214).build();
        Rate filtered = SearchFixture.rail(246).placeAcross(215).build();
        Rate operation = SearchFixture.dropOff(381).placeAcross(214).build();

        for (RailUnit rail : List.of(suppliedJoint(admitted, filtered),
                narrowedJoint(admitted, filtered))) {
            JointSearchOrchestrator joint = joint(new SeaUnit(RateSet.of(List.of(sea))), rail,
                    new DropOffUnit(RateSet.of(List.of(operation))));

            SearchRun active = joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE);

            assertEquals(1, active.candidates().size(), "one admitted pair");
            assertEquals(List.of(29, 245), active.candidates().get(0).rateIds());
            assertEquals(new SearchCounters.Snapshot(1, 1, 2, 1, 3, 3, 1, 0, 1),
                    active.counters(List.of(215, 214)), "active counters of the overridden joint");
        }
    }

    @Test
    void countsSequentialOverriddenRailJointByItsActualOutput() {
        Rate sea = SearchFixture.sea(29).build();
        Rate admitted = SearchFixture.rail(245).placeAcross(214).build();
        Rate filtered = SearchFixture.rail(246).placeAcross(215).build();
        Rate operation = SearchFixture.dropOff(381).placeAcross(214).build();

        // The override supplies both rows, so both are examined and both are admitted continuations.
        SearchRun supplied = joint(new SeaUnit(RateSet.of(List.of(sea))),
                suppliedJoint(admitted, filtered), new DropOffUnit(RateSet.of(List.of(operation))))
                .run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);
        assertEquals(1, supplied.candidates().size());
        assertEquals(List.of(29, 245), supplied.candidates().get(0).rateIds());
        assertEquals(new SearchCounters.Snapshot(1, 1, 2, 2, 3, 2, 2, 1, 1),
                supplied.counters(List.of(215, 214)), "sequential counters of a supplied joint");

        // The override narrows the joint output to one row, so only that row is admitted.
        SearchRun narrowed = joint(new SeaUnit(RateSet.of(List.of(sea))),
                narrowedJoint(admitted, filtered), new DropOffUnit(RateSet.of(List.of(operation))))
                .run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);
        assertEquals(1, narrowed.candidates().size());
        assertEquals(List.of(29, 245), narrowed.candidates().get(0).rateIds());
        assertEquals(new SearchCounters.Snapshot(1, 1, 2, 1, 2, 2, 1, 0, 1),
                narrowed.counters(List.of(215, 214)), "sequential counters of a narrowed joint");
    }

    @Test
    void countsPartiallyOverlappingRailJointByTheUnionOfInspectedRates() {
        Rate sea = SearchFixture.sea(29).build();
        Rate admitted = SearchFixture.rail(245).placeAcross(214).build();
        Rate droppedByEquipment = SearchFixture.rail(246).unit(77).placeAcross(214).build();
        Rate addedByOverride = SearchFixture.rail(247).unit(77).placeAcross(215).build();
        Rate operation = SearchFixture.dropOff(381).placeAcross(214).build();

        // super visits 245 and 246 and returns 245; the override adds 247 from another part of the
        // snapshot, so the stage really inspects three distinct rates and admits one continuation.
        RailUnit rail = new RailUnit(RateSet.of(List.of(admitted, droppedByEquipment))) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                List<Rate> fromSuper = super.connections(ignored, ignoredRequest, ignoredParameters);
                return List.of(fromSuper.get(0), addedByOverride);
            }
        };
        JointSearchOrchestrator joint = joint(new SeaUnit(RateSet.of(List.of(sea))), rail,
                new DropOffUnit(RateSet.of(List.of(operation))));

        SearchRun active = joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE);
        assertEquals(1, active.candidates().size(), "place_across admits only the 245 pair");
        assertEquals(List.of(29, 245), active.candidates().get(0).rateIds());
        assertEquals(new SearchCounters.Snapshot(1, 1, 3, 1, 3, 3, 1, 0, 1),
                active.counters(List.of(215, 214)), "active counters of a partial overlap");

        SearchRun sequential = joint.run(REQUEST, PARAMETERS, SearchStrategy.SEQUENTIAL);
        assertEquals(1, sequential.candidates().size(), "only the 245 pair has a Drop Off operation");
        assertEquals(List.of(29, 245), sequential.candidates().get(0).rateIds());
        assertEquals(new SearchCounters.Snapshot(1, 1, 3, 2, 3, 2, 2, 1, 1),
                sequential.counters(List.of(215, 214)), "sequential counters of a partial overlap");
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

    private static JointSearchOrchestrator joint(SeaUnit sea, RailUnit rail, DropOffUnit dropOff) {
        RateSet empty = RateSet.of(List.of());
        return new JointSearchOrchestrator(
                new SearchOrchestrator(sea, rail, dropOff),
                new SocSearchOrchestrator(new SeaUnit(empty), new RailUnit(empty),
                        new RentUnit(empty)),
                sea,
                new SingleRateUnit(empty),
                new RoadUnit(empty, dropOff));
    }

    /** An override that returns rows it never visited. */
    private static RailUnit suppliedJoint(Rate first, Rate second) {
        return new RailUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                return List.of(first, second);
            }
        };
    }

    /** An override that calls the common joint and keeps one of its rows. */
    private static RailUnit narrowedJoint(Rate first, Rate second) {
        return new RailUnit(RateSet.of(List.of(first, second))) {
            @Override
            public List<Rate> connections(Rate ignored, SearchRequest ignoredRequest,
                    SearchParameters ignoredParameters) {
                return super.connections(ignored, ignoredRequest, ignoredParameters).stream()
                        .filter(rate -> rate.id() == first.id())
                        .toList();
            }
        };
    }

}
