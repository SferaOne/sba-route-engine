package com.sba.routeengine.search;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Rail owner of the search slices. It only reads the Sea candidate fields it receives.
 *
 * <p>{@link #connections(Rate, SearchRequest, SearchParameters)} is the common M-01–M-04 Sea/Rail
 * joint. The TASK-002 Drop Off branch adds its own {@code place_across} binding through the overload;
 * the TASK-003 SOC branch uses the joint without that Drop Off-specific condition.
 */
public class RailUnit {

    private static final int PLACE_WITHOUT_CHARTERER_CHECK = 58;

    private final RateSet rates;

    public RailUnit(RateSet rates) {
        this.rates = Objects.requireNonNull(rates, "rates");
    }

    /**
     * TASK-002 joint plus the {@code place_across} values admitted by the Drop Off branch.
     *
     * <p>The additional filter is part of the same Rail local stage: every row the joint returned
     * was already examined by the joint, and the passed rows are the ones left after
     * {@code place_across}.
     */
    public List<Rate> connections(Rate sea, SearchRequest request, Set<Integer> allowedPlaceAcross,
            SearchParameters parameters) {
        SearchCounters.Stage stage = SearchCounters.continuationsStage();
        long examinedBefore = stage.examinedCount();
        long passedBefore = stage.passedCount();
        List<Rate> common = joint(sea, request, parameters);
        List<Rate> accepted = common.stream()
                .filter(rate -> rate.placeAcross() != null
                        && allowedPlaceAcross.contains(rate.placeAcross()))
                .toList();
        stage.reconcile(examinedBefore, passedBefore,
                stage.examinedCount() - examinedBefore, accepted.size());
        return accepted;
    }

    /**
     * The common M-01–M-04 joint as one Rail local stage.
     *
     * <p>{@link #connections(Rate, SearchRequest, SearchParameters)} stays virtual, so an override is
     * observed. An override may return rows it never visited and may visit rows it does not return,
     * therefore the stage is reconciled with the union of both sets: each rate really inspected by
     * this call is counted once, and every returned row is an admitted continuation.
     */
    List<Rate> joint(Rate sea, SearchRequest request, SearchParameters parameters) {
        SearchCounters.Stage stage = SearchCounters.continuationsStage();
        long examinedBefore = stage.examinedCount();
        long passedBefore = stage.passedCount();
        if (getClass() == RailUnit.class) {
            // The accepted joint visits the whole bucket and returns a subset of it, so the recorded
            // delta already is the union and no trace is needed on the standard path.
            List<Rate> common = connections(sea, request, parameters);
            stage.reconcile(examinedBefore, passedBefore,
                    stage.examinedCount() - examinedBefore, common.size());
            return common;
        }
        stage.traceExamined();
        List<Rate> common;
        try {
            common = connections(sea, request, parameters);
        } catch (RuntimeException | Error failure) {
            stage.stopTrace();
            throw failure;
        }
        Set<Integer> visited = stage.stopTrace();
        long revisited = common.stream().filter(rate -> visited.contains(rate.id())).count();
        stage.reconcile(examinedBefore, passedBefore,
                visited.size() + common.size() - revisited, common.size());
        return common;
    }

    /**
     * M-01–M-04: join Sea to the next 214 by place, equipment, normalized external point and alarm;
     * bind the Rail end to the requested destination; then apply the date cut-offs, strict pair
     * interval, charterer substitution and the NAK client rule. {@code place_across} is not part of
     * this joint.
     */
    public List<Rate> connections(Rate sea, SearchRequest request, SearchParameters parameters) {
        if (sea.dateFrom() == null || sea.dateTo() == null) {
            return List.of();
        }
        SearchCounters.Stage stage = SearchCounters.continuationsStage();
        return rates.withPlaceFrom(sea.placeTo()).stream()
                .peek(stage::examined)
                .filter(rate -> rate.deliveryType() == Rate.RAIL)
                .filter(rate -> rate.unitType() == sea.unitType())
                .filter(rate -> RateSupport.normalized(rate.isAlarm())
                        == RateSupport.normalized(sea.isAlarm()))
                .filter(rate -> RateSupport.normalized(sea.placeToExtId())
                        == RateSupport.normalized(rate.placeFromExtId()))
                .filter(rate -> rate.placeTo() == request.placeTo())
                .filter(rate -> hasJoinDirectories(rate, parameters))
                .filter(rate -> rate.dateFrom() != null && rate.dateTo() != null)
                .filter(rate -> rate.dateTo().isAfter(sea.dateFrom())
                        && rate.dateTo().isAfter(parameters.buildDate()))
                .filter(rate -> max(sea.dateFrom(), rate.dateFrom())
                        .isBefore(min(sea.dateTo(), rate.dateTo())))
                .filter(rate -> chartererMatches(sea, rate, parameters))
                .filter(rate -> nakClientMatches(sea, rate, parameters))
                .peek(rate -> stage.passed())
                .toList();
    }

    private static boolean hasJoinDirectories(Rate rate, SearchParameters parameters) {
        return parameters.directories().hasPlace(rate.placeTo())
                && parameters.directories().hasPoint(rate.placeToExtId())
                && parameters.directories().hasContragent(rate.chartererId())
                && parameters.directories().hasContragent(rate.transporterId());
    }

    private static boolean chartererMatches(Rate sea, Rate rail, SearchParameters parameters) {
        if (sea.placeTo() == PLACE_WITHOUT_CHARTERER_CHECK) {
            return true;
        }
        Integer effective = sea.isAgent() && Objects.equals(sea.conditionId(), 99)
                ? Integer.valueOf(parameters.agentChartererId())
                : sea.chartererId();
        return effective != null && effective.equals(rail.chartererId());
    }

    private static boolean nakClientMatches(Rate sea, Rate rail, SearchParameters parameters) {
        if (rail.clientId() != null && rail.clientId() != 0
                && sea.chartererId() != null
                && parameters.fullNakCharterers().contains(sea.chartererId())) {
            return RateSupport.normalized(sea.clientId()) == RateSupport.normalized(rail.clientId());
        }
        return true;
    }

    private static java.time.LocalDate max(java.time.LocalDate left, java.time.LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private static java.time.LocalDate min(java.time.LocalDate left, java.time.LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
