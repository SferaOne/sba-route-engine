package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoadUnitTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final SearchRequest REQUEST = new SearchRequest(2, null, 72, 8);
    private static final SearchParameters PARAMETERS = SearchFixture.parameters(BUILD);

    @Test
    void linksSeaToRoadAndTheOperationAtTheRoadOrigin() {
        Rate sea = sea();
        Rate road = road();
        Rate operation = operation();

        List<RoadConnection> connections = connections(sea, road, operation);

        assertEquals(1, connections.size());
        RoadConnection connection = connections.get(0);
        assertEquals(road, connection.road());
        assertEquals(Set.of(300), connection.dropOffIds());

        RouteCandidate candidate = RouteCandidate.seaRoad(sea, connection);
        assertEquals(List.of(215, 1222), candidate.deliveryTypes());
        assertEquals(List.of(1, 100), candidate.rateIds());
        assertEquals("29fb5976641d6eb2d42a91821cd1e0a2", candidate.key());
        assertEquals(2, candidate.placeFrom());
        assertEquals(72, candidate.placeTo());
        assertEquals(LocalDate.of(2024, 4, 1), candidate.dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), candidate.dateTo());
        assertEquals(Set.of(300), candidate.operationIds());
        assertEquals(214, candidate.operationPlace());
        assertEquals(214, road.placeFrom());
        assertEquals(72, road.placeTo());
    }

    @Test
    void rejectsOtherEquipmentAlarmAndExternalJoin() {
        Rate sea = sea();
        assertTrue(connections(sea, road(), operation()).isEmpty() == false);

        assertTrue(connections(sea, SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).unit(9).build(), operation()).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).alarm(1).build(),
                road(), operation()).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).alarm(null).build(),
                road(), operation()).isEmpty() == false);
        assertTrue(connections(sea, SearchFixture.rate(100, 1222, 214, 72).ext(1, 194)
                .placeAcross(214).build(), operation()).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(null, 0).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(null, 194).placeAcross(214).build(),
                operation()).isEmpty() == false);
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(3, 194).placeAcross(214).build(),
                operation()).isEmpty());
    }

    @Test
    void requiresRoadDestinationReferenceRows() {
        Rate road = road();
        Rate operation = operation();
        assertTrue(connections(sea(), road, operation,
                directories(Set.of(72), Set.of(194), Set.of(11711))).isEmpty() == false);
        assertTrue(connections(sea(), road, operation,
                directories(Set.of(), Set.of(194), Set.of(11711))).isEmpty());
        assertTrue(connections(sea(), road, operation,
                directories(Set.of(72), Set.of(), Set.of(11711))).isEmpty());
        assertTrue(connections(sea(), SearchFixture.rate(100, 1222, 214, 72).ext(0, null)
                .placeAcross(214).parties(11711, 201).build(), operation,
                directories(Set.of(72), Set.of(194), Set.of(11711, 201))).isEmpty());
        assertTrue(connections(sea(), SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).parties(11711, 201).build(), operation,
                directories(Set.of(72), Set.of(194), Set.of(11711))).isEmpty());
        assertTrue(connections(sea(), SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).parties(11711, 201).build(), operation,
                directories(Set.of(72), Set.of(194), Set.of(11711, 201))).isEmpty() == false);
    }

    @Test
    void appliesTheChartererCheckAtPlace58AndTheAgentSubstitution() {
        Rate at58 = SearchFixture.sea(1).placeTo(58).ext(2, 0).build();
        Rate roadAt58 = SearchFixture.rate(100, 1222, 58, 72).ext(0, 194)
                .placeAcross(58).parties(999, 11711).build();
        Rate operationAt58 = SearchFixture.dropOff(300).placeTo(58).placeAcross(58).build();

        assertTrue(connections(at58, roadAt58, operationAt58).isEmpty());
        assertTrue(connections(at58, SearchFixture.rate(100, 1222, 58, 72).ext(0, 194)
                .placeAcross(58).parties(11711, 11711).build(), operationAt58).isEmpty() == false);

        Rate agentSea = SearchFixture.sea(1).placeTo(214).ext(2, 0).agent(true, 99).build();
        assertTrue(connections(agentSea, SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).parties(8332, 11711).build(), operation()).isEmpty() == false);
        assertTrue(connections(agentSea, road(), operation()).isEmpty());
        assertTrue(connections(agentSea, SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).parties(8332, 11711).build(),
                SearchFixture.dropOff(300).placeTo(214).placeAcross(214)
                        .parties(8332, 11711).build()).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).agent(false, 99).build(),
                road(), operation()).isEmpty() == false);
    }

    @Test
    void appliesNakOnlyWhenTheRoadClientIsSetAndTheSeaChartererIsListed() {
        SearchParameters nak = parameters(Set.of(11711));
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).client(0).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(0, 194).placeAcross(214).client(5).build(),
                operation(), nak).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).client(5).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(0, 194).placeAcross(214).client(5).build(),
                operation(), nak).isEmpty() == false);
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).client(5).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(0, 194).placeAcross(214).client(0).build(),
                operation(), nak).isEmpty() == false);
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).client(5).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(0, 194).placeAcross(214).client(5).build(),
                operation(), parameters(Set.of(999))).isEmpty() == false);
    }

    @Test
    void requiresTheRoadCutOffAndAStrictPairInterval() {
        Rate operation = operation();
        assertTrue(connections(sea(), SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 1), BUILD).build(),
                operation).isEmpty());
        assertTrue(connections(sea(), SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 1), BUILD.plusDays(1)).build(),
                operation).isEmpty() == false);

        Rate shortSea = SearchFixture.sea(1).placeTo(214).ext(2, 0)
                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10)).build();
        assertTrue(connections(shortSea, SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 4, 30)).build(),
                operation).isEmpty());
        assertTrue(connections(shortSea, SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 9), LocalDate.of(2024, 4, 30)).build(),
                operation).isEmpty() == false);

        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0)
                .dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 4, 30)).build(),
                SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                        .placeAcross(214).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10))
                        .build(), operation).isEmpty());
    }

    @Test
    void requiresTheOperationAtTheRoadOriginWithAllOriginalSeaConstraints() {
        Rate sea = sea();
        Rate road = road();
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(72)
                .placeAcross(214).build()).isEmpty());
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(215).build()).isEmpty());
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).unit(9).build()).isEmpty());
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).alarm(1).build()).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0).alarm(null).build(),
                road, SearchFixture.dropOff(300).placeTo(214).placeAcross(214).alarm(0).build())
                .isEmpty() == false);
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).parties(999, 11711).build()).isEmpty());
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).parties(11711, 999).build()).isEmpty());
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).placeFrom(999).ext(999, 999).build()).isEmpty() == false);
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(null).build()).isEmpty());
    }

    @Test
    void checksBothInclusiveDropOffBoundariesAndIgnoresTheDropOffOwnOrigin() {
        Rate sea = SearchFixture.sea(1).placeTo(214).ext(2, 0)
                .dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10)).build();
        Rate road = SearchFixture.rate(100, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30)).build();

        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 10), LocalDate.of(2024, 4, 20))
                .build()).isEmpty() == false);
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 10))
                .build()).isEmpty() == false);
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 11), LocalDate.of(2024, 4, 20))
                .build()).isEmpty());
        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).dates(LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 9))
                .build()).isEmpty());

        assertTrue(connections(sea, road, SearchFixture.dropOff(300).placeTo(214)
                .placeAcross(214).placeFrom(999).ext(999, 999).build()).isEmpty() == false);
    }

    @Test
    void keepsEveryAllowedOperationAndDoesNotMixConstraints() {
        Rate sea = sea();
        Rate road = road();
        Rate first = SearchFixture.dropOff(300).placeTo(214).placeAcross(214).build();
        Rate second = SearchFixture.dropOff(301).placeTo(214).placeAcross(214)
                .dates(LocalDate.of(2024, 4, 2), LocalDate.of(2024, 4, 30)).build();

        List<RoadConnection> multiple = connections(sea, road, first, second);
        assertEquals(1, multiple.size());
        assertEquals(Set.of(300, 301), multiple.get(0).dropOffIds());

        Rate wrongParty = SearchFixture.dropOff(302).placeTo(214).placeAcross(214)
                .parties(999, 11711).build();
        Rate wrongPlace = SearchFixture.dropOff(303).placeTo(72).placeAcross(214).build();
        assertTrue(connections(sea, road, wrongParty, wrongPlace).isEmpty());
    }

    @Test
    void excludesAPairWithoutAnyOperationAndRequiresSeaDatesAndDestination() {
        Rate sea = sea();
        Rate road = road();
        assertTrue(connections(sea, road).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0)
                .dates(null, LocalDate.of(2024, 4, 30)).build(), road, operation()).isEmpty());
        assertTrue(connections(SearchFixture.sea(1).placeTo(214).ext(2, 0)
                .dates(LocalDate.of(2024, 4, 1), null).build(), road, operation()).isEmpty());
        assertTrue(connections(sea, SearchFixture.rate(100, 1222, 214, 85).ext(0, 85)
                .placeAcross(214).build(), operation()).isEmpty());
        assertTrue(connections(sea, SearchFixture.rate(100, 1222, 214, 85).ext(0, 85)
                .placeAcross(214).build(), operation(), new SearchRequest(2, null, 85, 8))
                .isEmpty() == false);
    }

    private static Rate sea() {
        return SearchFixture.sea(1).placeTo(214).ext(2, 0).build();
    }

    private static Rate road() {
        return SearchFixture.rate(100, 1222, 214, 72).ext(0, 194).placeAcross(214).build();
    }

    private static Rate operation() {
        return SearchFixture.dropOff(300).placeTo(214).placeAcross(214).build();
    }

    private static List<RoadConnection> connections(Rate sea, Rate road, Rate... operations) {
        return connections(sea, road, operations, PARAMETERS);
    }

    private static List<RoadConnection> connections(Rate sea, Rate road, Rate[] operations,
            SearchParameters parameters) {
        return connections(sea, road, operations, REQUEST, parameters);
    }

    private static List<RoadConnection> connections(Rate sea, Rate road, Rate[] operations,
            SearchRequest request, SearchParameters parameters) {
        return new RoadUnit(RateSet.of(List.of(road)),
                new DropOffUnit(RateSet.of(List.of(operations))))
                .connections(sea, request, parameters);
    }

    private static List<RoadConnection> connections(Rate sea, Rate road, Rate operation,
            SearchParameters parameters) {
        return connections(sea, road, new Rate[] {operation}, parameters);
    }

    private static List<RoadConnection> connections(Rate sea, Rate road, Rate operation,
            SearchRequest request) {
        return connections(sea, road, new Rate[] {operation}, request, PARAMETERS);
    }

    private static SearchParameters parameters(Set<Integer> nak) {
        return new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE), 259, 8332, nak,
                ReferenceDirectories.assumeComplete());
    }

    private static SearchParameters directories(Set<Integer> places, Set<Integer> points,
            Set<Integer> contragents) {
        return new SearchParameters(BUILD.atStartOfDay(SearchFixture.ZONE), 259, 8332, Set.of(),
                ReferenceDirectories.of(places, points, contragents));
    }
}
