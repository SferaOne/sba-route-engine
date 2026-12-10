package com.sba.routeengine.search;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Immutable rate row as needed by the search slices.
 *
 * <p>Nullable reference and date fields mirror the SQL columns: an absent value is {@code null}
 * and every comparison keeps SQL three-valued semantics, so a NULL can only satisfy a predicate
 * where the SQL expression normalizes it with {@code COALESCE}. {@code clientId} and
 * {@code isAgent} are not projected by the saved rate view; the loader requires an explicit
 * policy for them. The original {@code summa}, {@code currencyId} and {@code curCode} are kept
 * exactly; an absent amount stays {@code null} and is distinct from zero.
 */
public record Rate(
        int id,
        int deliveryType,
        int placeFrom,
        int placeTo,
        Integer placeFromExtId,
        Integer placeToExtId,
        Integer placeAcross,
        LocalDate dateFrom,
        LocalDate dateTo,
        int unitType,
        Integer isAlarm,
        Integer chartererId,
        Integer transporterId,
        Integer clientId,
        boolean isAgent,
        Integer conditionId,
        BigDecimal summa,
        Integer currencyId,
        String curCode) {

    public static final int DIRECT = 952;
    public static final int END_TO_END = 519;
    public static final int SEA = 215;
    public static final int RAIL = 214;
    public static final int DROP_OFF = 259;
    public static final int SOC_SEA = 995;
    public static final int RENT = 996;
    public static final int ROAD = 1222;
}
