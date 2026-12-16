package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Local owner of the TASK-004 Sea 215 → Road 1222 continuation.
 *
 * <p>ALT-02: the Sea root keeps its M-01 contract. Road starts where Sea ends, with the same
 * equipment, normalized alarm and normalized external point, and delivers to the requested place.
 * The Road destination and parties must exist; its end is strictly after the build date and the Sea
 * start, the pair interval is strict, and its charterer equals the effective Sea charterer. The
 * place-58 exception belongs to Rail only, so it is not applied here. ALT-03 then requires a Drop
 * Off operation at the Road origin with the original Sea parties and equipment, a matching
 * {@code place_across}, alarm and inclusive period; a pair without one is excluded.
 */
class RoadUnit {

    private final RateSet rates;
    private final DropOffUnit dropOff;

    RoadUnit(RateSet rates, DropOffUnit dropOff) {
        this.rates = Objects.requireNonNull(rates, "rates");
        this.dropOff = Objects.requireNonNull(dropOff, "dropOff");
    }

    /** Every Road continuation of one Sea root with its admissible Drop Off operations. */
    List<RoadConnection> connections(Rate sea, SearchRequest request,
            SearchParameters parameters) {
        if (sea.dateFrom() == null || sea.dateTo() == null) {
            return List.of();
        }
        List<RoadConnection> result = new ArrayList<>();
        SearchCounters.Stage stage = SearchCounters.continuationsStage();
        for (Rate road : rates.withPlaceFrom(sea.placeTo())) {
            stage.examined();
            if (!joins(sea, road, request, parameters)) {
                continue;
            }
            stage.passed();
            SearchCounters.mergeAttempt();
            Set<Integer> dropOffIds = dropOff.matching(sea, road,
                    dropOff.operationsAt(road.placeFrom(), parameters));
            if (dropOffIds.isEmpty()) {
                SearchCounters.mergeRejected();
                continue;
            }
            SearchCounters.candidate();
            result.add(new RoadConnection(road, dropOffIds));
        }
        return List.copyOf(result);
    }

    private static boolean joins(Rate sea, Rate road, SearchRequest request,
            SearchParameters parameters) {
        return road.deliveryType() == Rate.ROAD
                && road.placeFrom() == sea.placeTo()
                && road.unitType() == sea.unitType()
                && RateSupport.normalized(road.isAlarm()) == RateSupport.normalized(sea.isAlarm())
                && RateSupport.normalized(sea.placeToExtId())
                        == RateSupport.normalized(road.placeFromExtId())
                && road.placeTo() == request.placeTo()
                && hasDestinationDirectories(road, parameters)
                && road.dateFrom() != null && road.dateTo() != null
                && road.dateTo().isAfter(sea.dateFrom())
                && road.dateTo().isAfter(parameters.buildDate())
                && max(sea.dateFrom(), road.dateFrom())
                        .isBefore(min(sea.dateTo(), road.dateTo()))
                && chartererMatches(sea, road, parameters)
                && nakClientMatches(sea, road, parameters);
    }

    private static boolean hasDestinationDirectories(Rate road, SearchParameters parameters) {
        return parameters.directories().hasPlace(road.placeTo())
                && parameters.directories().hasPoint(road.placeToExtId())
                && parameters.directories().hasContragent(road.chartererId())
                && parameters.directories().hasContragent(road.transporterId());
    }

    private static boolean chartererMatches(Rate sea, Rate road, SearchParameters parameters) {
        Integer effective = sea.isAgent() && Objects.equals(sea.conditionId(), 99)
                ? Integer.valueOf(parameters.agentChartererId())
                : sea.chartererId();
        return effective != null && effective.equals(road.chartererId());
    }

    private static boolean nakClientMatches(Rate sea, Rate road, SearchParameters parameters) {
        if (road.clientId() != null && road.clientId() != 0
                && sea.chartererId() != null
                && parameters.fullNakCharterers().contains(sea.chartererId())) {
            return RateSupport.normalized(sea.clientId()) == RateSupport.normalized(road.clientId());
        }
        return true;
    }

    private static LocalDate max(LocalDate left, LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
