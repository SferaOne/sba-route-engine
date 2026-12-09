# Implementation report — TASK-002

## Candidate changes / files

Production code, `src/main/java/com/sba/routeengine/search/`:

- `Rate` — immutable rate row with nullable SQL fields.
- `RateSet` — immutable working set with origin/destination indexes and duplicate-ID rejection.
- `SeaUnit`, `RailUnit`, `DropOffUnit` — data owners. Each owns its `RateSet`; no unit reads another unit's indexes.
- `SearchOrchestrator` — orders the Sea and Drop Off branches, binds Rail, composes candidates. Branch exceptions are not caught.
- `Candidate` — pair identity, interval, admitted Drop Off IDs and `MD5("seaId,railId")` key.
- `SearchRequest`, `SearchParameters`, `ReferenceDirectories` — explicit request and rule parameters.
- `RateCsvLoader`, `MissingColumns`, `RateSourceException` — source integrity, header contract and diagnostics.

Tests, `src/test/java/com/sba/routeengine/search/` and `src/test/resources/task-002/sources.json`:

- `SearchFixture`, `SeaUnitTest`, `RailUnitTest`, `DropOffUnitTest`, `SearchOrchestratorTest`, `RateCsvLoaderTest`, `ReferenceDatasetTest`.
- Manifest records source paths, SHA-256, row counts, request, parameters, controlled missing values and the expected tree selection.

No file under `reference/`, `specs/TASK-001/`, the approved spec/plan/tasks or the baseline verification tests was modified. `status.json` was left to the human workflow.

## Commands, exit codes, actual results

Environment: `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`, Java 21.0.5 Corretto, Gradle 8.12.1.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `java -version` | 0 | `openjdk version "21.0.5" 2024-10-15 LTS` |
| `./gradlew --version` | 0 | Gradle 8.12.1, launcher JVM 21.0.5 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 7s`, 7 tasks executed |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.*' --rerun-tasks` | 0 | `BUILD SUCCESSFUL` |
| `./gradlew --offline test --rerun-tasks` | 0 | 13 suites, **93 tests, 0 failures, 0 errors, 0 skipped** |
| `git diff --check` | 0 | no whitespace errors |

Search suites: 29 tests (`DropOffUnitTest` 4, `RailUnitTest` 6, `RateCsvLoaderTest` 6, `ReferenceDatasetTest` 6, `SeaUnitTest` 3, `SearchOrchestratorTest` 4). Baseline TASK-001 suites: 64 tests, all passed unchanged.

Real-source identity (manifest values, verified again in the test): Sea 191 270 rows / `97165415…ab81115`, Rail 16 779 / `6db18bb3…6fc11d`, Drop Off 22 784 / `eafba17e…971a27`, tree 137 selected pairs / `4b301e2b…240d6a`.

## AC evidence

- **AC-001 — passed.** `RateCsvLoaderTest` covers SHA-256 mismatch, absent `client_id`/`is_agent` policy requirement, missing mandatory value with file/line/field, malformed date, quoted fields and the explicit missing-column values. `ReferenceDatasetTest` loads the tracked projections and verifies file hashes and exact row counts. `RateSet` is immutable and rejects duplicate IDs; indexes are built only for origin/destination place. Owners are separate classes; `SeaUnit` returns roots, `RailUnit` receives only a Sea `Rate`, `DropOffUnit` receives Sea and Rail; the orchestrator holds no owner's index.
- **AC-002 — passed.** `ReferenceDatasetTest.matchesStraightSequentialEnumerationOnSameInputs` compares the whole real-input candidate map (pair → Drop Off ID set) with a straight nested enumeration and gets exact equality. `SearchOrchestratorTest.keepsCorrelationBetweenEachSeaAndItsRail` mixes two Seas and two Rails; only the correlated pairs survive. `doesNotRequireEqualRailAndDropOffDestinationPoints` asserts Rail destination point 194 and Drop Off point 4581 for the single-operation example.
- **AC-003 — passed.** Negative/positive tests cover geography, equipment, alarm, Sea/Rail external point, charterer, NAK client, place 58, agent substitution 8332/condition 99, strict pair interval, build-date cut-off, NULL ends/points/alarm, unknown destination and both inclusive Drop Off period boundaries.
- **AC-004 — passed.** `findsSingleOperationExample` returns `{1808366}`, interval 2024-04-01…2024-04-30, key `0c978248…1491aa`. `findsBothOperationsOfAmbiguousPair` returns `{1792274, 1835875}`, key `8db607fd…1d6d34`. `reproducesEveryObservedNingboMoscowPairAndOperation` finds all **137** tree pairs, verifies each saved Drop Off ID belongs to the computed set and recomputes the MD5 key independently: **131** pairs have one operation, **6** have two. `excludesPairWithoutDropOff` confirms the no-operation pair is absent.
- **AC-005 — passed (scope of this run).** Full baseline run: 64 TASK-001 tests green together with the new 29. The report distinguishes observed SQL, controlled conditions and the unresolved parts below.

## Deviations / CR / blockers

- **Controlled values.** The saved view has no `client_id`/`is_agent` columns and blank `condition_id`, so the real-data run states them explicitly in the manifest (`0`, `false`, `0`). The NAK list is empty for the mass run because the full setting is not in the snapshot; NAK behaviour is covered by explicit unit cases. Reference-directory presence is the documented `assumeComplete()` controlled assumption, with an explicit-set test for missing place/point/contragent.
- **139 computed vs 137 observed.** The controlled replay finds the 137 observed pairs plus the two already documented pairs `1791863,1835881` and `1792145,1835878`. The test pins exactly this divergence; its cause remains open in the specification, and per spec the 137 rows are the acceptance criterion, not full reconstruction.
- No new CR. The earlier TASK-002 change request is resolved by the human `APPROVED` transition; no approved contract was changed.
- Out of scope and not verified: full snapshot reconstruction, SQL execution, cost/time/ranking, 1222/Rent, other topologies, public HTTP contract, hot reload and benchmark.

## Outcome: COMPLETED

Reviewer shortcut: `export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5; ./gradlew --offline test --rerun-tasks`. Fixtures are `src/test/resources/task-002/sources.json` plus the tracked `reference/` files it names.
