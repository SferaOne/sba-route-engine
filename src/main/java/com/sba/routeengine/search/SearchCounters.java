package com.sba.routeengine.search;

import java.util.Objects;

/**
 * TASK-007 local work counters of one request, strategy and topology.
 *
 * <p>A rate is counted once when it reaches the predicate chain of a local stage and once when it
 * passes every predicate of that stage. The same rate inspected by another call of the stage is
 * counted again, as required by the approved counter contract. Parallel branches use separate
 * instances that are added after both branches finish.
 */
final class SearchCounters {

    private static final ThreadLocal<SearchCounters> CURRENT = new ThreadLocal<>();

    private final Counter roots = new Counter();
    private final Counter continuations = new Counter();
    private final Counter operations = new Counter();
    private long mergeAttempts;
    private long mergeRejections;
    private long candidates;

    /** One local predicate stage. */
    interface Stage {
        Stage NONE = new Stage() {
            @Override
            public void examined() {
            }

            @Override
            public void passed() {
            }
        };

        void examined();

        void passed();

        /**
         * Records one examined rate. The identity is kept while a trace is open, so a caller that
         * wraps a virtual step can count every distinct rate it really visited exactly once.
         */
        default void examined(Rate rate) {
            examined();
        }

        /** Examined records of this stage so far; the mark taken before a virtual step. */
        default long examinedCount() {
            return 0;
        }

        /** Passed records of this stage so far; the mark taken before a virtual step. */
        default long passedCount() {
            return 0;
        }

        /** Starts recording the identities of the rates examined from now on. */
        default void traceExamined() {
        }

        /** Stops recording and returns the identities examined since {@link #traceExamined()}. */
        default java.util.Set<Integer> stopTrace() {
            return java.util.Set.of();
        }

        /**
         * Aligns the records recorded since the given marks with the actual work of a virtual step.
         * An override may return rows it never visited, so the examined delta becomes the union of
         * the visited and the returned rows and the passed delta becomes the step output.
         */
        default void reconcile(long examinedBefore, long passedBefore, long examined, long passed) {
        }
    }

    /** Restores the previous thread-local counter set when closed. */
    interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    static SearchCounters current() {
        return CURRENT.get();
    }

    static Scope use(SearchCounters counters) {
        Objects.requireNonNull(counters, "counters");
        SearchCounters previous = CURRENT.get();
        CURRENT.set(counters);
        return () -> {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        };
    }

    static Stage rootsStage() {
        SearchCounters current = CURRENT.get();
        return current == null ? Stage.NONE : current.roots;
    }

    static Stage continuationsStage() {
        SearchCounters current = CURRENT.get();
        return current == null ? Stage.NONE : current.continuations;
    }

    static Stage operationsStage() {
        SearchCounters current = CURRENT.get();
        return current == null ? Stage.NONE : current.operations;
    }

    static void mergeAttempt() {
        SearchCounters current = CURRENT.get();
        if (current != null) {
            current.mergeAttempts++;
        }
    }

    static void mergeRejected() {
        SearchCounters current = CURRENT.get();
        if (current != null) {
            current.mergeRejections++;
        }
    }

    /**
     * One record of the full result. Single 952/519 records also use this counter; they have no Merge
     * attempt, so the composite merge-sum invariant does not apply to them.
     */
    static void candidate() {
        SearchCounters current = CURRENT.get();
        if (current != null) {
            current.candidates++;
        }
    }

    static <T> T counted(SearchCounters counters, java.util.function.Supplier<T> action) {
        try (Scope ignored = use(counters)) {
            return action.get();
        }
    }

    void add(SearchCounters other) {
        roots.add(other.roots);
        continuations.add(other.continuations);
        operations.add(other.operations);
        mergeAttempts += other.mergeAttempts;
        mergeRejections += other.mergeRejections;
        candidates += other.candidates;
    }

    Snapshot snapshot() {
        return new Snapshot(roots.examined, roots.passed,
                continuations.examined, continuations.passed,
                operations.examined, operations.passed,
                mergeAttempts, mergeRejections, candidates);
    }

    /**
     * Immutable counters of one completed request, strategy and topology.
     *
     * <p>For a composite topology the caller verifies {@code mergeAttempts == candidates +
     * mergeRejections}. Single 952/519 records have a candidate count but no Merge attempt.
     */
    record Snapshot(
            long rootsExamined,
            long rootsPassed,
            long continuationsExamined,
            long continuationsPassed,
            long operationsExamined,
            long operationsPassed,
            long mergeAttempts,
            long mergeRejections,
            long candidates) {

        public Snapshot {
            if (rootsExamined < rootsPassed
                    || continuationsExamined < continuationsPassed
                    || operationsExamined < operationsPassed
                    || mergeAttempts < mergeRejections) {
                throw new IllegalArgumentException("Inconsistent search counters");
            }
        }
    }

    private static final class Counter implements Stage {
        private long examined;
        private long passed;
        private java.util.Set<Integer> traced;

        @Override
        public void examined() {
            examined++;
        }

        @Override
        public void examined(Rate rate) {
            examined++;
            if (traced != null) {
                traced.add(rate.id());
            }
        }

        @Override
        public void passed() {
            passed++;
        }

        @Override
        public long examinedCount() {
            return examined;
        }

        @Override
        public long passedCount() {
            return passed;
        }

        @Override
        public void traceExamined() {
            traced = new java.util.HashSet<>();
        }

        @Override
        public java.util.Set<Integer> stopTrace() {
            java.util.Set<Integer> result = traced == null ? java.util.Set.of() : traced;
            traced = null;
            return result;
        }

        @Override
        public void reconcile(long examinedBefore, long passedBefore, long examinedTarget,
                long passedTarget) {
            this.examined = examinedBefore + examinedTarget;
            this.passed = passedBefore + passedTarget;
        }

        private void add(Counter other) {
            examined += other.examined;
            passed += other.passed;
        }
    }
}
