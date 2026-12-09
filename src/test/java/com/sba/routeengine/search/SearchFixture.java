package com.sba.routeengine.search;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/** Small builders for controlled search scenarios. Tests only. */
final class SearchFixture {

    static final ZoneId ZONE = ZoneId.of("Europe/Moscow");

    private SearchFixture() {
    }

    static SearchParameters parameters(LocalDate buildDate) {
        return parameters(buildDate.atStartOfDay(ZONE));
    }

    static SearchParameters parameters(ZonedDateTime buildMoment) {
        return new SearchParameters(buildMoment, 259, 8332, Set.of(),
                ReferenceDirectories.assumeComplete());
    }

    static RateBuilder rate(int id, int deliveryType, int placeFrom, int placeTo) {
        return new RateBuilder(id, deliveryType, placeFrom, placeTo);
    }

    static RateBuilder sea(int id) {
        return new RateBuilder(id, Rate.SEA, 2, 214).ext(2, 0);
    }

    static RateBuilder socSea(int id) {
        return new RateBuilder(id, Rate.SOC_SEA, 2, 214).ext(2, 0);
    }

    static RateBuilder rail(int id) {
        return new RateBuilder(id, Rate.RAIL, 214, 72).ext(0, 194);
    }

    static RateBuilder rent(int id) {
        return new RateBuilder(id, Rate.RENT, 2, 72).ext(2, 4581).parties(12254, 12254);
    }

    static RateBuilder dropOff(int id) {
        return new RateBuilder(id, Rate.DROP_OFF, 72, 72);
    }

    static final class RateBuilder {
        private final int id;
        private final int deliveryType;
        private int placeFrom;
        private int placeTo;
        private Integer placeFromExtId;
        private Integer placeToExtId;
        private Integer placeAcross = 214;
        private LocalDate dateFrom = LocalDate.of(2024, 4, 1);
        private LocalDate dateTo = LocalDate.of(2024, 4, 30);
        private int unitType = 8;
        private Integer isAlarm = 0;
        private Integer chartererId = 11711;
        private Integer transporterId = 11711;
        private Integer clientId = 0;
        private boolean isAgent;
        private Integer conditionId;
        private BigDecimal summa;
        private Integer currencyId;
        private String curCode;

        private RateBuilder(int id, int deliveryType, int placeFrom, int placeTo) {
            this.id = id;
            this.deliveryType = deliveryType;
            this.placeFrom = placeFrom;
            this.placeTo = placeTo;
        }

        RateBuilder ext(Integer from, Integer to) {
            this.placeFromExtId = from;
            this.placeToExtId = to;
            return this;
        }

        RateBuilder placeTo(int placeTo) {
            this.placeTo = placeTo;
            return this;
        }

        RateBuilder placeFrom(int placeFrom) {
            this.placeFrom = placeFrom;
            return this;
        }

        RateBuilder dates(LocalDate from, LocalDate to) {
            this.dateFrom = from;
            this.dateTo = to;
            return this;
        }

        RateBuilder unit(int unitType) {
            this.unitType = unitType;
            return this;
        }

        RateBuilder alarm(Integer isAlarm) {
            this.isAlarm = isAlarm;
            return this;
        }

        RateBuilder parties(Integer chartererId, Integer transporterId) {
            this.chartererId = chartererId;
            this.transporterId = transporterId;
            return this;
        }

        RateBuilder client(Integer clientId) {
            this.clientId = clientId;
            return this;
        }

        RateBuilder agent(boolean isAgent, Integer conditionId) {
            this.isAgent = isAgent;
            this.conditionId = conditionId;
            return this;
        }

        RateBuilder placeAcross(Integer placeAcross) {
            this.placeAcross = placeAcross;
            return this;
        }

        RateBuilder money(String summa, Integer currencyId, String curCode) {
            this.summa = summa == null ? null : new BigDecimal(summa);
            this.currencyId = currencyId;
            this.curCode = curCode;
            return this;
        }

        Rate build() {
            return new Rate(id, deliveryType, placeFrom, placeTo, placeFromExtId, placeToExtId,
                    placeAcross, dateFrom, dateTo, unitType, isAlarm, chartererId, transporterId,
                    clientId, isAgent, conditionId, summa, currencyId, curCode);
        }
    }
}
