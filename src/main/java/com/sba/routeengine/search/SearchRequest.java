package com.sba.routeengine.search;

/**
 * Confirmed request contract of the TASK-002 slice.
 *
 * @param placeFrom        requested origin place
 * @param placeFromExtId   requested origin external point, or {@code null} when not specified
 * @param placeTo          requested destination place, which also anchors Drop Off
 * @param unitType         requested equipment type
 */
public record SearchRequest(int placeFrom, Integer placeFromExtId, int placeTo, int unitType) {
}
