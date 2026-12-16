package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Task010RootSelectionTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final SearchParameters PARAMETERS = SearchFixture.parameters(BUILD);

    @Test
    void seaRootsSharePredicatesAndCountExaminedAndPassedRows() {
        Rate match = SearchFixture.sea(1).ext(2, 214)
                .dates(LocalDate.of(2024, 4, 1), BUILD).build();
        Rate otherExt = SearchFixture.sea(2).ext(3, 214).build();
        Rate otherType = SearchFixture.rate(3, 519, 2, 214).ext(2, 0).build();
        Rate otherUnit = SearchFixture.sea(4).ext(2, 214).unit(9).build();
        Rate sameEnds = SearchFixture.sea(5).ext(2, 214).placeTo(2).build();
        Rate expired = SearchFixture.sea(6).ext(2, 214)
                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 4)).build();
        Rate unknownEnd = SearchFixture.sea(7).ext(2, 214)
                .dates(LocalDate.of(2024, 4, 1), null).build();
        SeaUnit unit = new SeaUnit(RateSet.of(List.of(
                match, otherExt, otherType, otherUnit, sameEnds, expired, unknownEnd)));
        SearchRequest withExternal = new SearchRequest(2, 2, 72, 8);

        SearchCounters counters = new SearchCounters();
        List<Rate> roots;
        try (SearchCounters.Scope ignored = SearchCounters.use(counters)) {
            roots = unit.roots(withExternal, PARAMETERS);
        }
        assertEquals(Set.of(1), ids(roots));
        assertEquals(new SearchCounters.Snapshot(7, 1, 0, 0, 0, 0, 0, 0, 0),
                counters.snapshot());

        SearchCounters unconstrained = new SearchCounters();
        List<Rate> allExt;
        try (SearchCounters.Scope ignored = SearchCounters.use(unconstrained)) {
            allExt = unit.roots(new SearchRequest(2, null, 72, 8), PARAMETERS);
        }
        assertEquals(Set.of(1, 2), ids(allExt));
        assertEquals(new SearchCounters.Snapshot(7, 2, 0, 0, 0, 0, 0, 0, 0),
                unconstrained.snapshot());
    }

    @Test
    void singleRootsKeepRequestedDestinationOnSharedPredicates() {
        Rate match = SearchFixture.rate(1, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 1), BUILD).build();
        Rate otherDestination = SearchFixture.rate(2, 952, 2, 85).ext(2, 4581).build();
        Rate otherExt = SearchFixture.rate(3, 952, 2, 72).ext(3, 4581).build();
        Rate otherUnit = SearchFixture.rate(4, 952, 2, 72).ext(2, 4581).unit(9).build();
        Rate sameEnds = SearchFixture.rate(5, 952, 2, 2).ext(2, 4581).build();
        Rate expired = SearchFixture.rate(6, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 4)).build();
        Rate unknownEnd = SearchFixture.rate(7, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 1), null).build();
        Rate otherType = SearchFixture.rate(8, 519, 2, 72).ext(2, 4581).build();
        SingleRateUnit unit = new SingleRateUnit(RateSet.of(List.of(
                match, otherDestination, otherExt, otherUnit, sameEnds, expired, unknownEnd,
                otherType)));
        SearchRequest request = new SearchRequest(2, 2, 72, 8);

        SearchCounters counters = new SearchCounters();
        List<Rate> roots;
        try (SearchCounters.Scope ignored = SearchCounters.use(counters)) {
            roots = unit.roots(952, request, PARAMETERS);
        }
        assertEquals(Set.of(1), ids(roots));
        assertEquals(new SearchCounters.Snapshot(8, 1, 0, 0, 0, 0, 0, 0, 0),
                counters.snapshot());
    }

    @Test
    void sharedSupportNormalizesAndComputesKnownKeys() {
        assertEquals(0, RateSupport.normalized(null));
        assertEquals(0, RateSupport.normalized(0));
        assertEquals(7, RateSupport.normalized(7));
        assertEquals("923067f2fbad43c4cb6631dbbfdae021",
                RateSupport.keyOf(String.valueOf(1838911)));
        assertEquals("1642435f68033c3bf93ea7727e1f320c",
                RateSupport.keyFor(1828033, 1813157));
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(Collectors.toSet());
    }
}
