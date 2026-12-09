package com.sba.routeengine.search;

/**
 * Explicit policy for columns that the saved rate view does not project.
 *
 * <p>{@code client_id} and {@code is_agent} are absent from {@code vw_prc_static_rate}; the SQL
 * reader takes them from the base table. A caller that verifies a controlled sample must state
 * them instead of inferring them from empty CSV values.
 *
 * @param clientId    value used when the source has no {@code client_id} column
 * @param isAgent     value used when the source has no {@code is_agent} column
 * @param conditionId value used when the source has no {@code condition_id} column
 */
public record MissingColumns(Integer clientId, Boolean isAgent, Integer conditionId) {

    public static MissingColumns of(int clientId, boolean isAgent, Integer conditionId) {
        return new MissingColumns(clientId, isAgent, conditionId);
    }
}
