package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * SOC Rent catalog of the TASK-003 slice. Read-only after publication.
 *
 * <p>A rent matches a Sea/Rail pair by its own direction, equipment, normalized alarm, the fixed
 * transporter 12254, type 996 and the inclusive period around the pair end. Rent external points,
 * {@code place_across} and commercial parties are not part of the active predicate.
 */
public class RentUnit {

    static final int RENT_TRANSPORTER = 12254;

    private final Map<Long, List<Rate>> byDirection;

    public RentUnit(RateSet rates) {
        Objects.requireNonNull(rates, "rates");
        Map<Long, List<Rate>> grouped = new HashMap<>();
        for (Rate rate : rates.rates()) {
            grouped.computeIfAbsent(directionKey(rate.placeFrom(), rate.placeTo()),
                    key -> new ArrayList<>()).add(rate);
        }
        Map<Long, List<Rate>> immutable = new HashMap<>();
        grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
        this.byDirection = Map.copyOf(immutable);
    }

    /**
     * Static Rent candidates for the requested whole-route direction and equipment. Rent is looked
     * up by the base places and equipment before any transport leg is searched.
     */
    public List<Rate> direction(SearchRequest request) {
        return direction(request.placeFrom(), request.placeTo(), request.unitType());
    }

    /**
     * Pair-dependent Rent applicability over the already selected direction candidates: the pair end
     * must fall into the inclusive Rent period and the normalized alarms must agree.
     */
    public List<Rate> matching(List<Rate> candidates, Rate sea, Rate rail) {
        if (sea.dateTo() == null || rail.dateTo() == null) {
            return List.of();
        }
        LocalDate pairEnd = min(sea.dateTo(), rail.dateTo());
        int pairAlarm = RateSupport.normalized(sea.isAlarm());
        SearchCounters.Stage stage = SearchCounters.operationsStage();
        return candidates.stream()
                .peek(rate -> stage.examined())
                .filter(rate -> RateSupport.normalized(rate.isAlarm()) == pairAlarm)
                .filter(rate -> rate.dateFrom() != null && rate.dateTo() != null)
                .filter(rate -> !pairEnd.isBefore(rate.dateFrom())
                        && !pairEnd.isAfter(rate.dateTo()))
                .peek(rate -> stage.passed())
                .toList();
    }

    /** All matching Rent rows for the pair; zero, one or several in source order. */
    public List<Rate> matching(Rate sea, Rate rail) {
        return matching(direction(sea.placeFrom(), rail.placeTo(), sea.unitType()), sea, rail);
    }

    private List<Rate> direction(int placeFrom, int placeTo, int unitType) {
        SearchCounters.Stage stage = SearchCounters.operationsStage();
        return byDirection.getOrDefault(directionKey(placeFrom, placeTo), List.of()).stream()
                .peek(rate -> stage.examined())
                .filter(rate -> rate.deliveryType() == Rate.RENT)
                .filter(rate -> Objects.equals(rate.transporterId(), RENT_TRANSPORTER))
                .filter(rate -> rate.unitType() == unitType)
                .peek(rate -> stage.passed())
                .toList();
    }

    private static long directionKey(int from, int to) {
        return ((long) from << 32) ^ (to & 0xffffffffL);
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
