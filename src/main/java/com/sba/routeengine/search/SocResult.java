package com.sba.routeengine.search;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Composite result of the TASK-003 SOC slice: one SOC Sea 995, one Rail 214 and one SOC Rent 996.
 *
 * <p>The key is the tree identity of the two transport legs, {@code MD5("socSeaId,railId")}. Each
 * component keeps its own delivery type, ID and original money fields. The pair places and interval
 * are preserved separately from the Rent period.
 */
public record SocResult(
        Rate sea,
        Rate rail,
        Rate rent,
        int placeFrom,
        int placeTo,
        LocalDate dateFrom,
        LocalDate dateTo,
        String key) {

    public SocResult {
        Objects.requireNonNull(sea, "sea");
        Objects.requireNonNull(rail, "rail");
        Objects.requireNonNull(rent, "rent");
        Objects.requireNonNull(dateFrom, "dateFrom");
        Objects.requireNonNull(dateTo, "dateTo");
        Objects.requireNonNull(key, "key");
    }

    static SocResult of(Rate sea, Rate rail, Rate rent) {
        return new SocResult(sea, rail, rent, sea.placeFrom(), rail.placeTo(),
                max(sea.dateFrom(), rail.dateFrom()), min(sea.dateTo(), rail.dateTo()),
                RateSupport.keyFor(sea.id(), rail.id()));
    }

    public int seaId() {
        return sea.id();
    }

    public int railId() {
        return rail.id();
    }

    public int rentId() {
        return rent.id();
    }

    private static LocalDate max(LocalDate left, LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
