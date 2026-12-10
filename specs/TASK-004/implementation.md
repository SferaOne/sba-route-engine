# Implementation report — TASK-004 alternative route topologies

## 1. Candidate changes / files

Added the TASK-004 topologies beside the accepted TASK-002 and TASK-003 searches. No dependency,
build configuration, SQL or approved SDD change. The accepted `SearchOrchestrator`, `Candidate`,
`SocSearchOrchestrator` and `SocResult` contracts are preserved.

| File | Change |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/Rate.java` | Added `DIRECT = 952`, `END_TO_END = 519` and `ROAD = 1222`; the existing type constants are unchanged. |
| `src/main/java/com/sba/routeengine/search/DropOffUnit.java` | Added `operationsAt(placeTo, parameters)`; `atDestination(request, parameters)` now delegates to it. The existing compatibility and period predicates are reused unchanged. |
| `src/main/java/com/sba/routeengine/search/Candidate.java` | Extracted the existing MD5 implementation into package-private `keyOf(String)`; `keyFor(seaId, railId)` keeps its exact result. |
| `src/main/java/com/sba/routeengine/search/SingleRateUnit.java` | New local owner of ALT-01 roots for 952/519: type, both base places, equipment, optional origin external point, different ends and the build-moment cutoff. |
| `src/main/java/com/sba/routeengine/search/RoadConnection.java` | New pair result: one Road rate and every admissible Drop Off ID for that pair. |
| `src/main/java/com/sba/routeengine/search/RoadUnit.java` | New ALT-02–04 join from Sea 215 to Road 1222: normalized external point/alarm, equipment, requested destination, Road directories, strict date cut-offs and pair interval, effective Sea charterer with agent substitution, active NAK branch, and Drop Off at the Road origin. The Rail place-58 exception is deliberately not applied here. |
| `src/main/java/com/sba/routeengine/search/RouteCandidate.java` | New joint result: ordered source types and IDs, tree key, places, interval, operation IDs and optional operation place. Factories cover singles, Sea → Road, and the accepted Sea → Rail and SOC branches. |
| `src/main/java/com/sba/routeengine/search/JointSearchOrchestrator.java` | New composition of the two accepted orchestrators plus the 952/519 and Sea → Road searches; the result is sorted by key for determinism. |
| `src/test/java/com/sba/routeengine/search/SingleRateUnitTest.java` | 5 isolated ALT-01 tests: filters, external point when specified/absent/0, same direction variants, both single types, cutoff at midnight and after it. |
| `src/test/java/com/sba/routeengine/search/RoadUnitTest.java` | 10 isolated ALT-02–04 tests: join, external point, equipment, alarm/NULL, Road cutoff, strict pair interval, directories, place 58, agent 8332, NAK, both Drop Off boundaries, two operations and constraint mixing. |
| `src/test/java/com/sba/routeengine/search/JointSearchOrchestratorTest.java` | 2 tests: all five topologies with their operation contracts; correlation and multiplicity of same-direction variants. |
| `src/test/java/com/sba/routeengine/search/Task004Csv.java` | Independent test-only CSV parser (quoted fields, embedded newlines, logical row count, SHA-256, row lookup). It does not call the production loader/parser. |
| `src/test/java/com/sba/routeengine/search/Task004ReferenceDatasetTest.java` | 8 real-data tests covering AC-001–004: digests/rows/controls, diagnostics, 1 644 + 495 singles, request slices, all 9 378 Sea → Road rows, 58 reconstructed pairs, joint multiset and saved JSON projection. |
| `src/test/resources/task-004/sources.json` | Manifest: 8 source paths and SHA-256, logical row counts, build context, controlled missing values, controls, tree/JSON counts and known extras. |

No file under `reference/`, `docs/`, `ARCHITECTURE.md`, `.ai/`, an accepted SDD, a baseline test or
build configuration was changed. `specs/TASK-004/status.json` had a pre-existing working-tree
modification (`DRAFT` → `APPROVED` with frozen hashes); it was read-only for this work.

## 2. Commands, exit codes, actual results

All commands from the repository root with
`JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` and the Gradle wrapper.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `python3 scripts/workflow.py check TASK-004` | 0 | `APPROVED` |
| `java -version` | 0 | Corretto 21.0.5 (OpenJDK 21.0.5+11-LTS) |
| `./gradlew --version` | 0 | Gradle 8.12.1; launcher JVM 21.0.5 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 20s` |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.*' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 19s`; 14 suites, 92 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 20s`; 21 suites, 156 tests, 0 failures, 0 errors, 0 skipped |
| `git diff --check` | 0 | no whitespace errors |
| `git diff --exit-code -- reference/ docs/ ARCHITECTURE.md .ai/ specs/TASK-001/ specs/TASK-002/ specs/TASK-003/ specs/TASK-004/spec.md specs/TASK-004/plan.md specs/TASK-004/tasks.md build.gradle settings.gradle gradle/ gradlew gradlew.bat` | 0 | empty protected diff |

