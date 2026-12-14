package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TASK-008 diagnostic timers: opt-in, aggregated and absent from ordinary searches. */
class Task008DiagnosticsTest {

    private static final SearchParameters PARAMETERS =
            SearchFixture.parameters(LocalDate.of(2024, 4, 5));
    private static final SearchRequest REQUEST = new SearchRequest(2, null, 72, 8);

    @Test
    void collectorAggregatesNestedTimersAndIsInertWhenDisabled() {
        SearchDiagnostics.Collector collector = new SearchDiagnostics.Collector();
        try (SearchDiagnostics.Scope ignored = SearchDiagnostics.use(collector)) {
            SearchDiagnostics.timed("rail", () -> SearchDiagnostics.timed("merge", () -> null));
        }

        Map<String, SearchDiagnostics.StageTiming> snapshot = collector.snapshot();
        assertTrue(snapshot.containsKey("rail"));
        assertTrue(snapshot.containsKey("merge"));
        assertEquals(1, snapshot.get("rail").count());
        assertEquals(1, snapshot.get("merge").count());
        assertTrue(snapshot.get("rail").totalNanos() >= snapshot.get("merge").totalNanos());

        SearchDiagnostics.timed("ignored", () -> null);
        assertFalse(collector.snapshot().containsKey("ignored"));
    }

    @Test
    void activeAndInlineSearchesRecordTheExecutedStages() {
        JointSearchOrchestrator joint = joint();
        for (SearchStrategy strategy : List.of(SearchStrategy.ACTIVE,
                SearchStrategy.ACTIVE_INLINE)) {
            SearchDiagnostics.Collector collector = new SearchDiagnostics.Collector();
            try (SearchDiagnostics.Scope ignored = SearchDiagnostics.use(collector)) {
                SearchRun run = joint.run(REQUEST, PARAMETERS, strategy);
                assertEquals(1, run.candidates().size());
            }
            Map<String, SearchDiagnostics.StageTiming> snapshot = collector.snapshot();
            for (String stage : List.of("sea", "dropoff", "rail", "merge")) {
                assertTrue(snapshot.containsKey(stage), strategy + " records " + stage);
                assertTrue(snapshot.get(stage).count() > 0, strategy + " counts " + stage);
            }
            if (strategy == SearchStrategy.ACTIVE) {
                assertTrue(snapshot.containsKey("parallel.wall"),
                        "ACTIVE records the common parallel segment");
            }
        }
    }

    @Test
    void ordinarySearchDoesNotKeepADiagnosticCollector() {
        SearchDiagnostics.Collector collector = new SearchDiagnostics.Collector();
        try (SearchDiagnostics.Scope ignored = SearchDiagnostics.use(collector)) {
            joint().run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE);
        }
        Set<String> recorded = collector.snapshot().keySet();
        assertFalse(recorded.isEmpty());

        SearchDiagnostics.Collector after = new SearchDiagnostics.Collector();
        joint().run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE);
        assertTrue(after.snapshot().isEmpty(), "the previous collector is scoped out");
    }

    private static JointSearchOrchestrator joint() {
        RateSet empty = RateSet.of(List.of());
        DropOffUnit dropOff = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).build())));
        return new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(RateSet.of(List.of(
                        SearchFixture.sea(1).build()))),
                        new RailUnit(RateSet.of(List.of(SearchFixture.rail(200).build()))), dropOff),
                new SocSearchOrchestrator(new SeaUnit(empty), new RailUnit(empty),
                        new RentUnit(empty)),
                new SeaUnit(RateSet.of(List.of(SearchFixture.sea(1).build()))),
                new SingleRateUnit(empty),
                new RoadUnit(empty, dropOff));
    }
}
