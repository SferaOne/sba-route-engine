# Implementation report — TASK-003 SOC Sea + Rail + SOC Rent

Attempt 2 (rework) addresses review finding P2: Rent now gates the leg search instead of being
checked after Sea and Rail have already been searched.

## 1. Candidate changes / files

Added the TASK-003 SOC slice beside the accepted TASK-002 Drop Off search. No dependency, build configuration or SQL change.

| File | Change |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/Rate.java` | Added exact `summa` (`BigDecimal`), `currencyId` and `curCode`, plus `SOC_SEA = 995` and `RENT = 996`. NULL stays NULL and is distinct from zero. |
| `src/main/java/com/sba/routeengine/search/RateCsvLoader.java` | Parses `summa`, `currency_id`, `cur_code` when the header projects them; an absent column stays `null`. Malformed amounts report file, line and field. |
| `src/main/java/com/sba/routeengine/search/SeaUnit.java` | Added an explicit delivery-type root overload. The TASK-002 `roots(request, parameters)` delegates with type 215; SOC uses 995 with the same M-01 predicates. |
| `src/main/java/com/sba/routeengine/search/RailUnit.java` | Split the common M-01–M-04 Sea/Rail joint from the Drop Off `place_across` binding. The existing 4-argument method keeps its exact TASK-002 behaviour; SOC uses the common joint. |
| `src/main/java/com/sba/routeengine/search/RentUnit.java` | New Rent catalog indexed by direction. `direction(request)` selects type 996, transporter 12254, request base places and equipment; `matching(candidates, sea, rail)` checks normalized alarm and the inclusive pair-end period over those same candidates. |
| `src/main/java/com/sba/routeengine/search/SocResult.java` | New composite result with the three original components, pair places/interval and `MD5("socSeaId,railId")` key. |
| `src/main/java/com/sba/routeengine/search/SocAmbiguityException.java` | New explicit diagnostic naming the pair legs and every matching Rent ID. |
| `src/main/java/com/sba/routeengine/search/SocSearchOrchestrator.java` | New SOC entry: Rent direction → empty stops before legs → 995 root → common Rail joint → pair Rent check. Zero applicable rents exclude the pair, one builds a result, several raise the ambiguity diagnostic to the caller. |
| `src/test/java/com/sba/routeengine/search/SearchFixture.java` | Test builders for SOC Sea, Rent and original money fields. |
| `src/test/java/com/sba/routeengine/search/RentUnitTest.java` | 6 tests: direction/type/transporter/equipment/alarm, both inclusive period boundaries, later Rent start, ignored external points/`place_across`/parties, NULL dates, normalized NULL alarm. |
| `src/test/java/com/sba/routeengine/search/SocSearchOrchestratorTest.java` | 8 tests: composite result and money, pair/Rent correlation, zero exclusion, ambiguity IDs and message, no Drop Off `place_across`, 995-only roots and build moment, no leg calls when the Rent direction is empty, unchanged error propagation with a valid Rent direction. |
| `src/test/java/com/sba/routeengine/search/SocProjectionTest.java` | 3 tests: exact money parsing, NULL vs `0.00`, malformed sum diagnostic, baseline header without money columns. |
| `src/test/java/com/sba/routeengine/search/SocReferenceDatasetTest.java` | 7 real-data tests: digests/control components, positive and negative control pairs, 64 152 observed pairs, Ningbo → Москва / JSON observation, request slice vs direct enumeration, documented extras. |
| `src/test/resources/task-003/sources.json` | SOC manifest: paths, SHA-256, row counts, controlled missing values, control pairs, observed slice and request-slice expectations. |

No file under `reference/`, no TASK-001 baseline, no TASK-002 SDD, no approved TASK-003 spec/plan/tasks and no build file was changed. `specs/TASK-003/status.json` was already modified before this work and was not edited.

## 2. Commands, exit codes, actual results

All commands from the repository root with `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` and the Gradle wrapper.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `java -version` | 0 | Corretto 21.0.5 (OpenJDK 21.0.5+11-LTS) |
| `./gradlew --version` | 0 | Gradle 8.12.1; launcher JVM 21.0.5 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 8s` |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.*' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 6s`; 10 suites, 67 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 8s`; 17 suites, 131 tests, 0 failures, 0 errors, 0 skipped |
| `git diff --check` | 0 | no whitespace errors |
| `git diff --exit-code -- reference/ ARCHITECTURE.md .ai/project.md .ai/adr/ docs/ specs/TASK-001/ specs/TASK-002/ specs/TASK-003/spec.md specs/TASK-003/plan.md specs/TASK-003/tasks.md build.gradle settings.gradle gradle/ gradlew gradlew.bat` | 0 | empty diff |
| `python3 scripts/workflow.py check TASK-003` | 0 | `REWORK_REQUIRED`; frozen spec/plan/tasks hashes still match |

JUnit XML breakdown: TASK-001 verification 7 suites / 64 tests; TASK-002 6 suites / 43 tests; TASK-003 4 suites / 24 tests. All 0 failures, 0 errors, 0 skipped.

Reference digests used and verified in the test:

| File | SHA-256 |
| --- | --- |
| SOC Sea | `b43fdfdd0fd2887266c8afa694a7703fd54ef23bc0cf94471d47f1a6a68e7012` |
| Rail | `6db18bb359447819d5b51e2fedffbfc272afdd0d030a6986c81061f55c6fc11d` |
| SOC Rent | `2ea7338fb7793c270af4dab1062db41d5d629be9f3990da19cff99b03244e88e` |
| Tree `prc_rate_tree_202612031324.csv` | `4b301e2b040bdc23e8b2b049e66eec731ebd980dfbc733573d867eef4e240d6a` |
| JSON `result.json` | `96ed11cec6ae905621157f0ef60a289267c1358231859063b6482a33f06b4319` |

