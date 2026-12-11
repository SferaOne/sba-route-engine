# Implementation report — TASK-006 public-rate structural verification (rework 1)

## 1. Candidate changes / files

Rework of the reviewer findings on candidate `fa42bbf0f93d5b985f722594b3d8b13005f52536`.
Only the approved Implementer paths were touched; no production code, dependency, build
configuration, reference file, baseline test or approved SDD was changed.

| File | Change |
| --- | --- |
| `src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java` | Updated the existing TASK-006 test: presentation projection/details are now derived from `RouteCandidate`; key diagnostics run before aggregate counts; the `client_id` predicate compares the exact numeric value. Added two targeted tests for the fixed filter and key diagnostics. |
| `specs/TASK-006/implementation.md` | This rework report. |

`specs/TASK-006/status.json` and `specs/TASK-006/review.md` are workflow-managed. This implementation
did not edit them. No `change-request.md` is required: the review found no contradiction with the
approved spec, plan or tasks.

| Review finding | Resolution |
| --- | --- |
| P1 · AC-003: JSON projection and details were built from the tree, so Java `operationPlace`/leg-type mutations were invisible in `comparePresentation` | `comparePresentation` now uses `candidate.placeFrom()` for `base_place_from`, `projectedPlace(candidate)` for `base_place_to` (Sea → Road uses `operationPlace`; all other topologies use `placeTo`), and builds detail pairs from `candidate.deliveryTypes()` plus the actual type of the tree-selected operation. The tree row supplies only the detail ID prefix and the selected operation ID. |
| P2 · AC-002: aggregate count assertions pre-empted missing/repeated key diagnostics | `candidateKeyIssues` now produces `key=... field=key expected=exactly one candidate actual=missing|repeated xN` for every expected key and every grouped key before `assertEquals(330, ...)` and the uniqueness count. |
| P2 · AC-001: `asInt()` truncated `0.5` and `4294967296` to zero | `isPublic` now requires `isNumber()` and `decimalValue().signum() == 0`; `0` and `0.0` stay public, while `0.5`, `4294967296`, the string `"0"` and non-zero numbers are excluded. |

## 2. Commands, exit codes, actual results

All commands from the repository root with
`JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` and the Gradle wrapper.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-006` | 0 | `REWORK_REQUIRED` (attempt 1, candidate `fa42bbf...`) |
| `java -version` | 0 | Corretto 21.0.5, OpenJDK 21.0.5+11-LTS |
| `./gradlew --version` | 0 | Gradle 8.12.1; launcher JVM 21.0.5 |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 6s`; JUnit XML: 8 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 36s` |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 39s`; 22 suites, 168 tests, 0 failures, 0 errors, 0 skipped |
| `git diff --check` | 0 | no whitespace errors |
| `git diff --name-status 30e11da0e220034c3a160f4aae60c04937b643cc` | 0 | `A` implementation.md, review.md and the test; `M` workflow `status.json` |
| `git diff --numstat fa42bbf0f93d5b985f722594b3d8b13005f52536 -- src/test/.../Task006PublicRatesTest.java` | 0 | 135 insertions, 46 deletions in the test |

The working tree relative to the reviewed candidate is:

```text
 M specs/TASK-006/implementation.md
 M src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java
```

`specs/TASK-006/status.json` was already modified by the workflow before this rework and was not
edited here. The full suite is 22 suites / 168 tests (160 baseline + 8 TASK-006). The target test grew
from 6 to 8 tests; no baseline test or resource changed.

## 3. AC evidence

### AC-001 — immutable sources, public filter and tree controls — PASS

Test `verifiesManifestPublicFilterAndTreeControls` plus `filtersClientIdByExactNumericZero`.

- All eight source SHA-256 values and logical row counts match the approved manifest; the saved
  request, tree and JSON SHA-256 values also match.
- Saved request: `on_date = 2024-04-03`, `place_from = 2`, `place_to = 72`, `unit_code = 8`,
  `client_id = 112`. The controlled build moment is `2024-04-05T00:00:00+03:00`, separate from the
  request date.
- The JSON has 254 objects / 738 details. Exact numeric `client_id = 0` gives 253 unique public keys
  / 735 details; the individual key `4ba60002d85ccb7d3c63a3ad7ad51ac2` (`client_id = 112`) is
  excluded.
- The saved tree has 176 856 rows; every public key has exactly one row, all 253 public rows have
  `base_place_to_id = 72`, and every JSON `date_to` equals the linked tree `date_to`.
- The filter test proves the fixed predicate: `0` and `0.0` are public; `0.5`, `4294967296`, `"0"`
  and `1` are not. This reproduces the reviewer's probe without truncation.
- Actual stdout: `TASK-006 AC-001: ... public 253 / 735; excluded [4ba60002...]; ...`.

### AC-002 — one joint candidate per public key and admissible operations — PASS

Test `matchesEveryPublicKeyWithExactlyOneJointCandidate`, with
`reportsMissingAndRepeatedCandidateKeysWithMultiplicity` covering the diagnostics.

- Joint search returns 330 candidates with 330 distinct keys: 10 direct, 2 end-to-end,
  139 Sea → Rail, 121 SOC Sea → Rail and 58 Sea → Road.
