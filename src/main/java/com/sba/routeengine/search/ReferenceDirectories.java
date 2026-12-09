package com.sba.routeengine.search;

import java.util.Objects;
import java.util.Set;

/**
 * Explicit presence information for reference rows used by the Rail bridge.
 *
 * <p>The saved local snapshot contains rate rows only, not the reference tables. Callers must state
 * whether the referenced places, external points and contragents exist. {@link #assumeComplete()}
 * is a documented controlled assumption, not a derivation from rate data.
 */
public final class ReferenceDirectories {

    private final boolean complete;
    private final Set<Integer> places;
    private final Set<Integer> points;
    private final Set<Integer> contragents;

    private ReferenceDirectories(boolean complete, Set<Integer> places, Set<Integer> points,
            Set<Integer> contragents) {
        this.complete = complete;
        this.places = Set.copyOf(places);
        this.points = Set.copyOf(points);
        this.contragents = Set.copyOf(contragents);
    }

    public static ReferenceDirectories assumeComplete() {
        return new ReferenceDirectories(true, Set.of(), Set.of(), Set.of());
    }

    public static ReferenceDirectories of(Set<Integer> places, Set<Integer> points,
            Set<Integer> contragents) {
        return new ReferenceDirectories(false, places, points, contragents);
    }

    public boolean hasPlace(int place) {
        return complete || places.contains(place);
    }

    public boolean hasPoint(Integer point) {
        return point != null && (complete || points.contains(point));
    }

    public boolean hasContragent(Integer contragent) {
        return contragent != null && (complete || contragents.contains(contragent));
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ReferenceDirectories that)) {
            return false;
        }
        return complete == that.complete && places.equals(that.places)
                && points.equals(that.points) && contragents.equals(that.contragents);
    }

    @Override
    public int hashCode() {
        return Objects.hash(complete, places, points, contragents);
    }
}
