package com.sba.routeengine.search;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/**
 * TASK-008 opt-in timers around the narrow stages of an executed search.
 *
 * <p>The collector is a process-wide switch because ACTIVE searches branches on virtual threads.
 * It is enabled only by a separate diagnostic run; ordinary latency and throughput series keep it
 * off. Nested stages are recorded independently, so their totals may overlap.
 */
final class SearchDiagnostics {

    private static volatile Collector current;

    private SearchDiagnostics() {
    }

    static Scope use(Collector collector) {
        Collector previous = current;
        current = collector;
        return () -> current = previous;
    }

    static boolean enabled() {
        return current != null;
    }

    static <T> T timed(String stage, Supplier<T> action) {
        Collector collector = current;
        if (collector == null) {
            return action.get();
        }
        long start = System.nanoTime();
        try {
            return action.get();
        } finally {
            collector.add(stage, System.nanoTime() - start);
        }
    }

    static void timed(String stage, Runnable action) {
        timed(stage, () -> {
            action.run();
            return null;
        });
    }

    static long start() {
        return current == null ? 0 : System.nanoTime();
    }

    static void recordSince(String stage, long start) {
        Collector collector = current;
        if (collector != null && start != 0) {
            collector.add(stage, System.nanoTime() - start);
        }
    }

    static void record(String stage, long nanos) {
        Collector collector = current;
        if (collector != null) {
            collector.add(stage, nanos);
        }
    }

    interface Scope extends AutoCloseable {
        @Override
        void close();
    }

    record StageTiming(long count, long totalNanos) {
    }

    static final class Collector {
        private final ConcurrentHashMap<String, LongAdder> counts = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, LongAdder> nanos = new ConcurrentHashMap<>();

        void add(String stage, long durationNanos) {
            counts.computeIfAbsent(stage, key -> new LongAdder()).increment();
            nanos.computeIfAbsent(stage, key -> new LongAdder()).add(durationNanos);
        }

        Map<String, StageTiming> snapshot() {
            Map<String, StageTiming> result = new TreeMap<>();
            counts.forEach((stage, count) -> result.put(stage,
                    new StageTiming(count.sum(), nanos.get(stage).sum())));
            return Map.copyOf(result);
        }
    }
}
