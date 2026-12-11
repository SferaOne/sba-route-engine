package com.sba.routeengine.search;

import java.util.List;
import java.util.Objects;

/**
 * Local owner of the TASK-004 single topologies 952 and 519.
 *
 * <p>ALT-01: both base places, equipment and the optional external origin point match the request;
 * the ends differ; the rate end raised to midnight in the build zone is not before the build moment.
 * The requested type distinguishes the two topologies, so the same direction stays separate.
 */
class SingleRateUnit {

    private final RateSet rates;

    SingleRateUnit(RateSet rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    /** ALT-01 roots of one requested single delivery type. */
    List<Rate> roots(int deliveryType, SearchRequest request, SearchParameters parameters) {
        SearchCounters.Stage stage = SearchCounters.rootsStage();
        return rates.withPlaceFrom(request.placeFrom()).stream()
                .peek(rate -> stage.examined())
                .filter(rate -> rate.deliveryType() == deliveryType)
                .filter(rate -> rate.placeTo() == request.placeTo())
                .filter(rate -> rate.unitType() == request.unitType())
                .filter(rate -> request.placeFromExtId() == null
                        || request.placeFromExtId().equals(SeaUnit.normalized(rate.placeFromExtId())))
                .filter(rate -> rate.placeFrom() != rate.placeTo())
                .filter(rate -> rate.dateTo() != null
                        && parameters.rootEndAtOrAfterBuildMoment(rate.dateTo()))
                .peek(rate -> stage.passed())
                .toList();
    }
}
