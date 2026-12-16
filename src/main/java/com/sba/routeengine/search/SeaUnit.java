package com.sba.routeengine.search;

import java.util.List;
import java.util.Objects;

/**
 * Sea owner of the search slices. Root selection only reads this working set.
 *
 * <p>The same M-01 root predicates apply to the TASK-002 Sea type 215 and the TASK-003 SOC Sea type
 * 995; only the requested delivery type differs.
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
        return roots(Rate.SEA, request, parameters);
    }

    /**
     * M-01 for an explicit root delivery type: requested origin, equipment and external point when
     * the request has one, different ends, and {@code date_to >= build date}.
     */
    public List<Rate> roots(int deliveryType, SearchRequest request, SearchParameters parameters) {
        SearchCounters.Stage stage = SearchCounters.rootsStage();
        return RateSupport.rootCandidates(rates, deliveryType, request, parameters, stage)
                .peek(rate -> stage.passed())
                .toList();
    }
}