Loaded logical rows: SOC Sea 60 327, Rail 16 779, SOC Rent 110 716.

## 3. AC evidence

### AC-001 — real rows, identity and exact original money; explicit missing-field context — PASS

- The manifest pins the three sources, the tree and the JSON by SHA-256; `SocReferenceDatasetTest` recomputes the tree and JSON digests and `RateCsvLoader` verifies the three source digests.
- Control components loaded from the real rows:
  - SOC Sea `1792328`: `800.00 / 840 / USD`
  - Rail `1835980`: `240500.00 / 810 / RUR`
  - Rent `1787762`: `1654.00 / 840 / USD`
- `SocProjectionTest` keeps `0.00` as `BigDecimal("0.00")` and keeps an empty amount and empty currency as `null`; a malformed amount reports the field and line.
- Missing `client_id`, `is_agent` and `condition_id` remain explicit through `controlledMissingValues` in the manifest.
- Protected-path diff is empty.

### AC-002 — Rent limits whole-route O/D; linked search equals direct enumeration — PASS

- Positive control `1792328,1835980` links Rent `1787762`; pair interval `2024-04-03..2024-04-15`; key `121c8c477e852494ad75172997a9dda3`.
- Negative control `1808393,1827511` has no matching Rent and is absent from the SOC result.
- `RentUnitTest` changes one field at a time: direction, equipment, alarm, Rent transporter, type, external points, `place_across` and commercial parties. Both inclusive period boundaries, a Rent start later than the pair start, NULL dates and normalized NULL alarm are covered.
- `SocReferenceDatasetTest.matchesDirectEnumerationOnTheRequestSlice` compares the orchestrator with a test-local nested enumeration over the same inputs: the maps are equal, with 121 pairs.
- `SocSearchOrchestratorTest.keepsCorrelationBetweenEachPairAndItsRent` proves the Rent is attached to its own pair, not to a Cartesian combination.
- `SocSearchOrchestratorTest.skipsLegSearchWhenNoRentDirectionMatches` proves SOC-01 ordering: an empty Rent catalog and a Rent for another destination both return the empty result with zero Sea and zero Rail calls. Rent is selected before the legs, and the same candidates are reused for the pair alarm and pair-end check.

### AC-003 — Rent applicability and multiplicity on the observed pairs — PASS

- Independent parsing of the tree found 64 152 rows with `services = {995,214}`.
- Independent predicate and `RentUnit.matching` agree on every row: 26 904 with no Rent, 37 248 with exactly one, 0 with several.
- Every stored `rent_rate_id` is the computed single ID; keys and pair intervals match the tree.
- Ningbo → Москва, equipment 8: 119 observed pairs with exactly one Rent.
- The saved JSON contains 96 keys with detail types 995 and 214; all 96 are inside the 119 observed keys, and 23 observed keys are absent from the JSON, consistent with the documented observation boundary.

### AC-004 — zero excludes; ambiguity has an explicit diagnostic — PASS

- A pair with no Rent is excluded in `SocSearchOrchestratorTest.excludesPairWithoutRent` and on the real negative control.
- `SocSearchOrchestratorTest.throwsExplicitAmbiguityWithPairAndRentIds` adds a second matching Rent to a positive copy and verifies a `SocAmbiguityException` reaching the caller with leg IDs `111/222` and Rent IDs `333/444` in the message and accessors.
- `SocSearchOrchestratorTest.propagatesRootFailureUnchanged` now supplies a valid Rent direction, so unchanged Sea error propagation is still exercised while Rent gates the search.

### AC-005 — accepted TASK-001/TASK-002 checks preserved; reproducible offline build — PASS

- Full suite: 17 suites / 130 tests / 0 failures / 0 errors / 0 skipped. TASK-001 is 64 tests and TASK-002 is 43 tests, unchanged.
- `clean build`, both test commands and `git diff --check` exited 0 offline on Corretto 21.0.5.
- No dependency or build-file change.

## 4. Deviations / CR / blockers

**No blocking CR.** The following are explicit limits of this slice:

1. The tree was not rebuilt. Only the 64 152 already observed pairs are compared, as required by the spec; re-running SQL and full-tree completeness are not claimed.
2. The reconstructed Ningbo → Москва request slice yields 121 pairs: the 119 observed pairs plus `1792469,1835881` and `1792751,1835878`. Both pass the recovered CSV predicates but are absent from the saved tree, matching the approximate-reconstruction boundary documented for TASK-002. They are pinned as `knownExtraPairs` in the manifest, and every observed pair is reproduced.
3. Rent is selected first by the request base places and equipment, and an empty direction returns before any Sea/Rail search. The found direction is the request base places, exactly the places the 995 root and Rail destination owners use, so the leg search stays limited to the same direction without a new DTO or layer.
4. Money columns are parsed when projected and stay `null` when absent, so the accepted TASK-002 loader headers remain valid. All TASK-003 sources project `summa`, `currency_id` and `cur_code`.
5. Out of scope, unchanged: `is_auto` / multiple-Rent materialisation and SQL `LIMIT 1` choice, currency conversion, final price, transit time, ranking, JSON API and mixed 215/995 routes.
6. `specs/TASK-003/status.json` had a pre-existing working-tree modification (`DRAFT` → `APPROVED` with hashes); it was read-only for this work. No commit or status change was made.

## 5. Outcome

**COMPLETED.** Attempt 2 resolves review finding P2: Rent now gates the leg search, and the Sea error-propagation test uses a valid Rent direction. TASK-003 remains implemented in the allowed paths, all approved commands pass offline, and all five acceptance criteria have executable evidence. The result is ready for human submission and independent review.
