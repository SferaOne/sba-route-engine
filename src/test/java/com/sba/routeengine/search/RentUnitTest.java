package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RentUnitTest {

    private static final Rate SEA = SearchFixture.socSea(1).build();
    private static final Rate RAIL = SearchFixture.rail(20).build();

    @Test
    void matchesOnlyRentWithDirectionUnitAlarmTransporterAndType() {
        Rate base = SearchFixture.rent(30).dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 30)).build();
        RentUnit unit = new RentUnit(RateSet.of(List.of(
                base,
                SearchFixture.rent(31).placeFrom(3).build(),
                SearchFixture.rent(32).placeTo(73).build(),
                SearchFixture.rent(33).unit(9).build(),
                SearchFixture.rent(34).alarm(1).build(),
                SearchFixture.rent(35).parties(12254, 999).build(),
                SearchFixture.rate(36, Rate.SEA, 2, 72).parties(12254, 12254).build())));

        assertEquals(Set.of(30), ids(unit.matching(SEA, RAIL)));
    }

    @Test
    void includesBothInclusiveRentPeriodBoundaries() {
        Rate rail = SearchFixture.rail(20).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10)).build();
        RentUnit unit = new RentUnit(RateSet.of(List.of(
                SearchFixture.rent(30).dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 4, 20)).build(),
                SearchFixture.rent(31).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10)).build(),
                SearchFixture.rent(32).dates(LocalDate.of(2024, 4, 11), LocalDate.of(2024, 4, 20)).build(),
                SearchFixture.rent(33).dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 9)).build())));

        assertEquals(Set.of(30, 31), ids(unit.matching(SEA, rail)));
    }

    @Test
    void acceptsRentStartingAfterThePairStart() {
        Rate rail = SearchFixture.rail(20).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 15)).build();
        RentUnit unit = new RentUnit(RateSet.of(List.of(
                SearchFixture.rent(30).dates(LocalDate.of(2024, 4, 5), LocalDate.of(2024, 4, 20)).build())));

        assertEquals(Set.of(30), ids(unit.matching(SEA, rail)));
    }

    @Test
    void ignoresRentExternalPointsPlaceAcrossAndCommercialParties() {
        Rate rent = SearchFixture.rent(30).dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 30))
                .ext(9, 999).placeAcross(null).parties(777, 12254).build();
        RentUnit unit = new RentUnit(RateSet.of(List.of(rent)));

        assertEquals(Set.of(30), ids(unit.matching(SEA, RAIL)));
    }

    @Test
    void rejectsRentWithoutUsableDatesOrPairEnd() {
        Rate noStart = SearchFixture.rent(30).dates(null, LocalDate.of(2024, 4, 30)).build();
        Rate noEnd = SearchFixture.rent(31).dates(LocalDate.of(2024, 3, 1), null).build();
        RentUnit unit = new RentUnit(RateSet.of(List.of(noStart, noEnd)));

        assertEquals(Set.of(), ids(unit.matching(SEA, RAIL)));
        assertEquals(Set.of(), ids(unit.matching(
                SearchFixture.socSea(1).dates(LocalDate.of(2024, 4, 1), null).build(), RAIL)));
        assertEquals(Set.of(), ids(unit.matching(SEA,
                SearchFixture.rail(20).dates(LocalDate.of(2024, 4, 1), null).build())));
    }

    @Test
    void normalizesMissingAlarmOnBothSides() {
        Rate seaNoAlarm = SearchFixture.socSea(1).alarm(null).build();
        Rate railNoAlarm = SearchFixture.rail(20).alarm(null).build();
        Rate rentZero = SearchFixture.rent(30).alarm(0).build();
        RentUnit unit = new RentUnit(RateSet.of(List.of(rentZero)));

        assertEquals(Set.of(30), ids(unit.matching(seaNoAlarm, railNoAlarm)));

        Rate seaZero = SearchFixture.socSea(1).alarm(0).build();
        Rate rentNoAlarm = SearchFixture.rent(30).alarm(null).build();
        RentUnit other = new RentUnit(RateSet.of(List.of(rentNoAlarm)));

        assertEquals(Set.of(30), ids(other.matching(seaZero, railNoAlarm)));
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(Collectors.toSet());
    }
}
