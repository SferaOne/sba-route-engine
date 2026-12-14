package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TASK-008 checks of the internal ACTIVE_INLINE control mode.
 *
 * <p>The control starts Sea and Drop Off sequentially in the request thread and then uses the same
 * Rail early selection and Merge as ACTIVE. Its candidates and logical counters must equal ACTIVE.
 */
class Task008ActiveInlineTest {

    private static final SearchParameters PARAMETERS =
            SearchFixture.parameters(LocalDate.of(2024, 4, 5));
    private static final SearchRequest REQUEST = new SearchRequest(2, null, 72, 8);

    @Test
    void activeInlineMatchesActiveCandidatesAndLogicalCounters() {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).placeAcross(214).build()),
                List.of(SearchFixture.dropOff(300).build()));

        SearchRun active = joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE);
        SearchRun inline = joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE_INLINE);

        assertEquals(active.candidates(), inline.candidates(), "same candidate multiset");
        assertEquals(active.counters(), inline.counters(), "same logical counters");
        assertEquals(1, inline.candidates().size());
        assertEquals(Set.of(300), inline.candidates().get(0).operationIds());
    }

    @Test
    void activeInlineRunsInitialBranchesSequentiallyOnTheCallingThread() {
        List<String> trace = new ArrayList<>();
        Thread caller = Thread.currentThread();
        SeaUnit sea = new SeaUnit(RateSet.of(List.of(SearchFixture.sea(1).build()))) {
            @Override
            public List<Rate> roots(SearchRequest ignored, SearchParameters ignoredParameters) {
                trace.add("sea");
                assertSame(caller, Thread.currentThread(), "Sea runs in the request thread");
                return super.roots(ignored, ignoredParameters);
            }
        };
        DropOffUnit dropOff = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).build()))) {
            @Override
            public List<Rate> atDestination(SearchRequest ignored,
                    SearchParameters ignoredParameters) {
                trace.add("drop-off");
                assertSame(caller, Thread.currentThread(), "Drop Off runs in the request thread");
                return super.atDestination(ignored, ignoredParameters);
            }
        };
        SearchOrchestrator orchestrator = new SearchOrchestrator(sea,
                new RailUnit(RateSet.of(List.of(SearchFixture.rail(200).build()))), dropOff);

        List<Candidate> candidates = orchestrator.search(REQUEST, PARAMETERS,
                SearchStrategy.ACTIVE_INLINE);

        assertEquals(1, candidates.size());
        assertEquals(List.of("sea", "drop-off"), trace, "Sea then Drop Off in one thread");
    }

    @Test
    void activeInlinePropagatesTheSeaFailureBeforeStartingDropOff() {
        List<String> trace = new ArrayList<>();
        SeaUnit sea = new SeaUnit(RateSet.of(List.of(SearchFixture.sea(1).build()))) {
            @Override
            public List<Rate> roots(SearchRequest ignored, SearchParameters ignoredParameters) {
                trace.add("sea");
                throw new IllegalStateException("sea failure");
            }
        };
        DropOffUnit dropOff = new DropOffUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> atDestination(SearchRequest ignored,
                    SearchParameters ignoredParameters) {
                trace.add("drop-off");
                return super.atDestination(ignored, ignoredParameters);
            }
        };
        SearchOrchestrator orchestrator = new SearchOrchestrator(sea,
                new RailUnit(RateSet.of(List.of())), dropOff);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> orchestrator.search(REQUEST, PARAMETERS, SearchStrategy.ACTIVE_INLINE));

        assertEquals("sea failure", error.getMessage());
        assertEquals(List.of("sea"), trace, "the second branch is not started");
    }

    @Test
    void activeInlineKeepsConcurrentResultsAndCountersIsolated() throws Exception {
        JointSearchOrchestrator joint = joint(
                List.of(SearchFixture.sea(1).build()),
                List.of(SearchFixture.rail(200).placeAcross(214).build(),
                        SearchFixture.rail(201).placeAcross(215).build()),
                List.of(SearchFixture.dropOff(300).placeAcross(214).build()));
        SearchRun serial = joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE_INLINE);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Callable<SearchRun>> tasks = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                tasks.add(() -> joint.run(REQUEST, PARAMETERS, SearchStrategy.ACTIVE_INLINE));
            }
            List<Future<SearchRun>> futures = executor.invokeAll(tasks);
            for (Future<SearchRun> future : futures) {
                SearchRun concurrent = future.get();
                assertEquals(serial.candidates(), concurrent.candidates());
                assertEquals(serial.counters(), concurrent.counters(),
                        "thread-local counters must not mix between requests");
            }
        }
        assertFalse(serial.candidates().isEmpty());
        assertTrue(serial.counters(List.of(215, 214)).mergeAttempts() > 0);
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
