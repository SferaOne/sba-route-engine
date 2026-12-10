package com.sba.routeengine.search;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JointSearchOrchestratorTest {

    private static final LocalDate BUILD = LocalDate.of(2024, 4, 5);
    private static final SearchRequest REQUEST = new SearchRequest(2, 2, 72, 8);
    private static final SearchParameters PARAMETERS = SearchFixture.parameters(BUILD);

    @Test
    void keepsAllFiveTopologiesAndTheirOperations() {
        Rate direct = SearchFixture.rate(100, 952, 2, 72).ext(2, 4581).build();
        Rate endToEnd = SearchFixture.rate(101, 519, 2, 72).ext(2, 4581).build();
        Rate sea = SearchFixture.sea(200).build();
        Rate rail = SearchFixture.rail(300).build();
        Rate railDropOff = SearchFixture.dropOff(400).build();
        Rate socSea = SearchFixture.socSea(500).build();
        Rate rent = SearchFixture.rent(600).build();
        Rate road = SearchFixture.rate(700, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).build();
        Rate roadDropOff = SearchFixture.dropOff(800).placeTo(214).placeAcross(214).build();

        List<RouteCandidate> actual = joint(
                RateSet.of(List.of(direct, endToEnd)),
                RateSet.of(List.of(sea)),
                RateSet.of(List.of(rail)),
                RateSet.of(List.of(railDropOff, roadDropOff)),
                RateSet.of(List.of(socSea)),
                RateSet.of(List.of(rent)),
                RateSet.of(List.of(road))).search(REQUEST, PARAMETERS);

        List<RouteCandidate> expected = List.of(
                candidate(List.of(952), List.of(100), "f899139df5e1059396431415e770c6dd",
                        2, 72, null, Set.of()),
                candidate(List.of(519), List.of(101), "38b3eff8baf56627478ec76a704e9b52",
                        2, 72, null, Set.of()),
                candidate(List.of(215, 214), List.of(200, 300),
                        "a4bfdfc899c5cef7ec60e82e30470d3a", 2, 72, null, Set.of(400)),
                candidate(List.of(995, 214), List.of(500, 300),
                        "7374f77ef20e2c983464b851011f38ca", 2, 72, null, Set.of(600)),
                candidate(List.of(215, 1222), List.of(200, 700),
                        "f6df22f82c8d3d026c47804f70e9a8e9", 2, 72, 214, Set.of(800)));

        assertEquals(multiset(expected), multiset(actual));
        assertEquals(5, actual.size());
        assertEquals(5, actual.stream().map(RouteCandidate::key).distinct().count());
    }

    @Test
    void keepsCandidatesWithTheSameDirectionAndDoesNotMixTheirOperations() {
        Rate direct = SearchFixture.rate(100, 952, 2, 72).ext(2, 4581).build();
        Rate firstSea = SearchFixture.sea(201).build();
        Rate secondSea = SearchFixture.sea(202).parties(11712, 11712).build();
        Rate firstRoad = SearchFixture.rate(700, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).build();
        Rate secondRoad = SearchFixture.rate(701, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).parties(11712, 11712).build();
        Rate firstOperation = SearchFixture.dropOff(800).placeTo(214).placeAcross(214).build();
        Rate secondOperation = SearchFixture.dropOff(801).placeTo(214).placeAcross(214)
                .parties(11712, 11712).build();

        List<RouteCandidate> actual = joint(
                RateSet.of(List.of(direct)),
                RateSet.of(List.of(firstSea, secondSea)),
                RateSet.of(List.of()),
                RateSet.of(List.of(firstOperation, secondOperation)),
                RateSet.of(List.of()),
                RateSet.of(List.of()),
                RateSet.of(List.of(firstRoad, secondRoad))).search(REQUEST, PARAMETERS);

        List<RouteCandidate> expected = List.of(
                candidate(List.of(952), List.of(100), "f899139df5e1059396431415e770c6dd",
                        2, 72, null, Set.of()),
                candidate(List.of(215, 1222), List.of(201, 700),
                        "3cb50f65198b30b66efcd3999d167b20", 2, 72, 214, Set.of(800)),
                candidate(List.of(215, 1222), List.of(202, 701),
                        "bc8024c414308e2e4fd3be5c51b5c0ef", 2, 72, 214, Set.of(801)));

        assertEquals(multiset(expected), multiset(actual));
    }

    @Test
    void loadsNullStartDateOfBothSingleTypesAndKeepsItThroughJointSearch(@TempDir Path temp)
            throws IOException {
        Path csv = temp.resolve("singles.csv");
        Files.writeString(csv, """
                "id";"date_from";"date_to";"place_from";"place_to";"delivery_type";"unit_type";"charterer_id";"transporter_id";"place_across";"place_from_ext_id";"place_to_ext_id";"is_alarm";"condition_id"
                900;;2024-04-30;2;72;952;8;8332;13384;72;2;4581;0;
                901;;2024-04-15;2;72;519;8;8332;13384;72;2;4581;0;
                """);
        RateSet singles = RateCsvLoader.load(csv, RateCsvLoader.sha256(csv),
                MissingColumns.of(0, false, 0));
        assertNull(singles.rates().get(0).dateFrom());
        assertNull(singles.rates().get(1).dateFrom());

        List<RouteCandidate> actual = joint(
                singles,
                RateSet.of(List.of()), RateSet.of(List.of()), RateSet.of(List.of()),
                RateSet.of(List.of()), RateSet.of(List.of()), RateSet.of(List.of()))
                .search(REQUEST, PARAMETERS);

        assertEquals(2, actual.size());
        Map<Integer, RouteCandidate> byId = actual.stream().collect(Collectors.toMap(
                candidate -> candidate.rateIds().get(0), Function.identity()));
        assertNull(byId.get(900).dateFrom());
        assertEquals(LocalDate.of(2024, 4, 30), byId.get(900).dateTo());
        assertNull(byId.get(901).dateFrom());
        assertEquals(LocalDate.of(2024, 4, 15), byId.get(901).dateTo());
    }

    @Test
    void excludesSeaWithoutChartererInBothPairUnitsWithoutFailing() {
        Rate seaWithoutCharterer = SearchFixture.sea(200).parties(null, 11711).build();
        Rate rail = SearchFixture.rail(300).build();
        Rate road = SearchFixture.rate(700, 1222, 214, 72).ext(0, 194)
                .placeAcross(214).parties(9169, 11711).build();
        Rate roadOperation = SearchFixture.dropOff(800).placeTo(214).placeAcross(214).build();

        RailUnit railUnit = new RailUnit(RateSet.of(List.of(rail)));
        RoadUnit roadUnit = new RoadUnit(RateSet.of(List.of(road)),
                new DropOffUnit(RateSet.of(List.of(roadOperation))));

        assertTrue(railUnit.connections(seaWithoutCharterer, REQUEST, PARAMETERS).isEmpty());
        assertTrue(roadUnit.connections(seaWithoutCharterer, REQUEST, PARAMETERS).isEmpty());

        List<RouteCandidate> actual = joint(
                RateSet.of(List.of()),
                RateSet.of(List.of(seaWithoutCharterer)), RateSet.of(List.of(rail)),
                RateSet.of(List.of(roadOperation)), RateSet.of(List.of()),
                RateSet.of(List.of()), RateSet.of(List.of(road))).search(REQUEST, PARAMETERS);
        assertTrue(actual.isEmpty());
    }

    @Test
    void keepsJointInputInternalToTheSearchPackage() throws Exception {
        assertFalse(Modifier.isPublic(JointSearchOrchestrator.class.getModifiers()));
        assertFalse(Modifier.isPublic(RouteCandidate.class.getModifiers()));
        assertFalse(Modifier.isPublic(RoadUnit.class.getModifiers()));
        assertFalse(Modifier.isPublic(RoadConnection.class.getModifiers()));
        assertFalse(Modifier.isPublic(SingleRateUnit.class.getModifiers()));
        assertFalse(Modifier.isPublic(DropOffUnit.class
                .getDeclaredMethod("operationsAt", int.class, SearchParameters.class)
                .getModifiers()));
    }

    private static RouteCandidate candidate(List<Integer> types, List<Integer> ids, String key,
            int placeFrom, int placeTo, Integer operationPlace, Set<Integer> operations) {
        return new RouteCandidate(types, ids, key, placeFrom, placeTo,
                LocalDate.of(2024, 4, 1), LocalDate.of(2024, 4, 30), operations, operationPlace);
    }

    private static JointSearchOrchestrator joint(RateSet singles, RateSet sea, RateSet rail,
            RateSet dropOff, RateSet soc, RateSet rent, RateSet road) {
        DropOffUnit dropOffUnit = new DropOffUnit(dropOff);
        return new JointSearchOrchestrator(
                new SearchOrchestrator(new SeaUnit(sea), new RailUnit(rail), dropOffUnit),
                new SocSearchOrchestrator(new SeaUnit(soc), new RailUnit(rail), new RentUnit(rent)),
                new SeaUnit(sea), new SingleRateUnit(singles), new RoadUnit(road, dropOffUnit));
    }

    private static Map<RouteCandidate, Long> multiset(List<RouteCandidate> candidates) {
        return candidates.stream().collect(Collectors.groupingBy(Function.identity(),
                Collectors.counting()));
    }
}
