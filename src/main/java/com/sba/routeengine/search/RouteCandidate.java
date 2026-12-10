package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Joint intermediate result of the five TASK-004 topologies.
 *
 * <p>ALT-05: identity is the ordered sequence of source delivery types and rate IDs. Base places and
 * equipment do not merge variants. The operation contract of each branch is preserved: Drop Off IDs
 * for Sea → Rail and Sea → Road, the Rent ID for SOC Sea → Rail, and no operation for 952 and 519.
 * The Road branch additionally exposes its operation place, the Road origin.
 *
 * @param deliveryTypes ordered source delivery types
 * @param rateIds       ordered source rate IDs
 * @param key           tree identity: {@code MD5(id)} or {@code MD5("firstId,secondId")}
 * @param placeFrom     candidate origin
 * @param placeTo       candidate delivery place
 * @param dateFrom      candidate period start
 * @param dateTo        candidate period end
 * @param operationIds  operations admitted for this candidate
 * @param operationPlace operation place, only for Sea → Road
 */
public record RouteCandidate(
        List<Integer> deliveryTypes,
        List<Integer> rateIds,
        String key,
        int placeFrom,
        int placeTo,
        LocalDate dateFrom,
        LocalDate dateTo,
        Set<Integer> operationIds,
        Integer operationPlace) {

    public RouteCandidate {
        Objects.requireNonNull(deliveryTypes, "deliveryTypes");
        Objects.requireNonNull(rateIds, "rateIds");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(dateFrom, "dateFrom");
        Objects.requireNonNull(dateTo, "dateTo");
        Objects.requireNonNull(operationIds, "operationIds");
        if (deliveryTypes.isEmpty() || deliveryTypes.size() != rateIds.size()) {
            throw new IllegalArgumentException("Delivery types and rate IDs must pair up");
        }
        deliveryTypes = List.copyOf(deliveryTypes);
        rateIds = List.copyOf(rateIds);
        operationIds = Set.copyOf(operationIds);
    }

    /** ALT-01/ALT-04: one source rate with no additional operation. */
    static RouteCandidate single(Rate rate) {
        return new RouteCandidate(List.of(rate.deliveryType()), List.of(rate.id()),
                Candidate.keyOf(String.valueOf(rate.id())), rate.placeFrom(), rate.placeTo(),
                rate.dateFrom(), rate.dateTo(), Set.of(), null);
    }

    /** ALT-02–04: one Sea 215 and one Road 1222 with the Drop Off operations of the pair. */
    static RouteCandidate seaRoad(Rate sea, RoadConnection connection) {
        Rate road = connection.road();
        return new RouteCandidate(List.of(Rate.SEA, Rate.ROAD), List.of(sea.id(), road.id()),
                Candidate.keyFor(sea.id(), road.id()), sea.placeFrom(), road.placeTo(),
                max(sea.dateFrom(), road.dateFrom()), min(sea.dateTo(), road.dateTo()),
                connection.dropOffIds(), road.placeFrom());
    }

    /** Accepted TASK-002 branch: Sea 215 → Rail 214 with its Drop Off operations. */
    static RouteCandidate seaRail(Candidate candidate) {
        return new RouteCandidate(List.of(Rate.SEA, Rate.RAIL),
                List.of(candidate.seaId(), candidate.railId()), candidate.key(),
                candidate.placeFrom(), candidate.placeTo(), candidate.dateFrom(),
                candidate.dateTo(), candidate.dropOffIds(), null);
    }

    /** Accepted TASK-003 branch: SOC Sea 995 → Rail 214 with its Rent operation. */
    static RouteCandidate soc(SocResult result) {
        return new RouteCandidate(List.of(Rate.SOC_SEA, Rate.RAIL),
                List.of(result.seaId(), result.railId()), result.key(),
                result.placeFrom(), result.placeTo(), result.dateFrom(), result.dateTo(),
                Set.of(result.rentId()), null);
    }

    private static LocalDate max(LocalDate left, LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
