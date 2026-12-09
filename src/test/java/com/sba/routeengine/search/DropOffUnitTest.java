package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DropOffUnitTest {

    private static final SearchRequest REQUEST = new SearchRequest(2, 2, 72, 8);
    private static final SearchParameters PARAMETERS =
            SearchFixture.parameters(LocalDate.of(2024, 4, 5));
    private static final Rate SEA = SearchFixture.sea(1).build();
    private static final Rate RAIL = SearchFixture.rail(200).build();

    private final DropOffUnit unit = new DropOffUnit(RateSet.of(List.of(
            SearchFixture.dropOff(300).build(),
            SearchFixture.dropOff(301).ext(11, 12).placeFrom(99).build(),
            SearchFixture.dropOff(302).parties(222, 11711).build(),
            SearchFixture.dropOff(303).parties(11711, 222).build(),
            SearchFixture.dropOff(304).placeTo(73).build(),
            SearchFixture.dropOff(305).alarm(1).build(),
            SearchFixture.dropOff(306).dates(LocalDate.of(2024, 4, 29), LocalDate.of(2024, 4, 29)).build(),
            SearchFixture.dropOff(307).placeAcross(null).build(),
            SearchFixture.dropOff(308).unit(9).build(),
            SearchFixture.rate(309, 996, 72, 72).build())));

    @Test
    void selectsDestinationBranchByTypeAndDestinationOnly() {
        List<Rate> destination = unit.atDestination(REQUEST, PARAMETERS);

        assertEquals(Set.of(300, 301, 302, 303, 305, 306, 307, 308), ids(destination));
    }

    @Test
    void compatibleWithSeaUsesOriginalPartiesEquipmentAndAlarm() {
        Rate agentSea = SearchFixture.sea(1).parties(11711, 11711).agent(true, 99).build();

        List<Rate> compatible = unit.compatibleWith(agentSea, unit.atDestination(REQUEST, PARAMETERS));

        assertEquals(Set.of(300, 301, 306, 307), ids(compatible));
    }

    @Test
    void matchesAllDropOffIdsForSeaPartiesRailGeographyAndPairEnd() {
        assertEquals(Set.of(300, 301), unit.matching(SEA, RAIL,
                unit.compatibleWith(SEA, unit.atDestination(REQUEST, PARAMETERS))));
    }

    @Test
    void pairEndMayEqualEitherInclusiveDropOffBoundary() {
        Rate rail = SearchFixture.rail(200)
                .dates(LocalDate.of(2024, 3, 1), LocalDate.of(2024, 4, 10)).build();
        DropOffUnit boundaries = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 4, 20)).build(),
                SearchFixture.dropOff(301).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10)).build(),
                SearchFixture.dropOff(302).dates(LocalDate.of(2024, 4, 11), LocalDate.of(2024, 4, 20)).build())));

        assertEquals(Set.of(300, 301), boundaries.matching(SEA, rail,
                boundaries.compatibleWith(SEA, boundaries.atDestination(REQUEST, PARAMETERS))));
    }

    @Test
    void nullPlaceAcrossNeverMatches() {
        Rate rail = SearchFixture.rail(200).placeAcross(null).build();
        DropOffUnit nulls = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).placeAcross(null).build())));

        assertEquals(Set.of(), nulls.matching(SEA, rail,
                nulls.compatibleWith(SEA, nulls.atDestination(REQUEST, PARAMETERS))));
    }

    @Test
    void missingSeaPartyNeverMatchesMissingDropOffParty() {
        Rate sea = SearchFixture.sea(1).parties(11711, null).build();
        DropOffUnit nulls = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).parties(11711, null).build())));
        List<Rate> destination = nulls.atDestination(REQUEST, PARAMETERS);

        assertEquals(List.of(), nulls.compatibleWith(sea, destination));
        assertEquals(Set.of(), nulls.matching(sea, RAIL, destination));
    }

    @Test
    void usesOriginalSeaChartererNotAgentSubstitute() {
        Rate agentSea = SearchFixture.sea(1).parties(111, 11711).agent(true, 99).build();
        DropOffUnit sub = new DropOffUnit(RateSet.of(List.of(
                SearchFixture.dropOff(300).parties(111, 11711).build(),
                SearchFixture.dropOff(301).parties(8332, 11711).build())));

        assertEquals(Set.of(300), sub.matching(agentSea, RAIL,
                sub.compatibleWith(agentSea, sub.atDestination(REQUEST, PARAMETERS))));
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(Collectors.toSet());
    }
}
