package com.sba.routeengine.search;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.stream.Stream;

/**
 * Shared value functions and root predicate of the search package.
 *
 * <p>Kept independent of rate owners and result models so normalization, tree keys and the common
 * M-01 / ALT-01 root conditions have one implementation.
 */
final class RateSupport {

    private RateSupport() {
    }

    static int normalized(Integer value) {
        return value == null ? 0 : value;
    }

    static String keyFor(int firstId, int secondId) {
        return keyOf(firstId + "," + secondId);
    }

    static String keyOf(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("MD5 is unavailable", e);
        }
    }

    /**
     * Common M-01 / ALT-01 roots from the requested origin bucket; counts every examined row.
     * The caller adds its topology-specific filter and records the passed rows.
     */
    static Stream<Rate> rootCandidates(RateSet rates, int deliveryType, SearchRequest request,
            SearchParameters parameters, SearchCounters.Stage stage) {
        return rates.withPlaceFrom(request.placeFrom()).stream()
                .peek(rate -> stage.examined())
                .filter(rate -> rate.deliveryType() == deliveryType)
                .filter(rate -> rate.unitType() == request.unitType())
                .filter(rate -> request.placeFromExtId() == null
                        || request.placeFromExtId().equals(normalized(rate.placeFromExtId())))
                .filter(rate -> rate.placeFrom() != rate.placeTo())
                .filter(rate -> rate.dateTo() != null
                        && parameters.rootEndAtOrAfterBuildMoment(rate.dateTo()));
    }
}
