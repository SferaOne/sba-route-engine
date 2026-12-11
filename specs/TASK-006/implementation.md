# Implementation report — TASK-006 public-rate structural verification

## 1. Candidate changes / files

Added one test file in the approved `com.sba.routeengine.search` package. No production code,
dependency, build configuration, reference file, baseline test or approved SDD was changed.

| File | Change |
| --- | --- |
| `src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java` | New integration test and in-memory mutation tests. The expected side is independently reparsed from the saved tree, saved JSON and the eight rate extracts; the production `JointSearchOrchestrator` is called only for the actual side. |

`specs/TASK-006/status.json` is workflow-managed. It was already `APPROVED` when this work started;
this implementation did not change it. No `change-request.md` is required: no contradiction with the
approved spec, plan or tasks was found.

## 2. Commands, exit codes, actual results

All commands from the repository root with
`JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` and the Gradle wrapper.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `tk-check TASK-006` | 127 | `zsh: command not found: tk-check`; the interactive aliases were not loaded in this shell. |
| `python3 "$HOME/.workflow/workflow.py" check TASK-006` | 0 | `APPROVED` |
| `java -version` | 0 | Corretto 21.0.5, OpenJDK 21.0.5+11-LTS |
| `./gradlew --version` | 0 | Gradle 8.12.1; launcher JVM 21.0.5 |
| First `./gradlew --offline clean build` | 1 | `OutOfMemoryError: Java heap space` in the shared Gradle test worker while a second full copy of the eight extracts was being indexed. No assertion failed. The test was changed to release the full extracts after building the compact comparison state and to avoid full by-ID maps; see section 4. |
| Final `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 37s` |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 6s`; JUnit XML: 6 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 37s`; 22 suites, 166 tests, 0 failures, 0 errors, 0 skipped |
| `git diff --check` | 0 | no whitespace errors |
| `git diff --name-status 30e11da0e220034c3a160f4aae60c04937b643cc` | 0 | only `M	specs/TASK-006/status.json`; the new test and this report are still untracked pending human submission |

The final working tree is:

```text
 M specs/TASK-006/status.json
?? src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java
?? specs/TASK-006/implementation.md
```

The full-suite XML has 22 suites / 166 tests / 0 failures / 0 errors / 0 skipped. The new suite is
`Task006PublicRatesTest` with 6 tests. The baseline before this task was 21 suites / 160 tests; no
baseline test was changed.

## 3. AC evidence

### AC-001 — immutable sources, public filter and tree controls — PASS

Test `verifiesManifestPublicFilterAndTreeControls`; the digests and source counts are loaded and
asserted in `@BeforeAll` through the independent `Task004Csv` reader and the production
`RateCsvLoader` with the explicit missing-column policy.

- All eight source SHA-256 values and logical row counts match the approved manifest; the saved
  request, tree and JSON SHA-256 values also match.
- Saved request: `on_date = 2024-04-03`, `place_from = 2`, `place_to = 72`, `unit_code = 8`,
  `client_id = 112`. The controlled build moment is asserted exactly as
  `2024-04-05T00:00:00+03:00` and is different from the request date.
- The JSON contains 254 objects / 738 details. The numeric `client_id = 0` filter gives 253 unique
  keys / 735 details; one object is excluded with key
  `4ba60002d85ccb7d3c63a3ad7ad51ac2` and `client_id = 112`.
- The saved tree has 176 856 rows. Every public key has exactly one tree row; all 253 public tree
  rows have `base_place_to_id = 72`, and all JSON `date_to` values equal the linked tree `date_to`.
- Actual stdout: `TASK-006 AC-001: digests of 8 sources, tree, JSON and request verified; JSON 254
  objects / 738 details; public 253 / 735; excluded [4ba60002...]; tree rows per key {1=253};
  date_to matches 253; base delivery 72 for 253; tree rows 176856`.

### AC-002 — one joint candidate per public key and admissible operations — PASS

Test `matchesEveryPublicKeyWithExactlyOneJointCandidate`.

- The joint search over the full controlled input returns 330 candidates with 330 distinct keys:
  10 direct, 2 end-to-end, 139 Sea → Rail, 121 SOC Sea → Rail and 58 Sea → Road. This matches the
  accepted TASK-004 baseline.
- All 253 public keys have exactly one candidate; no key is missing or repeated. 77 candidate keys
  are outside the public slice; they are reported, not silently merged. Their topology split is
  32 Sea → Rail, 25 SOC Sea → Rail and 20 Sea → Road. The individual key
  `4ba60002d85ccb7d3c63a3ad7ad51ac2` is explicitly among those outside keys.