- All 253 public keys have exactly one candidate; the individual key is among the 77 outside keys.
  The outside split is 32 Sea → Rail, 25 SOC Sea → Rail, 20 Sea → Road.
- Ordered `rateIds` and `deliveryTypes` equal the tree `ids` and `services`; Java `placeFrom`/
  `placeTo` equal the tree base places; the tree-selected operation ID is present in the candidate
  operation set, and 952/519 have empty sets.
- Diagnostic ordering: removing the public probe key `923067f2fbad43c4cb6631dbbfdae021` now reports
  `key=923067f2... field=key expected=exactly one candidate actual=missing` before the 330 count.
  Duplicating a candidate reports `actual=repeated x2` before the uniqueness/count assertions. The
  new unit test exercises both cases directly.
- Actual stdout: `TASK-006 AC-002: joint candidates 330; public matched 253; outside 77 [...]`.

### AC-003 — detail multisets, delivery projection and operation links — PASS

Test `matchesDeliveryProjectionAndDetailMultisets` and the Java-side mutations in
`rejectsOperationPlaceAndDetailMismatchesWithKeyAndField`.

- Presentation is now checked against the Java candidate, as required by rules 3–4:
  `jsonBasePlaceFrom` from `candidate.placeFrom()`; `jsonBasePlaceTo` from `operationPlace` for
  Sea → Road (`[215, 1222]`) and from `placeTo` for the other topologies. Detail pairs use the tree
  row ID prefix, `candidate.deliveryTypes()` and the actual type of the tree-selected operation.
- All 253 keys match the 735 JSON `(detail[].id, detail[].type_id)` pairs with multiplicity. The
  projection is 72 → 215, 65 → 21 and 59 → 17; topology counts in matrix order are 107, 96, 38, 10
  and 2; there are 145 Drop Off and 96 Rent links.
- The reviewer's two P1 probes are now rejected by `comparePresentation` on the sample copy:
  Java `operationPlace` 59 → 65 gives `key=route-road field=jsonBasePlaceTo`; Java leg type
  1222 → 214 gives `key=route-road field=details`.
- Actual stdout: `TASK-006 AC-003: details 735; projection {59=17, 65=21, 72=215}; topologies
  [107, 96, 38, 10, 2]; ... drop off links 145; rent links 96`.

### AC-004 — permutation accepted; mutations rejected with key and field — PASS

- `acceptsPermutationOfObjectsAndDetailRows` reverses the runtime objects and each JSON detail list;
  both comparators remain clean.
- `rejectsMissingAndRepeatedKeysWithKeyAndField`: missing and repeated keys are reported with
  `field=key`.
- `rejectsOperationPlaceAndDetailMismatchesWithKeyAndField` covers, one mutation at a time:
  wrong operation ID (`field=operationIds`), wrong JSON place (`field=jsonBasePlaceTo`), changed Java
  `operationPlace` (`field=jsonBasePlaceTo`), changed Java leg type (`field=details`), wrong detail
  type (`field=details`) and an extra repeated detail (`field=details`). Every message includes the
  key and field.
- `reportsMissingAndRepeatedCandidateKeysWithMultiplicity` covers the integration diagnostic path
  added for the P2 finding.
- All mutations are in-memory; the saved SQL/CSV/JSON files remain the immutable source.

### AC-005 — target test and accepted baseline on Java 21 — PASS

- Corretto 21.0.5; Gradle 8.12.1 with the JDK 21 launcher.
- Offline `clean build` exits 0. Target test: 8 tests, 0 failures/errors/skips. Full suite: 22
  suites / 168 tests, 0 failures/errors/skips. The 160 baseline tests are unchanged.
- `git diff --check` exits 0. vs the approved base only `implementation.md`, the reviewer-owned
  `review.md`, the TASK-006 test and the workflow `status.json` transition are present; no protected
  path, dependency, build file or baseline test changed.

## 4. Deviations / CR / blockers

**No CR.** The review findings were fixed inside the approved test path and implementation report;
no assertion was weakened and no approved contract changed.

The earlier memory workaround is retained: the full extracts are released after the compact
expected/runtime state is built, and no full by-ID Drop Off/Rent indexes are created. The final full
suite passes in the shared Gradle test JVM; no heap or build configuration was changed.

Limits of the evidence (unchanged from the approved scope):

1. The tree and JSON were not regenerated; only the saved evidence is compared.
2. Final SQL selection, money/currency conversion, durations, ranks, array order and full public JSON
   reproduction remain outside TASK-006.
3. The 77 candidates outside the 253-key public slice are reported, including the individual
   `4ba60002d85ccb7d3c63a3ad7ad51ac2`; they are not treated as expected public routes.
4. The tree-selected operation must be one of the Java-admissible operations; a candidate with
   several admissible operations is not reduced to the single SQL choice except through the tree
   control.
5. No status change, commit or push was made; the human registers the new candidate and submits.

## 5. Outcome

**COMPLETED** — all three review findings are fixed and covered by tests. The real-data AC-001–003
counts are unchanged, the reviewer's P1 probes and P2 diagnostics are reproduced as failing cases,
the filter now rejects numeric non-zero values exactly, and the target plus complete offline baseline
pass on Java 21. Ready for human submission and re-review.
