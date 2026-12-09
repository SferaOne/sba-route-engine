package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchOrchestratorTest {

    private static final SearchParameters PARAMETERS =
            SearchFixture.parameters(LocalDate.of(2024, 4, 5));

    @Test
    void returnsCandidateWithPairIntervalDropOffSetAndMd5Key() {
        var sea = SearchFixture.sea(1).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30)).build();
        var rail = SearchFixture.rail(200).dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 5, 10)).build();
        var dropOff = SearchFixture.dropOff(300).build();
        var orchestrator = orchestrator(List.of(sea), List.of(rail), List.of(dropOff));

        List<Candidate> candidates = orchestrator.search(request(null), PARAMETERS);

        assertEquals(1, candidates.size());
        Candidate candidate = candidates.get(0);
        assertEquals(1, candidate.seaId());
        assertEquals(200, candidate.railId());
        assertEquals(LocalDate.of(2024, 4, 10), candidate.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), candidate.dateTo());
        assertEquals(Set.of(300), candidate.dropOffIds());
        assertEquals(md5("1,200"), candidate.key());
    }

    @Test
    void keepsCorrelationBetweenEachSeaAndItsRail() {
        var seaA = SearchFixture.sea(1).ext(2, 7).parties(111, 111).build();
        var seaB = SearchFixture.sea(2).ext(2, 8).parties(222, 222).build();
        var railA = SearchFixture.rail(200).ext(7, 194).parties(111, 111).build();
        var railB = SearchFixture.rail(201).ext(8, 194).parties(222, 222).build();
        var dropA = SearchFixture.dropOff(300).parties(111, 111).build();
        var dropB = SearchFixture.dropOff(301).parties(222, 222).build();
        var orchestrator = orchestrator(List.of(seaA, seaB), List.of(railA, railB), List.of(dropA, dropB));

        Set<String> pairs = orchestrator.search(request(null), PARAMETERS).stream()
                .map(c -> c.seaId() + "," + c.railId())
                .collect(Collectors.toSet());

        assertEquals(Set.of("1,200", "2,201"), pairs);
    }

    @Test
    void excludesPairsWithoutDropOffAndOtherDestinations() {
        var sea = SearchFixture.sea(1).build();
        var noOperationRail = SearchFixture.rail(200).parties(999, 999).build();
        var otherDestination = SearchFixture.rail(201).placeTo(73).build();
        var dropOff = SearchFixture.dropOff(300).build();
        var orchestrator = orchestrator(List.of(sea), List.of(noOperationRail, otherDestination), List.of(dropOff));

        assertEquals(List.of(), orchestrator.search(request(null), PARAMETERS));
    }

    @Test
    void doesNotSearchRailWhenDestinationBranchIsEmpty() {
        SeaUnit sea = new SeaUnit(RateSet.of(List.of(SearchFixture.sea(1).build())));
        RailUnit rail = new RailUnit(RateSet.of(List.of(SearchFixture.rail(200).build()))) {
            @Override
            public List<Rate> connections(Rate seaRate, SearchRequest request, Set<Integer> placeAcross,
                    SearchParameters parameters) {
                throw new AssertionError("rail must not run without destination operations");
            }
        };
        DropOffUnit dropOff = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).placeTo(73).build())));

        assertEquals(List.of(),
                new SearchOrchestrator(sea, rail, dropOff).search(request(null), PARAMETERS));
    }

    @Test
    void passesOnlyCompatibleNonNullPlaceAcrossToRail() {
        var sea = SearchFixture.sea(1).parties(111, 111).build();
        var rail214 = SearchFixture.rail(200).parties(111, 111).build();
        var rail999 = SearchFixture.rail(201).placeAcross(999).build();
        var compatibleAcross214 = SearchFixture.dropOff(300).parties(111, 111).build();
        var otherSeaParties = SearchFixture.dropOff(301).parties(222, 222).placeAcross(999).build();
        var nullAcross = SearchFixture.dropOff(302).parties(111, 111).placeAcross(null).build();
        RecordingRail rail = new RecordingRail(List.of(rail214, rail999));

        List<Candidate> candidates = new SearchOrchestrator(new SeaUnit(RateSet.of(List.of(sea))),
                rail, new DropOffUnit(RateSet.of(List.of(compatibleAcross214, otherSeaParties, nullAcross))))
                .search(request(null), PARAMETERS);

        assertEquals(Set.of("1,200"), candidates.stream()
                .map(c -> c.seaId() + "," + c.railId()).collect(Collectors.toSet()));
        assertEquals(Set.of(214), rail.lastPlaceAcross);
    }

    @Test
    void doesNotCreateCandidateWhenSeaPartyIsMissing() {
        var sea = SearchFixture.sea(1).placeTo(58).parties(111, null).build();
        var rail = SearchFixture.rail(200).placeFrom(58).parties(999, 11711).build();
        var dropOff = SearchFixture.dropOff(300).parties(111, null).build();
        var orchestrator = orchestrator(List.of(sea), List.of(rail), List.of(dropOff));

        assertEquals(List.of(), orchestrator.search(request(null), PARAMETERS));
    }

    @Test
    void runsSeaAndDestinationBranchesConcurrently() throws Exception {
        Rate seaRate = SearchFixture.sea(1).build();
        Rate railRate = SearchFixture.rail(200).build();
        Rate dropOffRate = SearchFixture.dropOff(300).build();
        CountDownLatch seaStarted = new CountDownLatch(1);
        CountDownLatch releaseSea = new CountDownLatch(1);
        CountDownLatch dropOffStarted = new CountDownLatch(1);

        SeaUnit sea = new SeaUnit(RateSet.of(List.of(seaRate))) {
            @Override
            public List<Rate> roots(SearchRequest request, SearchParameters parameters) {
                seaStarted.countDown();
                await(releaseSea);
                return List.of(seaRate);
            }
        };
        DropOffUnit dropOff = new DropOffUnit(RateSet.of(List.of(dropOffRate))) {
            @Override
            public List<Rate> atDestination(SearchRequest request, SearchParameters parameters) {
                await(seaStarted);
                dropOffStarted.countDown();
                return List.of(dropOffRate);
            }
        };
        SearchOrchestrator orchestrator = new SearchOrchestrator(sea,
                new RailUnit(RateSet.of(List.of(railRate))), dropOff);

        CompletableFuture<List<Candidate>> result =
                CompletableFuture.supplyAsync(() -> orchestrator.search(request(null), PARAMETERS));
        boolean overlapped;
        try {
            overlapped = dropOffStarted.await(10, TimeUnit.SECONDS);
        } finally {
            releaseSea.countDown();
        }

        assertTrue(overlapped, "Drop Off branch did not start while Sea was still running");
        assertEquals(Set.of("1,200"), result.get(10, TimeUnit.SECONDS).stream()
                .map(c -> c.seaId() + "," + c.railId())
                .collect(Collectors.toSet()));
    }

    @Test
    void propagatesDestinationBranchFailure() {
        IllegalStateException failure = new IllegalStateException("drop off branch failed");
        DropOffUnit broken = new DropOffUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> atDestination(SearchRequest request, SearchParameters parameters) {
                throw failure;
            }
        };
        var orchestrator = new SearchOrchestrator(new SeaUnit(RateSet.of(List.of())),
                new RailUnit(RateSet.of(List.of())), broken);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> orchestrator.search(request(null), PARAMETERS));

        assertSame(failure, thrown);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("branch latch timed out");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void propagatesSeaCompletionExceptionWithoutCause() {
        CompletionException failure = new CompletionException("sea branch failed", null);
        SeaUnit broken = new SeaUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> roots(SearchRequest request, SearchParameters parameters) {
                throw failure;
            }
        };
        var orchestrator = new SearchOrchestrator(broken,
                new RailUnit(RateSet.of(List.of())), new DropOffUnit(RateSet.of(List.of())));

        CompletionException thrown = assertThrows(CompletionException.class,
                () -> orchestrator.search(request(null), PARAMETERS));

        assertSame(failure, thrown);
    }

    @Test
    void propagatesDestinationCompletionExceptionWithoutCauseWhenSeaIsEmpty() {
        CompletionException failure = new CompletionException("drop off branch failed", null);
        DropOffUnit broken = new DropOffUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> atDestination(SearchRequest request, SearchParameters parameters) {
                throw failure;
            }
        };
        var orchestrator = new SearchOrchestrator(new SeaUnit(RateSet.of(List.of())),
                new RailUnit(RateSet.of(List.of())), broken);

        CompletionException thrown = assertThrows(CompletionException.class,
                () -> orchestrator.search(request(null), PARAMETERS));

        assertSame(failure, thrown);
    }

    @Test
    void propagatesBranchFailure() {
        IllegalStateException failure = new IllegalStateException("sea branch failed");
        SeaUnit broken = new SeaUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> roots(SearchRequest request, SearchParameters parameters) {
                throw failure;
            }
        };
        var orchestrator = new SearchOrchestrator(broken,
                new RailUnit(RateSet.of(List.of())), new DropOffUnit(RateSet.of(List.of())));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> orchestrator.search(request(null), PARAMETERS));

        assertSame(failure, thrown);
    }

    private static SearchRequest request(Integer fromExt) {
        return new SearchRequest(2, fromExt, 72, 8);
    }

    private static SearchOrchestrator orchestrator(List<Rate> sea, List<Rate> rail, List<Rate> dropOff) {
        return new SearchOrchestrator(new SeaUnit(RateSet.of(sea)),
                new RailUnit(RateSet.of(rail)), new DropOffUnit(RateSet.of(dropOff)));
    }

    private static String md5(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class RecordingRail extends RailUnit {
        private Set<Integer> lastPlaceAcross;

        private RecordingRail(List<Rate> rates) {
            super(RateSet.of(rates));
        }

        @Override
        public List<Rate> connections(Rate seaRate, SearchRequest request, Set<Integer> placeAcross,
                SearchParameters parameters) {
            lastPlaceAcross = placeAcross;
            return super.connections(seaRate, request, placeAcross, parameters);
        }
    }
}