- For all 253 public candidates, ordered `rateIds` and `deliveryTypes` equal the tree `ids` and
  `services`; Java `placeFrom`/`placeTo` equal the tree base places. The chosen Drop Off/Rent ID
  from the tree is present in the candidate operation set; 952 and 519 have empty sets. The
  operation IDs of the full candidate set are also checked against their source extracts
  (`delivery_type` 259/996).
- Actual stdout: `TASK-006 AC-002: joint candidates 330; public matched 253; outside 77 [...]`.

### AC-003 — detail multisets, delivery projection and operation links — PASS

Test `matchesDeliveryProjectionAndDetailMultisets`.

- The expected detail multiset is built from the linked tree row ID and service types, with the
  operation type taken from its actual Drop Off (259) or Rent (996) source row. All 253 keys match
  the 735 JSON `(detail[].id, detail[].type_id)` pairs with multiplicity preserved.
- The JSON `base_place_to` projection is 72 → 215, 65 → 21 and 59 → 17. The Sea → Road projection
  uses the Road origin (`operationPlace`), equal to the tree `place_from`; other topologies use the
  Java base delivery place. All projections and base origins match.
- Topology counts in matrix order are 107 Sea → Rail, 96 SOC Sea → Rail, 38 Sea → Road, 10 direct
  and 2 end-to-end; 38 Sea → Road and 215 other projections are reported separately. There are 145
  Drop Off links and 96 Rent links, all verified against the source extracts.
- The structural and presentation comparators both return no differences for the real data; a
  non-empty difference would print the key, field, expected and actual value.
- Actual stdout: `TASK-006 AC-003: details 735; projection {59=17, 65=21, 72=215}; topologies
  [107, 96, 38, 10, 2]; Sea->Road 38, others 215; drop off links 145; rent links 96`.

### AC-004 — permutation accepted; mutations rejected with key and field — PASS

- `acceptsPermutationOfObjectsAndDetailRows` reverses the runtime object list and each JSON detail
  list. Both comparators remain empty.
- `rejectsMissingAndRepeatedKeysWithKeyAndField` removes a key and duplicates another; the failure
  names the key and `field=key`.
- `rejectsOperationPlaceAndDetailMismatchesWithKeyAndField` checks, one mutation at a time: an
  operation ID not present in the candidate set (`field=operationIds`), a wrong projected place
  (`field=jsonBasePlaceTo`), a wrong detail type (`field=details`) and an extra repeated detail
  (`field=details`). Each failure message includes the key and field.
- The mutations operate on in-memory copies only; the saved SQL/CSV/JSON files remain the immutable
  source of the real scenario.

### AC-005 — target test and baseline on Java 21 — PASS

- `java -version` is Corretto 21.0.5; Gradle runs with the local JDK 21 toolchain.
- Final offline `clean build` exits 0. The target test exits 0 with 6 tests. The full suite exits 0
  with 22 suites / 166 tests / 0 failures / 0 errors / 0 skipped.
- `git diff --check` exits 0. The only tracked diff versus the approved base is the workflow-owned
  `specs/TASK-006/status.json`; no protected path, dependency or build file was changed by this
  implementation.

## 4. Deviations / CR / blockers

**No blocking CR.** The initial `clean build` failed with a test-worker `OutOfMemoryError` while the
new test held a second full copy of the eight extracts in the shared Gradle JVM. This was fixed
inside the approved test path without changing any assertion:

- the test no longer builds full `Map<Integer, Rate>` indexes over the Drop Off and Rent extracts;
  it keeps only the operation IDs actually referenced by the tree or the candidate set;
- after the compact expected/runtime state is built, the eight full `RateSet`s are released
  (`sources = null`) so later verification suites can use the shared test heap.

The final full-suite run passes. No build configuration, test heap setting, dependency or baseline
test was changed.

Limits of the evidence:

1. The tree and JSON were not rebuilt or regenerated; only the already saved evidence is compared.
2. Final SQL selection, money/currency conversion, durations, ranks, array order and full public JSON
   reproduction remain outside TASK-006.
3. Candidates outside the 253-key public slice are reported (77 keys) but are not treated as
   expected public routes; the individual key `4ba60002d85ccb7d3c63a3ad7ad51ac2` remains outside the
   slice.
4. The selected operation of a candidate is checked to be admissible; a candidate with several
   admissible operations is not reduced to the single SQL choice except through the tree control.
5. `specs/TASK-006/status.json` remains workflow-managed; no status change, commit or push was made
   by this work.

## 5. Outcome

**COMPLETED** — the approved TASK-006 test and mutation checks are implemented, the independent
reference-side counts and hashes are asserted, the target test and the complete offline baseline pass
on Java 21, and the result is ready for human submission and independent review.