JUnit XML breakdown: TASK-001 verification 7 suites / 64 tests; TASK-002 6 suites / 43 tests;
TASK-003 4 suites / 24 tests; TASK-004 4 suites / 25 tests. All 0 failures, 0 errors, 0 skipped.

Manifest digests and logical rows (independently recomputed by `Task004Csv` and loaded through
`RateCsvLoader` with the explicit missing-column policy):

| Source | SHA-256 | Logical rows |
| --- | --- | ---: |
| 952 `direct/vw_prc_static_rate_202612031228.csv` | `a97bbcb43cb42e14ba635852e02ccaec29dc9e53f5fa714c93172edcee932078` | 43 623 |
| 519 `endtoend/vw_prc_static_rate_202612031225.csv` | `fa166a7223a8e1d879e9ac1b9b45f3c4a52a5e731f23a24911d910df33d158fe` | 39 900 |
| 1222 `car/vw_prc_static_rate_202612031204.csv` | `8827e4d648af9aef5a39864ce327d59379311e63c68f746ea664f3f76cd11565` | 4 206 |
| 215 `sea/vw_prc_static_rate_202612031215.csv` | `97165415d626faa2ca21899c670e08ab1fd6bc892301f7fc1011e80baab81115` | 191 270 |
| 214 `rail/vw_prc_static_rate_202612031309.csv` | `6db18bb359447819d5b51e2fedffbfc272afdd0d030a6986c81061f55c6fc11d` | 16 779 |
| 259 `dropoff/vw_prc_static_rate_202612031224.csv` | `eafba17ea412b0619372e24f4dd4c390f65629ab4112c6e35a46591407971a27` | 22 784 |
| 995 `socsea/vw_prc_static_rate_202612031232.csv` | `b43fdfdd0fd2887266c8afa694a7703fd54ef23bc0cf94471d47f1a6a68e7012` | 60 327 |
| 996 `rent/vw_prc_static_rate_202612031236.csv` | `2ea7338fb7793c270af4dab1062db41d5d629be9f3990da19cff99b03244e88e` | 110 716 |
| Tree `prc_rate_tree_202612031324.csv` | `4b301e2b040bdc23e8b2b049e66eec731ebd980dfbc733573d867eef4e240d6a` | 176 856 |
| JSON `result.json` | `96ed11cec6ae905621157f0ef60a289267c1358231859063b6482a33f06b4319` | 254 objects |

## 3. AC evidence

### AC-001 — real sources, original IDs, explicit missing-value policy — PASS

- The manifest pins all eight sources, the tree and the JSON. `Task004Csv.sha256/count` recomputes
  the digests and logical rows independently; the loaded counts equal the manifest.
- Control rows loaded from the real CSV files: 952 `1838911`, 519 `1815422`, Sea `1828033`,
  Road `1813157` and Drop Off `1828039`, including their places, periods, parties and amount/currency
  values. The controlled missing values are explicit: `client_id = 0`, `is_agent = false`,
  `condition_id = 0`.
- `Task004ReferenceDatasetTest.reportsHashMismatchAndMalformedField` submits a wrong digest and a
  malformed `id`; `RateSourceException` reports the expected/got digest and `line 2` / `field id`
  with `invalid integer 'bad-id'`.
- Protected-path diff is empty.

### AC-002 — 952 and 519 follow ALT-01 — PASS

- All 1 644 tree rows of `{952}` and all 495 rows of `{519}` were replayed: tree key equals
  `MD5(decimal rate ID)`, places, equipment and period equal the source rate, and no operation is
  attached.
- The controlled request `2 → 72`, equipment 8, build moment `2024-04-05T00:00:00+03:00`, no origin
  external point, returns exactly 10 direct and 2 end-to-end candidates, equal to independent CSV
  enumeration.
- Controls: 952 `1838911` key `923067f2fbad43c4cb6631dbbfdae021`, period `2024-04-01..2024-04-30`;
  519 `1815422` key `a05baa800e01c78214485d7fda3f56e7`, period `2024-04-01..2024-04-15`.
