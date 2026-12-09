package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RailUnitTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final Rate SEA = SearchFixture.sea(1).build();
    private static final SearchRequest REQUEST = new SearchRequest(2, 2, 72, 8);
    private static final Set<Integer> ACROSS = Set.of(214);
    private static final SearchParameters PARAMETERS = SearchFixture.parameters(BUILD);

    private final RailUnit unit = new RailUnit(RateSet.of(List.of(
            SearchFixture.rail(200).build(),
            SearchFixture.rail(201).unit(9).build(),
            SearchFixture.rail(202).alarm(1).build(),
            SearchFixture.rail(203).ext(5, 194).build(),
            SearchFixture.rail(204).dates(LocalDate.of(2024, 4, 1), BUILD).build(),
            SearchFixture.rail(205).dates(LocalDate.of(2024, 4, 1), SEA.dateFrom()).build(),
            SearchFixture.rail(206).dates(SEA.dateTo(), LocalDate.of(2024, 5, 1)).build(),
            SearchFixture.rail(207).parties(222, 11711).build(),
            SearchFixture.rail(208).parties(null, 11711).build(),
            SearchFixture.rate(209, 259, 214, 72).ext(0, 194).build())));

    @Test
    void bridgesOnlyRailRatesSatisfyingJoinAndInterval() {
        List<Rate> connections = unit.connections(SEA, REQUEST, ACROSS, PARAMETERS);

        assertEquals(Set.of(200), ids(connections));
    }

    @Test
    void normalizesNullExternalPointsAndAlarm() {
        Rate sea = SearchFixture.sea(1).ext(null, null).alarm(null).build();
        Rate rail = SearchFixture.rail(300).ext(0, 194).alarm(0).build();
        RailUnit single = new RailUnit(RateSet.of(List.of(rail)));

        assertEquals(Set.of(300), ids(single.connections(sea, REQUEST, ACROSS, PARAMETERS)));
    }

    @Test
    void skipsChartererCheckAtPlace58() {
        Rate sea = SearchFixture.sea(1).placeTo(58).parties(111, 11711).build();
        Rate rail = SearchFixture.rail(300).placeFrom(58).parties(222, 11711).build();
        RailUnit single = new RailUnit(RateSet.of(List.of(rail)));

        assertEquals(Set.of(300), ids(single.connections(sea, REQUEST, ACROSS, PARAMETERS)));
    }

    @Test
    void substitutesAgentChartererBeforeComparingRail() {
        Rate agentSea = SearchFixture.sea(1).parties(111, 11711).agent(true, 99).build();
        Rate rail8332 = SearchFixture.rail(300).parties(8332, 11711).build();
        Rate rail111 = SearchFixture.rail(301).parties(111, 11711).build();
        RailUnit single = new RailUnit(RateSet.of(List.of(rail8332, rail111)));

        assertEquals(Set.of(300), ids(single.connections(agentSea, REQUEST, ACROSS, PARAMETERS)));

        Rate plainSea = SearchFixture.sea(1).parties(111, 11711).agent(false, 99).build();
        assertEquals(Set.of(301), ids(single.connections(plainSea, REQUEST, ACROSS, PARAMETERS)));
    }

    @Test
    void appliesNakClientRuleToNonZeroRailClient() {
        SearchParameters nak = new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE),
                259, 8332, Set.of(11711), ReferenceDirectories.assumeComplete());
        Rate sea = SearchFixture.sea(1).parties(11711, 11711).client(964).build();
        Rate sameClient = SearchFixture.rail(300).client(964).build();
        Rate otherClient = SearchFixture.rail(301).client(965).build();
        Rate noClient = SearchFixture.rail(302).client(0).build();
        RailUnit single = new RailUnit(RateSet.of(List.of(sameClient, otherClient, noClient)));

        assertEquals(Set.of(300, 302), ids(single.connections(sea, REQUEST, ACROSS, nak)));
    }

    @Test
    void requiresRailDirectoryRecords() {
        Rate sea = SEA;
        Rate rail = SearchFixture.rail(300).build();
        RailUnit single = new RailUnit(RateSet.of(List.of(rail)));

        SearchParameters noPlace = new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE),
                259, 8332, Set.of(), ReferenceDirectories.of(Set.of(), Set.of(194), Set.of(11711)));
        SearchParameters noPoint = new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE),
                259, 8332, Set.of(), ReferenceDirectories.of(Set.of(72), Set.of(), Set.of(11711)));
        SearchParameters noContragent = new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE),
                259, 8332, Set.of(), ReferenceDirectories.of(Set.of(72), Set.of(194), Set.of()));
        SearchParameters allPresent = new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE),
                259, 8332, Set.of(), ReferenceDirectories.of(Set.of(72), Set.of(194), Set.of(11711)));

        assertEquals(List.of(), single.connections(sea, REQUEST, ACROSS, noPlace));
        assertEquals(List.of(), single.connections(sea, REQUEST, ACROSS, noPoint));
        assertEquals(List.of(), single.connections(sea, REQUEST, ACROSS, noContragent));
        assertEquals(Set.of(300), ids(single.connections(sea, REQUEST, ACROSS, allPresent)));
    }

    @Test
    void bindsRailToDestinationAndPlaceAcrossFromDropOffBranch() {
        RailUnit candidates = new RailUnit(RateSet.of(List.of(
                SearchFixture.rail(300).build(),
                SearchFixture.rail(301).placeTo(73).build(),
                SearchFixture.rail(302).placeAcross(215).build(),
                SearchFixture.rail(303).placeAcross(null).build())));

        assertEquals(Set.of(300), ids(candidates.connections(SEA, REQUEST, ACROSS, PARAMETERS)));
    }

    @Test
    void rejectsRailEndingOnTheBuildDayFromALaterBuildMoment() {
        ZonedDateTime later = BUILD.atTime(16, 54).atZone(SearchFixture.ZONE);
        SearchParameters moment = SearchFixture.parameters(later);
        RailUnit candidates = new RailUnit(RateSet.of(List.of(
                SearchFixture.rail(300).dates(LocalDate.of(2024, 4, 1), BUILD).build(),
                SearchFixture.rail(301).dates(LocalDate.of(2024, 4, 1),
                        LocalDate.of(2024, 4, 6)).build())));

        assertEquals(Set.of(301), ids(candidates.connections(SEA, REQUEST, ACROSS, moment)));
    }

    private static Set<Integer> ids(List<Rate> rates) {
        return rates.stream().map(Rate::id).collect(Collectors.toSet());
    }
}
