# Implementation report — TASK-002 (attempt 4)

## Candidate changes / files

Reworked the TASK-002 slice in response to the attempt-3 review. Production code,
`src/main/java/com/sba/routeengine/search/`:

- `SearchOrchestrator` — starts the Sea branch from the origin and the Drop Off branch from the destination **concurrently on Java 21 virtual threads**, awaits both before Rail, and rethrows a branch failure unchanged. A `CompletionException` whose cause is absent is preserved as the failure itself on both branches, so it can no longer be mistaken for a successful empty result. Rail receives the requested destination and the `place_across` set of the Sea-compatible Drop Off tuples. Operation dates are applied after the pair end is known.
- `DropOffUnit` — reverse-branch entry `atDestination`, `compatibleWith` (original Sea parties, equipment, normalized alarm) and `matching` (Rail `place_across`, inclusive operation period). Missing Sea/Drop Off parties never compare equal.
- `RailUnit` — `connections` now also requires the requested destination and a non-null Rail `place_across` belonging to the Drop Off branch.
- `SearchParameters` — holds a `ZonedDateTime` build moment; root cut-off compares `date_to` raised to midnight in that zone with the moment, while Rail keeps the strict `date_to > buildDate` cut-off.
- `RateCsvLoader` — an absent `condition_id` column now requires an explicit non-null `MissingColumns` policy and fails with a diagnostic instead of `NullPointerException`.
- `SeaUnit`, `Rate`, `RateSet`, `Candidate`, `SearchRequest`, `ReferenceDirectories`, `MissingColumns`, `RateSourceException` — unchanged contracts or the minimal adjustments above.

Tests, `src/test/java/com/sba/routeengine/search/` and `src/test/resources/task-002/sources.json`:

- New/updated tests reproduce each finding before the fix: concurrent branch overlap, cause-less `CompletionException` on Sea and on Drop Off with an empty Sea branch, empty destination branch never calls Rail, Rail is bound by destination and compatible `place_across`, midnight root loss with a later build moment, NULL party equality and the absent `condition_id` column.
- The reference comparison now uses its own midnight/moment cutoff expression instead of the production helper, so the sequential control does not share the predicate under test.
- Manifest records `buildMoment` with an explicit zone (`2024-04-05T00:00:00+03:00`); the controlled mass replay is unchanged.

No file under `reference/`, `specs/TASK-001/`, the approved spec/plan/tasks or the baseline verification tests was modified. `status.json` was left to the workflow.

## Commands, exit codes, actual results

Environment: `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`, Java 21.0.5 Corretto, Gradle 8.12.1.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `java -version` | 0 | `openjdk version "21.0.5" 2024-10-15 LTS` |
| `./gradlew --version` | 0 | Gradle 8.12.1 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 5s`, 7 tasks executed |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.*' --rerun-tasks` | 0 | `BUILD SUCCESSFUL` |
| `./gradlew --offline test --rerun-tasks` | 0 | 13 suites, **107 tests, 0 failures, 0 errors, 0 skipped** |
| `git diff --check` | 0 | no whitespace errors |

Search suites: 43 tests (`DropOffUnitTest` 7, `RailUnitTest` 8, `RateCsvLoaderTest` 7, `ReferenceDatasetTest` 6, `SeaUnitTest` 4, `SearchOrchestratorTest` 11). Baseline TASK-001 suites: 64 tests, unchanged and green.

Real-source identity (verified again by the test): Sea 191 270 rows / `97165415…ab81115`, Rail 16 779 / `6db18bb3…6fc11d`, Drop Off 22 784 / `eafba17e…971a27`, tree 137 selected pairs / `4b301e2b…240d6a`.

## AC evidence

### Review findings

- **Blocking finding (AC-002, branch error propagation).** The join handlers previously kept only `CompletionException.getCause()`, so a cause-less `CompletionException` became `null`: a Sea failure led to a `NullPointerException`, and a Drop Off failure after an empty Sea result was reported as a successful empty search. `unwrap` now returns the original `CompletionException` when it has no cause, and `propagate` rethrows it unchanged. `propagatesSeaCompletionExceptionWithoutCause` and `propagatesDestinationCompletionExceptionWithoutCauseWhenSeaIsEmpty` assert the exact exception instance for both branches, including the empty opposite branch. Ordinary branch failures and the concurrent overlap test remain covered.
- **Previous findings.** Closed and still covered: concurrent edge branches with awaits before Rail; reverse Drop Off branch and Rail binding; moment-based root cut-off; non-null party equality; explicit absent-`condition_id` policy; independent sequential-control expression.

### Acceptance criteria

- **AC-001 — passed.** Source SHA-256, row counts, explicit missing-column policy and diagnostics are covered; immutable working sets and separated owners remain; absent context fails explicitly instead of NPE.
- **AC-002 — passed.** Sea and Drop Off branches start concurrently, both are awaited before Rail, and a failure from either branch — including a cause-less `CompletionException` with an empty opposite branch — reaches the caller unchanged. The reverse Drop Off branch and Rail binding remain observable; the real-input candidate map still equals the independent straight sequential enumeration, correlation is preserved, and Rail/Drop Off external points 194/4581 are not required to be equal.
- **AC-003 — passed.** Geography, equipment, alarm, joint external point, charterer, NAK, place 58, agent substitution 8332/condition 99, strict pair interval, build-moment cut-offs, NULL semantics, invalid destination and both inclusive operation-period boundaries are covered.
- **AC-004 — passed.** All 137 observed pairs are produced; each stored Drop Off ID belongs to the computed set; keys are recomputed independently; 131 pairs have one operation and 6 have two; the no-operation pair is absent.
- **AC-005 — passed.** Full baseline run: 64 TASK-001 tests plus 43 TASK-002 tests, all green. The report distinguishes observed SQL, controlled conditions and unresolved parts.

## Deviations / CR / blockers

- Concurrency uses only the Java 21 standard library (`Executors.newVirtualThreadPerTaskExecutor`); no new dependency or build configuration change. Result order remains sorted by the pair key.
- **Controlled values.** The saved view still has no `client_id`/`is_agent` and mostly blank `condition_id`; the mass run states them explicitly in the manifest (`0`, `false`, `0`). NAK is covered by explicit unit cases; reference-directory presence is the documented `assumeComplete()` assumption with explicit-set negative tests.
- **Build moment.** The controlled replay uses midnight of the documented build date in `Europe/Moscow`, which preserves the previously established 139 computed pairs. The root predicate is now moment-sensitive and tested with a later same-day moment.
- **139 computed vs 137 observed.** The replay finds the 137 observed pairs plus the two already documented pairs `1791863,1835881` and `1792145,1835878`; the test pins exactly this divergence. Its cause remains open and outside the acceptance criterion.
- The review's non-blocking note about building both place indexes for every `RateSet` is left unchanged; it does not affect the search contract or results.
- No new CR. No approved contract was changed; the earlier TASK-002 CR was resolved by the human approval.
- Out of scope and not verified: SQL execution, full snapshot reconstruction, cost/time/ranking, 1222/Rent, other topologies, public HTTP contract, hot reload and benchmark.

## Outcome: COMPLETED

Reviewer shortcut: `export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5; ./gradlew --offline test --rerun-tasks`. Fixtures are `src/test/resources/task-002/sources.json` plus the tracked `reference/` files it names.
