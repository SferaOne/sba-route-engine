package com.sba.routeengine.search;

import java.util.List;
import java.util.Objects;

/**
 * Sea owner of the TASK-002 slice. Root selection only reads this working set.
 */
public class SeaUnit {

    private final RateSet rates;

    public SeaUnit(RateSet rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    /**
     * M-01: root type 215, requested origin, equipment and external point when the request has one,
     * different ends, and {@code date_to >= build date}.
     */
    public List<Rate> roots(SearchRequest request, SearchParameters parameters) {
        return rates.withPlaceFrom(request.placeFrom()).stream()
                .filter(rate -> rate.deliveryType() == Rate.SEA)
                .filter(rate -> rate.unitType() == request.unitType())
                .filter(rate -> request.placeFromExtId() == null
                        || request.placeFromExtId().equals(normalized(rate.placeFromExtId())))
                .filter(rate -> rate.placeFrom() != rate.placeTo())
                .filter(rate -> rate.dateTo() != null
                        && parameters.rootEndAtOrAfterBuildMoment(rate.dateTo()))
                .toList();
    }

    static int normalized(Integer value) {
        return value == null ? 0 : value;
    }
}
