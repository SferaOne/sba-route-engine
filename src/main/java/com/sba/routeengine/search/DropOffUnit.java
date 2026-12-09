package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Drop Off catalog of the TASK-002 slice. Read-only after publication.
 */
public class DropOffUnit {

    private final RateSet rates;

    public DropOffUnit(RateSet rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    /**
     * M-05: all Drop Off IDs for the Sea parties, Rail destination and external point, equipment and
     * normalized alarm, where the pair end lies inside the inclusive Drop Off period.
     *
     * <p>Place of departure and external points of Drop Off are deliberately not compared: the
     * active SQL predicate does not contain them.
     */
    public Set<Integer> matching(Rate sea, Rate rail, SearchParameters parameters) {
        if (sea.dateTo() == null || rail.dateTo() == null || rail.placeAcross() == null) {
            return Set.of();
        }
        LocalDate pairEnd = min(sea.dateTo(), rail.dateTo());
        Set<Integer> result = new TreeSet<>();
        for (Rate dropOff : rates.withPlaceTo(rail.placeTo())) {
            if (dropOff.deliveryType() != parameters.dropOffDeliveryType()
                    || dropOff.unitType() != sea.unitType()) {
                continue;
            }
            if (!Objects.equals(sea.chartererId(), dropOff.chartererId())
                    || !Objects.equals(sea.transporterId(), dropOff.transporterId())) {
                continue;
            }
            if (dropOff.placeAcross() == null
                    || !dropOff.placeAcross().equals(rail.placeAcross())) {
                continue;
            }
            if (SeaUnit.normalized(dropOff.isAlarm()) != SeaUnit.normalized(sea.isAlarm())) {
                continue;
            }
            if (dropOff.dateFrom() == null || dropOff.dateTo() == null
                    || pairEnd.isBefore(dropOff.dateFrom()) || pairEnd.isAfter(dropOff.dateTo())) {
                continue;
            }
            result.add(dropOff.id());
        }
        return result.isEmpty() ? Set.of() : Set.copyOf(result);
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
