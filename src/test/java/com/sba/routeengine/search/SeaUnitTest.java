package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeaUnitTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final SearchRequest NINGBO =
            new SearchRequest(2, 2, 72, 8);

    private final SearchParameters parameters = SearchFixture.parameters(BUILD);

    @Test
    void findsOnlySeaRootsMatchingPlaceExternalPointUnitAndBuildDate() {
        Rate match = SearchFixture.sea(1).ext(2, 214).build();
        Rate otherType = SearchFixture.rate(2, 519, 2, 214).ext(2, 214).build();
        Rate otherPlace = SearchFixture.sea(3).ext(2, 214).placeFrom(3).build();
        Rate otherUnit = SearchFixture.sea(4).ext(2, 214).unit(9).build();
        Rate sameEnds = SearchFixture.sea(5).ext(2, 214).placeTo(2).build();
        Rate expired = SearchFixture.sea(6).ext(2, 214)
                .dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 4)).build();
        Rate boundary = SearchFixture.sea(7).ext(2, 214)
                .dates(LocalDate.of(2024, 3, 1), BUILD).build();
        SeaUnit unit = new SeaUnit(RateSet.of(List.of(
                match, otherType, otherPlace, otherUnit, sameEnds, expired, boundary)));

        List<Rate> roots = unit.roots(NINGBO, parameters);

        assertEquals(Set.of(1, 7), ids(roots));
    }

    @Test
    void comparesRootEndAsMidnightOfTheBuildDayAgainstTheBuildMoment() {
        Rate endsOnBuildDay = SearchFixture.sea(1).ext(2, 214)
                .dates(LocalDate.of(2024, 3, 1), BUILD).build();
        SeaUnit unit = new SeaUnit(RateSet.of(List.of(endsOnBuildDay)));

        List<Rate> afterMidnight = unit.roots(NINGBO,
                SearchFixture.parameters(BUILD.atTime(16, 54).atZone(SearchFixture.ZONE)));

        assertEquals(List.of(), afterMidnight);
        assertEquals(Set.of(1), ids(unit.roots(NINGBO,
                SearchFixture.parameters(BUILD.atStartOfDay(SearchFixture.ZONE)))));
    }

    @Test
    void doesNotRestrictExternalPointWhenRequestOmitsIt() {
        Rate one = SearchFixture.sea(1).ext(2, 214).build();
        Rate other = SearchFixture.sea(2).ext(9, 214).build();
        SeaUnit unit = new SeaUnit(RateSet.of(List.of(one, other)));

        List<Rate> roots = unit.roots(new SearchRequest(2, null, 72, 8), parameters);

        assertEquals(Set.of(1, 2), ids(roots));
    }

    @Test
    void excludesRootsWithUnknownEndDate() {
        Rate unknown = SearchFixture.sea(1).ext(2, 214).dates(LocalDate.of(2024, 4, 1), null).build();
        SeaUnit unit = new SeaUnit(RateSet.of(List.of(unknown)));

        assertEquals(List.of(), unit.roots(NINGBO, parameters));
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(java.util.stream.Collectors.toSet());
    }
}
