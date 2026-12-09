package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable working set owned by one Processing Unit.
 *
 * <p>Only indexes supported by recovered predicates are built: origin place for Sea, origin and
 * destination place for Rail and Drop Off. Every accessor returns unmodifiable data.
 */
public final class RateSet {

    private final List<Rate> rates;
    private final Map<Integer, List<Rate>> byPlaceFrom;
    private final Map<Integer, List<Rate>> byPlaceTo;

    private RateSet(List<Rate> rates) {
        this.rates = rates;
        this.byPlaceFrom = index(rates, Rate::placeFrom);
        this.byPlaceTo = index(rates, Rate::placeTo);
    }

    public static RateSet of(Collection<Rate> source) {
        List<Rate> sorted = source.stream().sorted(Comparator.comparingInt(Rate::id)).toList();
        Set<Integer> seen = new HashSet<>();
        for (Rate rate : sorted) {
            if (!seen.add(rate.id())) {
                throw new IllegalArgumentException("Duplicate rate id " + rate.id());
            }
        }
        return new RateSet(sorted);
    }

    public List<Rate> rates() {
        return rates;
    }

    public List<Rate> withPlaceFrom(int place) {
        return byPlaceFrom.getOrDefault(place, List.of());
    }

    public List<Rate> withPlaceTo(int place) {
        return byPlaceTo.getOrDefault(place, List.of());
    }

    private static Map<Integer, List<Rate>> index(List<Rate> rates,
            java.util.function.ToIntFunction<Rate> place) {
        Map<Integer, List<Rate>> grouped = new HashMap<>();
        for (Rate rate : rates) {
            grouped.computeIfAbsent(place.applyAsInt(rate), key -> new ArrayList<>()).add(rate);
        }
        Map<Integer, List<Rate>> immutable = new HashMap<>();
        grouped.forEach((key, value) -> immutable.put(key, List.copyOf(value)));
        return Map.copyOf(immutable);
    }
}
