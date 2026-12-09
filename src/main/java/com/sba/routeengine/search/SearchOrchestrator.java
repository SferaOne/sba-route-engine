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
 * <p>The Sea branch from the requested origin and the Drop Off branch from the requested
 * destination start independently on Java 21 virtual threads. Both branches are awaited before
 * Rail runs; a branch failure is rethrown unchanged. Rail binds the joint to the destination and
 * to the {@code place_across} values of the Sea-compatible Drop Off tuples, and Drop Off operation
 * dates are applied only after the pair end is known.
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
        List<Rate> seaRoots;
        List<Rate> destinationOperations;
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CompletableFuture<List<Rate>> seaBranch =
                    CompletableFuture.supplyAsync(() -> sea.roots(request, parameters), executor);
            CompletableFuture<List<Rate>> destinationBranch = CompletableFuture
                    .supplyAsync(() -> dropOff.atDestination(request, parameters), executor);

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

        List<Candidate> candidates = new ArrayList<>();
        for (Rate seaRate : seaRoots) {
            List<Rate> compatible = dropOff.compatibleWith(seaRate, destinationOperations);
            Set<Integer> allowedPlaceAcross = compatible.stream()
                    .map(Rate::placeAcross)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toUnmodifiableSet());
            if (allowedPlaceAcross.isEmpty()) {
                continue;
            }
            for (Rate railRate : rail.connections(seaRate, request, allowedPlaceAcross, parameters)) {
                Set<Integer> dropOffIds = dropOff.matching(seaRate, railRate, compatible);
                if (dropOffIds.isEmpty()) {
                    continue;
                }
                candidates.add(Candidate.of(seaRate, railRate, dropOffIds));
            }
        }
        candidates.sort(Comparator.comparing(Candidate::key));
        return List.copyOf(candidates);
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
