package com.sba.routeengine.search;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

/**
 * Search Orchestrator of the TASK-002 slice.
 *
 * <p>The active strategy starts the Sea branch from the requested origin and the Drop Off branch
 * from the requested destination independently on Java 21 virtual threads. Both branches are
 * awaited before Rail runs; a branch failure is rethrown unchanged. Rail binds the joint to the
 * destination and to the {@code place_across} values of the Sea-compatible Drop Off tuples, and
 * Drop Off operation dates are applied only after the pair end is known.
 *
 * <p>TASK-007 adds the sequential strategy as an internal choice. It searches Sea first, applies the
 * common M-01–M-04 Rail joint to every root, and only then checks M-05–07 Drop Off operations for
 * each admitted pair. The public entry point keeps the active strategy unchanged.
 */
public final class SearchOrchestrator {

    private final SeaUnit sea;
    private final RailUnit rail;
    private final DropOffUnit dropOff;

    public SearchOrchestrator(SeaUnit sea, RailUnit rail, DropOffUnit dropOff) {
        this.sea = Objects.requireNonNull(sea, "sea");
        this.rail = Objects.requireNonNull(rail, "rail");
        this.dropOff = Objects.requireNonNull(dropOff, "dropOff");
    }

    public List<Candidate> search(SearchRequest request, SearchParameters parameters) {
        return search(request, parameters, SearchStrategy.ACTIVE);
    }

    List<Candidate> search(SearchRequest request, SearchParameters parameters,
            SearchStrategy strategy) {
        Objects.requireNonNull(strategy, "strategy");
        SearchCounters counters = SearchCounters.current();
        SearchCounters.Scope scope = null;
        if (counters == null) {
            counters = new SearchCounters();
            scope = SearchCounters.use(counters);
        }
        try {
            return switch (strategy) {
                case ACTIVE -> active(request, parameters, counters);
                case ACTIVE_INLINE -> activeInline(request, parameters);
                case SEQUENTIAL -> sequential(request, parameters);
            };
        } finally {
            if (scope != null) {
                scope.close();
            }
        }
    }

    private List<Candidate> active(SearchRequest request, SearchParameters parameters,
            SearchCounters counters) {
        List<Rate> seaRoots;
        List<Rate> destinationOperations;
        SearchCounters seaBranchCounters = new SearchCounters();
        SearchCounters destinationBranchCounters = new SearchCounters();
        long parallelStart = SearchDiagnostics.start();
        try {
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                CompletableFuture<List<Rate>> seaBranch = CompletableFuture.supplyAsync(
                        () -> SearchCounters.counted(seaBranchCounters,
                                () -> SearchDiagnostics.timed("sea",
                                        () -> sea.roots(request, parameters))), executor);
                CompletableFuture<List<Rate>> destinationBranch = CompletableFuture.supplyAsync(
                        () -> SearchCounters.counted(destinationBranchCounters,
                                () -> SearchDiagnostics.timed("dropoff",
                                        () -> dropOff.atDestination(request, parameters))),
                        executor);

                Throwable failure = null;
                try {
                    seaRoots = seaBranch.join();
                } catch (CompletionException e) {
                    seaRoots = null;
                    failure = unwrap(e);
                }
                try {
                    destinationOperations = destinationBranch.join();
                } catch (CompletionException e) {
                    destinationOperations = null;
                    if (failure == null) {
                        failure = unwrap(e);
                    }
                }
                if (failure != null) {
                    throw propagate(failure);
                }
            }
        } finally {
            SearchDiagnostics.recordSince("parallel.wall", parallelStart);
        }
        counters.add(seaBranchCounters);
        counters.add(destinationBranchCounters);

        return merge(seaRoots, destinationOperations, request, parameters);
    }

    /**
     * TASK-008 control: the two initial branches run sequentially in the request thread, then the
     * same early Rail selection and Merge as ACTIVE. It uses the request counters directly.
     */
    private List<Candidate> activeInline(SearchRequest request, SearchParameters parameters) {
        List<Rate> seaRoots = SearchDiagnostics.timed("sea",
                () -> sea.roots(request, parameters));
        List<Rate> destinationOperations = SearchDiagnostics.timed("dropoff",
                () -> dropOff.atDestination(request, parameters));
        return merge(seaRoots, destinationOperations, request, parameters);
    }

    private List<Candidate> merge(List<Rate> seaRoots, List<Rate> destinationOperations,
            SearchRequest request, SearchParameters parameters) {
        long mergeStart = SearchDiagnostics.start();
        try {
            List<Candidate> candidates = new ArrayList<>();
            for (Rate seaRate : seaRoots) {
                List<Rate> compatible = SearchDiagnostics.timed("dropoff.compatible",
                        () -> dropOff.compatibleWith(seaRate, destinationOperations));
                Set<Integer> allowedPlaceAcross = compatible.stream()
                        .map(Rate::placeAcross)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toUnmodifiableSet());
                if (allowedPlaceAcross.isEmpty()) {
                    continue;
                }
                for (Rate railRate : SearchDiagnostics.timed("rail",
                        () -> rail.connections(seaRate, request, allowedPlaceAcross, parameters))) {
                    SearchCounters.mergeAttempt();
                    Set<Integer> dropOffIds = SearchDiagnostics.timed("dropoff.matching",
                            () -> dropOff.matching(seaRate, railRate, compatible));
                    if (dropOffIds.isEmpty()) {
                        SearchCounters.mergeRejected();
                        continue;
                    }
                    SearchCounters.candidate();
                    candidates.add(Candidate.of(seaRate, railRate, dropOffIds));
                }
            }
            candidates.sort(Comparator.comparing(Candidate::key));
            return List.copyOf(candidates);
        } finally {
            SearchDiagnostics.recordSince("merge", mergeStart);
        }
    }

    private List<Candidate> sequential(SearchRequest request, SearchParameters parameters) {
        List<Rate> seaRoots = SearchDiagnostics.timed("sea",
                () -> sea.roots(request, parameters));
        if (seaRoots.isEmpty()) {
            return List.of();
        }
        long mergeStart = SearchDiagnostics.start();
        try {
            List<Rate> destinationOperations = null;
            List<Candidate> candidates = new ArrayList<>();
            for (Rate seaRate : seaRoots) {
                for (Rate railRate : SearchDiagnostics.timed("rail",
                        () -> rail.joint(seaRate, request, parameters))) {
                    if (destinationOperations == null) {
                        destinationOperations = SearchDiagnostics.timed("dropoff",
                                () -> dropOff.atDestination(request, parameters));
                    }
                    List<Rate> operations = destinationOperations;
                    SearchCounters.mergeAttempt();
                    Set<Integer> dropOffIds = SearchDiagnostics.timed("dropoff.matching",
                            () -> dropOff.matching(seaRate, railRate, operations));
                    if (dropOffIds.isEmpty()) {
                        SearchCounters.mergeRejected();
                        continue;
                    }
                    SearchCounters.candidate();
                    candidates.add(Candidate.of(seaRate, railRate, dropOffIds));
                }
            }
            candidates.sort(Comparator.comparing(Candidate::key));
            return List.copyOf(candidates);
        } finally {
            SearchDiagnostics.recordSince("merge", mergeStart);
        }
    }

    private static Throwable unwrap(CompletionException failure) {
        return failure.getCause() != null ? failure.getCause() : failure;
    }

    private static RuntimeException propagate(Throwable failure) {
        if (failure instanceof RuntimeException runtime) {
            return runtime;
        }
        if (failure instanceof Error error) {
            throw error;
        }
        return new IllegalStateException(failure);
    }
}
