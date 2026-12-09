package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SearchOrchestratorTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final SearchParameters PARAMETERS = SearchFixture.parameters(BUILD);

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
}
