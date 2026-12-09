package com.sba.routeengine.search;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.Set;

/**
 * Explicit parameters of the tree-building rules.
 *
 * <p>Settings are inputs, not hidden defaults: the build moment, Drop Off delivery type,
 * substituted agent charterer, full-NAK charterer list and reference presence all come from the
 * caller. The build moment carries its time zone, matching the SQL session time context: a DATE
 * compared with the moment is interpreted as midnight of that date in the same zone. Rail keeps the
 * separate strict {@code date_to > now()::date} cut-off.
 */
public record SearchParameters(
        ZonedDateTime buildMoment,
        int dropOffDeliveryType,
        int agentChartererId,
        Set<Integer> fullNakCharterers,
        ReferenceDirectories directories) {

    public SearchParameters {
        Objects.requireNonNull(buildMoment, "buildMoment");
        Objects.requireNonNull(fullNakCharterers, "fullNakCharterers");
        Objects.requireNonNull(directories, "directories");
        fullNakCharterers = Set.copyOf(fullNakCharterers);
    }

    /** SQL {@code now()::date}: the calendar date of the build moment in its time zone. */
    public LocalDate buildDate() {
        return buildMoment.toLocalDate();
    }

    /**
     * M-01 root cut-off {@code date_to >= NOW()}: the DATE end is raised to midnight in the build
     * moment's zone and compared with the moment. A root ending at midnight of the build day is
     * rejected once the build moment is later that day.
     */
    public boolean rootEndAtOrAfterBuildMoment(LocalDate dateTo) {
        return !dateTo.atStartOfDay(buildMoment.getZone()).toInstant()
                .isBefore(buildMoment.toInstant());
    }
}
