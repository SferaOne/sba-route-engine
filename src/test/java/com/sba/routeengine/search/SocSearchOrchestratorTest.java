package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SocSearchOrchestratorTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);

    @Test
    void formsCompositeRateWithThreeOriginalComponents() {
        Rate sea = SearchFixture.socSea(10).money("800.00", 840, "USD").build();
        Rate rail = SearchFixture.rail(20).money("240500.00", 810, "RUR").build();
        Rate rent = SearchFixture.rent(30).money("1654.00", 840, "USD").build();

        List<SocResult> results = orchestrator(List.of(sea), List.of(rail), List.of(rent))
                .search(request(), parameters());

        assertEquals(1, results.size());
        SocResult result = results.get(0);
        assertEquals(10, result.seaId());
        assertEquals(20, result.railId());
        assertEquals(30, result.rentId());
        assertEquals(2, result.placeFrom());
        assertEquals(72, result.placeTo());
        assertEquals(LocalDate.of(2024, 4, 1), result.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), result.dateTo());
        assertEquals(md5("10,20"), result.key());
        assertEquals(new BigDecimal("800.00"), result.sea().summa());
        assertEquals(Integer.valueOf(840), result.sea().currencyId());
        assertEquals("USD", result.sea().curCode());
        assertEquals(new BigDecimal("240500.00"), result.rail().summa());
        assertEquals(Integer.valueOf(810), result.rail().currencyId());
        assertEquals("RUR", result.rail().curCode());
        assertEquals(new BigDecimal("1654.00"), result.rent().summa());
        assertEquals(Integer.valueOf(840), result.rent().currencyId());
    }

    @Test
    void keepsCorrelationBetweenEachPairAndItsRent() {
        Rate seaA = SearchFixture.socSea(1).alarm(0).build();
        Rate seaB = SearchFixture.socSea(2).alarm(1).build();
        Rate railA = SearchFixture.rail(20).alarm(0).build();
        Rate railB = SearchFixture.rail(21).alarm(1).build();
        Rate rentA = SearchFixture.rent(30).alarm(0).build();
        Rate rentB = SearchFixture.rent(31).alarm(1).build();

        List<SocResult> results = orchestrator(List.of(seaA, seaB), List.of(railA, railB),
                List.of(rentA, rentB)).search(request(), parameters());

        assertEquals(Set.of("1,20,30", "2,21,31"), results.stream()
                .map(r -> r.seaId() + "," + r.railId() + "," + r.rentId())
                .collect(Collectors.toSet()));
    }

    @Test
    void excludesPairWithoutRent() {
        Rate sea = SearchFixture.socSea(1).build();
        Rate rail = SearchFixture.rail(20).build();

        assertEquals(List.of(), orchestrator(List.of(sea), List.of(rail), List.of())
                .search(request(), parameters()));
    }

    @Test
    void throwsExplicitAmbiguityWithPairAndRentIds() {
        Rate sea = SearchFixture.socSea(111).build();
        Rate rail = SearchFixture.rail(222).build();
        Rate first = SearchFixture.rent(333).build();
        Rate second = SearchFixture.rent(444).dates(LocalDate.of(2024, 3, 1),
                LocalDate.of(2024, 5, 1)).build();

        SocAmbiguityException thrown = assertThrows(SocAmbiguityException.class,
                () -> orchestrator(List.of(sea), List.of(rail), List.of(first, second))
                        .search(request(), parameters()));

        assertEquals(111, thrown.seaId());
        assertEquals(222, thrown.railId());
        assertEquals(List.of(333, 444), thrown.rentIds());
        assertTrue(thrown.getMessage().contains("111"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("222"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("333"), thrown.getMessage());
        assertTrue(thrown.getMessage().contains("444"), thrown.getMessage());
        assertTrue(thrown.getMessage().toLowerCase().contains("ambiguous"), thrown.getMessage());
    }

    @Test
    void ignoresDropOffPlaceAcrossWhenLinkingSocRail() {
        Rate sea = SearchFixture.socSea(1).build();
        Rate nullAcross = SearchFixture.rail(20).placeAcross(null).build();
        Rate otherAcross = SearchFixture.rail(21).placeAcross(999).build();
        Rate rent = SearchFixture.rent(30).build();

        List<SocResult> results = orchestrator(List.of(sea), List.of(nullAcross, otherAcross),
                List.of(rent)).search(request(), parameters());

        assertEquals(Set.of("1,20", "1,21"), results.stream()
                .map(r -> r.seaId() + "," + r.railId()).collect(Collectors.toSet()));
    }

    @Test
    void selectsOnlySocSeaRootsAndAppliesTheBuildMoment() {
        Rate soc = SearchFixture.socSea(1).build();
        Rate plainSea = SearchFixture.sea(2).build();
        Rate sameDay = SearchFixture.socSea(3)
                .dates(LocalDate.of(2024, 3, 1), BUILD).build();
        Rate expired = SearchFixture.socSea(4)
                .dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 4)).build();
        Rate rail = SearchFixture.rail(20).build();
        Rate rent = SearchFixture.rent(30).build();
        SocSearchOrchestrator search = orchestrator(List.of(soc, plainSea, sameDay, expired),
                List.of(rail), List.of(rent));

        assertEquals(Set.of(1, 3), search.search(request(), parameters()).stream()
                .map(SocResult::seaId).collect(Collectors.toSet()));
        assertEquals(Set.of(1), search.search(request(),
                SearchFixture.parameters(BUILD.atTime(16, 54).atZone(SearchFixture.ZONE))).stream()
                .map(SocResult::seaId).collect(Collectors.toSet()));
    }

    @Test
    void skipsLegSearchWhenNoRentDirectionMatches() {
        Rate sea = SearchFixture.socSea(1).build();
        Rate rail = SearchFixture.rail(20).build();
        Rate otherDirection = SearchFixture.rent(30).placeTo(73).build();
        CountingSeaUnit seaUnit = new CountingSeaUnit(RateSet.of(List.of(sea)));
        CountingRailUnit railUnit = new CountingRailUnit(RateSet.of(List.of(rail)));

        assertEquals(List.of(), new SocSearchOrchestrator(seaUnit, railUnit,
                new RentUnit(RateSet.of(List.of(otherDirection)))).search(request(), parameters()));
        assertEquals(0, seaUnit.calls);
        assertEquals(0, railUnit.calls);

        assertEquals(List.of(), new SocSearchOrchestrator(seaUnit, railUnit,
                new RentUnit(RateSet.of(List.of()))).search(request(), parameters()));
        assertEquals(0, seaUnit.calls);
        assertEquals(0, railUnit.calls);
    }

    @Test
    void propagatesRootFailureUnchanged() {
        CompletionException failure = new CompletionException("soc sea failed", null);
        SeaUnit broken = new SeaUnit(RateSet.of(List.of())) {
            @Override
            public List<Rate> roots(int deliveryType, SearchRequest request,
                    SearchParameters parameters) {
                throw failure;
            }
        };
        SocSearchOrchestrator search = new SocSearchOrchestrator(broken,
                new RailUnit(RateSet.of(List.of())),
                new RentUnit(RateSet.of(List.of(SearchFixture.rent(30).build()))));

        CompletionException thrown = assertThrows(CompletionException.class,
                () -> search.search(request(), parameters()));

        assertSame(failure, thrown);
    }

    private static SearchRequest request() {
        return new SearchRequest(2, 2, 72, 8);
    }

    private static SearchParameters parameters() {
        return SearchFixture.parameters(BUILD);
    }

    private static SocSearchOrchestrator orchestrator(List<Rate> sea, List<Rate> rail,
            List<Rate> rent) {
        return new SocSearchOrchestrator(new SeaUnit(RateSet.of(sea)),
                new RailUnit(RateSet.of(rail)), new RentUnit(RateSet.of(rent)));
    }

    private static final class CountingSeaUnit extends SeaUnit {
        private int calls;

        CountingSeaUnit(RateSet rates) {
            super(rates);
        }

        @Override
        public List<Rate> roots(int deliveryType, SearchRequest request,
                SearchParameters parameters) {
            calls++;
            return super.roots(deliveryType, request, parameters);
        }
    }

    private static final class CountingRailUnit extends RailUnit {
        private int calls;

        CountingRailUnit(RateSet rates) {
            super(rates);
        }

        @Override
        public List<Rate> connections(Rate sea, SearchRequest request,
                SearchParameters parameters) {
            calls++;
            return super.connections(sea, request, parameters);
        }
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
