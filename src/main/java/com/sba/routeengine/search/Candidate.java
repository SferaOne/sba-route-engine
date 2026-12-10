package com.sba.routeengine.search;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;

/**
 * Intermediate candidate of the TASK-002 slice: one Sea/Rail pair and every admitted Drop Off ID.
 *
 * <p>The key is the tree identity, {@code MD5("seaId,railId")}. The operation ID is not part of the
 * identity and does not create additional candidates.
 */
public record Candidate(
        int seaId,
        int railId,
        int placeFrom,
        int placeTo,
        LocalDate dateFrom,
        LocalDate dateTo,
        Set<Integer> dropOffIds,
        String key) {

    public Candidate {
        Objects.requireNonNull(dateFrom, "dateFrom");
        Objects.requireNonNull(dateTo, "dateTo");
        Objects.requireNonNull(key, "key");
        if (dropOffIds.isEmpty()) {
            throw new IllegalArgumentException("A candidate requires at least one Drop Off ID");
        }
        dropOffIds = Set.copyOf(dropOffIds);
    }

    static Candidate of(Rate sea, Rate rail, Set<Integer> dropOffIds) {
        return new Candidate(sea.id(), rail.id(), sea.placeFrom(), rail.placeTo(),
                max(sea.dateFrom(), rail.dateFrom()), min(sea.dateTo(), rail.dateTo()),
                dropOffIds, keyFor(sea.id(), rail.id()));
    }

    static String keyFor(int seaId, int railId) {
        return keyOf(seaId + "," + railId);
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

    private static LocalDate max(LocalDate left, LocalDate right) {
        return left.isAfter(right) ? left : right;
    }

    private static LocalDate min(LocalDate left, LocalDate right) {
        return left.isBefore(right) ? left : right;
    }
}
