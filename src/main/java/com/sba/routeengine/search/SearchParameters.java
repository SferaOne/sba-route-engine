package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Set;

/**
 * Explicit parameters of the tree-building rules.
 *
 * <p>Settings are inputs, not hidden defaults: the build date, Drop Off delivery type, substituted
 * agent charterer, full-NAK charterer list and reference presence all come from the caller. The
 * Date build moment is compared as a calendar date, matching {@code DATE >= now()::date}.
 */
public record SearchParameters(
        LocalDate buildDate,
        int dropOffDeliveryType,
        int agentChartererId,
        Set<Integer> fullNakCharterers,
        ReferenceDirectories directories) {

    public SearchParameters {
        Objects.requireNonNull(buildDate, "buildDate");
        Objects.requireNonNull(fullNakCharterers, "fullNakCharterers");
        Objects.requireNonNull(directories, "directories");
        fullNakCharterers = Set.copyOf(fullNakCharterers);
    }
}
