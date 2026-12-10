package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SingleRateUnitTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final SearchRequest REQUEST = new SearchRequest(2, null, 72, 8);
    private static final SearchParameters PARAMETERS = SearchFixture.parameters(BUILD);

    @Test
    void selectsOnlyMatchingTypePlacesEquipmentAndRootCutOff() {
        Rate direct = SearchFixture.rate(1, 952, 2, 72).ext(2, 4581).build();
        Rate otherType = SearchFixture.rate(2, 519, 2, 72).ext(2, 4581).build();
        Rate otherDestination = SearchFixture.rate(3, 952, 2, 85).ext(2, 4581).build();
        Rate otherOrigin = SearchFixture.rate(4, 952, 3, 72).ext(3, 4581).build();
        Rate otherUnit = SearchFixture.rate(5, 952, 2, 72).ext(2, 4581).unit(6).build();
        Rate sameEnds = SearchFixture.rate(6, 952, 2, 2).ext(2, 4581).build();
        Rate expired = SearchFixture.rate(7, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 4)).build();
        Rate boundary = SearchFixture.rate(8, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 1), BUILD).build();
        Rate unknownEnd = SearchFixture.rate(9, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 1), null).build();

        SingleRateUnit unit = new SingleRateUnit(RateSet.of(List.of(
                direct, otherType, otherDestination, otherOrigin, otherUnit, sameEnds, expired,
                boundary, unknownEnd)));

        Set<Integer> ids = unit.roots(952, REQUEST, PARAMETERS).stream()
                .map(Rate::id).collect(Collectors.toSet());

        assertEquals(Set.of(1, 8), ids);
    }

    @Test
    void comparesTheRateEndAtMidnightOfTheBuildZone() {
        Rate endsOnBuildDay = SearchFixture.rate(1, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 3, 1), BUILD).build();
        SingleRateUnit unit = new SingleRateUnit(RateSet.of(List.of(endsOnBuildDay)));

        assertEquals(Set.of(1), ids(unit.roots(952, REQUEST,
                SearchFixture.parameters(BUILD.atStartOfDay(SearchFixture.ZONE)))));
        assertEquals(Set.of(), ids(unit.roots(952, REQUEST,
                SearchFixture.parameters(BUILD.atTime(16, 54).atZone(SearchFixture.ZONE)))));
        assertEquals(Set.of(1), ids(unit.roots(952, REQUEST,
                SearchFixture.parameters(BUILD.minusDays(1).atStartOfDay(SearchFixture.ZONE)))));
    }

    @Test
    void appliesTheRequestedExternalPointOnlyWhenItIsSpecified() {
        Rate second = SearchFixture.rate(1, 952, 2, 72).ext(2, 4581).build();
        Rate none = SearchFixture.rate(2, 952, 2, 72).ext(null, 4581).build();
        Rate other = SearchFixture.rate(3, 952, 2, 72).ext(3, 4581).build();
        SingleRateUnit unit = new SingleRateUnit(RateSet.of(List.of(second, none, other)));

        assertEquals(Set.of(1), ids(unit.roots(952, new SearchRequest(2, 2, 72, 8), PARAMETERS)));
        assertEquals(Set.of(1, 2, 3),
                ids(unit.roots(952, new SearchRequest(2, null, 72, 8), PARAMETERS)));
        assertEquals(Set.of(2), ids(unit.roots(952, new SearchRequest(2, 0, 72, 8), PARAMETERS)));
    }

    @Test
    void keepsBothSingleTopologiesSeparateForTheSameDirection() {
        Rate direct = SearchFixture.rate(1, 952, 2, 72).ext(2, 4581).build();
        Rate endToEnd = SearchFixture.rate(2, 519, 2, 72).ext(2, 4581).build();
        SingleRateUnit unit = new SingleRateUnit(RateSet.of(List.of(direct, endToEnd)));

        assertEquals(Set.of(1), ids(unit.roots(952, REQUEST, PARAMETERS)));
        assertEquals(Set.of(2), ids(unit.roots(519, REQUEST, PARAMETERS)));
    }

    @Test
    void keepsEveryCandidateOfTheSameDirection() {
        Rate first = SearchFixture.rate(1, 952, 2, 72).ext(2, 4581).build();
        Rate second = SearchFixture.rate(2, 952, 2, 72).ext(2, 4581)
                .dates(LocalDate.of(2024, 4, 2), LocalDate.of(2024, 4, 20)).build();
        SingleRateUnit unit = new SingleRateUnit(RateSet.of(List.of(first, second)));

        assertEquals(Set.of(1, 2), ids(unit.roots(952, REQUEST, PARAMETERS)));
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(Collectors.toSet());
    }
}
