package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Drop Off catalog of the TASK-002 slice. Read-only after publication.
 *
 * <p>The catalog starts the reverse branch at the requested destination, independently of Sea.
 * Sea-compatible tuples are then selected by original parties, equipment and alarm, and Rail is
 * bound by their {@code place_across} values before the pair end closes the operation period.
 */
public class DropOffUnit {

    private final RateSet rates;

    public DropOffUnit(RateSet rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    /** Reverse branch entry point: Drop Off rows available from the requested destination. */
    public List<Rate> atDestination(SearchRequest request, SearchParameters parameters) {
        return operationsAt(request.placeTo(), parameters);
    }

    /** Drop Off rows available at one place, independent of the branch that anchors them. */
    List<Rate> operationsAt(int placeTo, SearchParameters parameters) {
        SearchCounters.Stage stage = SearchCounters.operationsStage();
        return rates.withPlaceTo(placeTo).stream()
                .peek(rate -> stage.examined())
                .filter(rate -> rate.deliveryType() == parameters.dropOffDeliveryType())
                .peek(rate -> stage.passed())
                .toList();
    }

    /**
     * M-05: tuples compatible with the Sea candidate by the original charterer and transporter,
     * equipment and normalized alarm. A missing Sea party is not a value: SQL equality of two NULLs
     * is not TRUE, so such a tuple is never compatible.
     */
    public List<Rate> compatibleWith(Rate sea, List<Rate> destinationRates) {
        SearchCounters.Stage stage = SearchCounters.operationsStage();
        return destinationRates.stream()
                .peek(rate -> stage.examined())
                .filter(rate -> compatible(sea, rate))
                .peek(rate -> stage.passed())
                .toList();
    }

    /**
     * M-05: all Drop Off IDs for the Rail {@code place_across} where the pair end lies inside the
     * inclusive Drop Off period. Place of departure and external points of Drop Off are
     * deliberately not compared: the active SQL predicate does not contain them.
     */
    public Set<Integer> matching(Rate sea, Rate rail, List<Rate> compatibleRates) {
        if (sea.dateTo() == null || rail.dateTo() == null || rail.placeAcross() == null) {
            return Set.of();
        }
        LocalDate pairEnd = min(sea.dateTo(), rail.dateTo());
        Set<Integer> result = new TreeSet<>();
        SearchCounters.Stage stage = SearchCounters.operationsStage();
        for (Rate dropOff : compatibleRates) {
            stage.examined();
            if (!compatible(sea, dropOff)) {
                continue;
            }
            if (dropOff.placeAcross() == null
                    || !dropOff.placeAcross().equals(rail.placeAcross())) {
                continue;
            }
            if (dropOff.dateFrom() == null || dropOff.dateTo() == null
                    || pairEnd.isBefore(dropOff.dateFrom()) || pairEnd.isAfter(dropOff.dateTo())) {
                continue;
            }
            if (result.add(dropOff.id())) {
                stage.passed();
            }
        }
        return result.isEmpty() ? Set.of() : Set.copyOf(result);
    }

    private static boolean compatible(Rate sea, Rate dropOff) {
        return dropOff.unitType() == sea.unitType()
                && RateSupport.normalized(dropOff.isAlarm())
                        == RateSupport.normalized(sea.isAlarm())
                && sea.chartererId() != null && sea.chartererId().equals(dropOff.chartererId())
                && sea.transporterId() != null
                && sea.transporterId().equals(dropOff.transporterId());
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
