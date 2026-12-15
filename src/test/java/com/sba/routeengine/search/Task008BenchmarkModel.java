package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * TASK-008 benchmark plan and arithmetic. Pure functions over fixed values; no JVM measurement.
 *
 * <p>Latency is kept in nanoseconds. Percentiles use the nearest-rank rule: sort the sample, take
 * {@code ceil(p / 100 * n)} and return that 1-based rank.
 */
final class Task008BenchmarkModel {

    private Task008BenchmarkModel() {
    }

    enum Scenario {
        SEA_RAIL("sea-rail"),
        JOINT("joint");

        private final String key;

        Scenario(String key) {
            this.key = key;
        }

        String key() {
            return key;
        }
    }

    enum Mode {
        ACTIVE,
        ACTIVE_INLINE,
        SEQUENTIAL
    }

    enum Status {
        COMPLETED,
        OVER_WINDOW,
        ERROR
    }

    /**
     * One benchmark profile. The smoke profile checks process launch, equivalence and output format;
     * it is not a performance proof. The full profile follows the approved 15 s / 30 s protocol.
     */
    record Profile(
            String name,
            int warmupMillis,
            int initialWindowMillis,
            int minSamples,
            int repeats,
            List<Integer> concurrencies,
            boolean diagnostics) {

        Profile {
            Objects.requireNonNull(name, "name");
            concurrencies = List.copyOf(concurrencies);
        }

        static Profile smoke() {
            return new Profile("smoke", 1_000, 2_000, 20, 1, List.of(1), false);
        }

        static Profile full() {
            return new Profile("full", 15_000, 30_000, 1_000, 3, List.of(1, 4), true);
        }

        /** The approved extension order: 30 s, then 60 s, then double. */
        int nextWindowMillis(int current) {
            return current < 60_000 ? 60_000 : current * 2;
        }
    }

    record RunSpec(
            String id,
            Scenario scenario,
            Mode mode,
            int concurrency,
            int repeat,
            int order,
            int warmupMillis,
            int windowMillis) {
    }

    /** Builds the execution order; mode order rotates on every independent repeat. */
    static List<RunSpec> matrix(Profile profile) {
        List<RunSpec> runs = new ArrayList<>();
        for (Scenario scenario : Scenario.values()) {
            for (int concurrency : profile.concurrencies()) {
                for (int repeat = 1; repeat <= profile.repeats(); repeat++) {
                    List<Mode> order = rotatedModes(repeat);
                    for (int position = 0; position < order.size(); position++) {
                        Mode mode = order.get(position);
                        runs.add(new RunSpec(
                                scenario.key() + "-" + mode + "-c" + concurrency + "-r" + repeat,
                                scenario, mode, concurrency, repeat, position,
                                profile.warmupMillis(), profile.initialWindowMillis()));
                    }
                }
            }
        }
        return List.copyOf(runs);
    }

    static List<Mode> rotatedModes(int repeat) {
        Mode[] modes = Mode.values();
        int shift = Math.floorMod(repeat - 1, modes.length);
        List<Mode> result = new ArrayList<>(modes.length);
        for (int i = 0; i < modes.length; i++) {
            result.add(modes[(i + shift) % modes.length]);
        }
        return List.copyOf(result);
    }

    static long percentile(List<Long> values, double percentile) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("An empty sample has no percentile");
        }
        if (!(percentile > 0) || percentile > 100) {
            throw new IllegalArgumentException("Percentile must be in (0, 100]");
        }
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(Long::compareTo);
        int rank = (int) Math.ceil(percentile / 100.0 * sorted.size());
        rank = Math.max(1, Math.min(sorted.size(), rank));
        return sorted.get(rank - 1);
    }

    record RequestSample(
            int worker,
            long threadId,
            long startOffsetNanos,
            long endOffsetNanos,
            long durationNanos,
            Status status,
            String error) {
    }

    record Accounting(
            long completed,
            long overWindow,
            long errors,
            long windowNanos,
            long p50Nanos,
            long p95Nanos,
            long p99Nanos,
            double throughputPerSecond) {
    }

    /** Counts only successful requests started and completed inside the common window. */
    static Accounting accounting(List<RequestSample> samples, long windowNanos) {
        if (windowNanos <= 0) {
            throw new IllegalArgumentException("Window must be positive");
        }
        List<Long> included = new ArrayList<>();
        long overWindow = 0;
        long errors = 0;
        for (RequestSample sample : samples) {
            if (sample.status() == Status.ERROR) {
                errors++;
            } else if (sample.status() == Status.OVER_WINDOW
                    || sample.endOffsetNanos() > windowNanos) {
                overWindow++;
            } else if (sample.status() == Status.COMPLETED
                    && sample.startOffsetNanos() >= 0
                    && sample.endOffsetNanos() <= windowNanos) {
                included.add(sample.durationNanos());
            }
        }
        long p50 = included.isEmpty() ? 0 : percentile(included, 50);
        long p95 = included.isEmpty() ? 0 : percentile(included, 95);
        long p99 = included.isEmpty() ? 0 : percentile(included, 99);
        double throughput = included.size() / (windowNanos / 1_000_000_000.0);
        return new Accounting(included.size(), overWindow, errors, windowNanos,
                p50, p95, p99, throughput);
    }

    record Stats(double median, double min, double max) {
    }

    static Stats stats(List<Double> values) {
        if (values == null || values.isEmpty()) {
            return new Stats(0, 0, 0);
        }
        List<Double> sorted = new ArrayList<>(values);
        sorted.sort(Double::compareTo);
        double median = sorted.size() % 2 == 1
                ? sorted.get(sorted.size() / 2)
                : (sorted.get(sorted.size() / 2 - 1) + sorted.get(sorted.size() / 2)) / 2.0;
        return new Stats(median, sorted.get(0), sorted.get(sorted.size() - 1));
    }

    static boolean overlaps(Stats first, Stats second) {
        return first.min() <= second.max() && second.min() <= first.max();
    }
}
