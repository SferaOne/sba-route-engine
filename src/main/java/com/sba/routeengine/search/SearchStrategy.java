package com.sba.routeengine.search;

/**
 * Internal choice between the accepted active search and the two control modes.
 *
 * <p>{@code ACTIVE_INLINE} is the TASK-008 control: the initial Sea and Drop Off branches run
 * sequentially in the request thread, then the same Rail early selection and Merge as {@code ACTIVE}
 * are used. {@code SEQUENTIAL} is the accepted TASK-007 Sea → Rail order.
 */
enum SearchStrategy {
    ACTIVE,
    ACTIVE_INLINE,
    SEQUENTIAL
}