- `SingleRateUnitTest` changes one field at a time: other type, destination, origin, equipment, equal
  ends, `NULL` end, a `NULL` external origin (normalized to 0), an explicitly requested external
  point, a cutoff exactly at midnight of the build zone and after it, both topologies on the same
  direction and several candidates of one direction.

### AC-003 — Sea → Road and Drop Off correlation — PASS

- All 9 378 observed `{215,1222}` tree rows were checked independently: key equals
  `MD5("seaId,roadId")`, period equals `[max(from), min(to)]`, places/equipment equal the Road/Sea
  rates, and the ALT-02 join holds. Exactly 9 339 rows carry one operation, 39 carry none; every
  stored `drop_off_rate_id` belongs to the independently computed operation set and no observed row
  has several.
- The controlled request produces 58 pairs. The independent map (pair ID → period + operation set)
  equals the production map, so ID, period and operation are compared for every one of the 58.
  55 are observed in the saved tree; the three extras are pinned in the manifest:
  `1828000,1813175`, `1828123,1813157`, `1828135,1813160`.
- Positive control: `1828033,1813157`, Drop Off `1828039`, key
  `1642435f68033c3bf93ea7727e1f320c`, period `2024-04-01..2024-04-30`; delivery place 72, operation
  place 59 (Road origin).
- Negative control: `1814097,1813095` is a valid Sea → Road join to place 85 with equipment 6 but
  has no operation set, so the candidate is excluded.
- `RoadUnitTest` isolates the external join (including normalized NULL), equipment, alarm, Road
  directories, place 58, agent substitution 8332, the active NAK branch, strict Road cutoff, strict
  pair interval, both inclusive Drop Off boundaries, two admissible operations and invalid
  constraint mixing.

### AC-004 — five topologies coexist without losing multiplicity — PASS

- The joint result has 330 candidates: 10 direct, 2 end-to-end, 139 Sea → Rail with Drop Off,
  121 SOC Sea → Rail with Rent and 58 Sea → Road. Keys are unique. The multiset equals the
  independently prepared union of the five results.
- The saved JSON has 50 new-variant keys: 10 `{952}`, 2 `{519}` and 38 `{215,259,1222}`. Every key
  is present in the tree and in the joint result; detail type multisets, `is_direct`/`is_ete` flags
  and the observable delivery projection were checked. `base_place_to` projects the Road origin:
  59 for 17 objects and 65 for 21 objects; `detail[].id` is `<tree row id>_<type>`.
- All 108 saved `{214,215,259}` keys and all 96 saved `{214,995,996}` keys are present in the joint
  result, so the accepted branches keep their own candidates and operation contracts.

### AC-005 — accepted TASK-001/002/003 checks preserved — PASS

- Full suite: 21 suites / 156 tests / 0 failures / 0 errors / 0 skipped. TASK-001 remains
  64 tests, TASK-002 43 and TASK-003 24; TASK-004 adds 25.
- `clean build`, both test commands, `git diff --check` and the protected-path diff exited 0 offline
  on Corretto 21.0.5.
- No dependency, build-file or baseline-test change.

## 4. Deviations / CR / blockers

**No blocking CR.** The following are explicit limits of this slice:

1. The tree was not rebuilt. Only the already observed tree rows are compared; full-tree
   completeness and a re-run of the SQL call are not claimed.
2. The reconstructed controlled request yields 58 Sea → Road pairs: the 55 observed pairs and the
   three pinned extras. All three pass the recovered CSV predicates but are absent from the saved
   tree, consistent with the documented reconstruction/selection boundary. They are recorded in the
   manifest as `knownExtraPairs`.
3. The saved JSON selects 38 of the 58 reconstructed Sea → Road pairs; the report keeps the
   controlled search and the saved selection separate. JSON was not regenerated; only presence,
   detail identity/types and flags were compared.
4. 519 is a local PoC working set. Its production data ownership and full 519 decomposition remain
   open, as scoped by the approved spec.
5. Out of scope and unchanged: single 215/995 tree rows without a saved JSON example, three-leg
   routes, SQL `short`/`short_wp`, final `getRateList` selection, prices, transit time and ranks.
6. `specs/TASK-004/status.json` had a pre-existing working-tree modification; it was read-only for
   this work. No commit, push or status change was made.

## 5. Outcome

**COMPLETED.** TASK-004 implements the three approved topologies alongside both accepted branches,
verifies them against the saved CSV/tree/JSON evidence with independent test-side enumeration, and
passes every command from the approved plan offline. The result is ready for human submission and
independent review.
