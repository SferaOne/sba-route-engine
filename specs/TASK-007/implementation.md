# Implementation report — TASK-007 alternative search strategies

## 1. Candidate changes / files

The candidate adds an internal choice between the accepted active Meet-in-the-Middle search and a
sequential Sea → Rail search on the same immutable snapshot. It also returns local work counters per
request, strategy and topology. The standard `JointSearchOrchestrator.search` entry still runs the
active strategy; no public signature, dependency, build configuration, reference file or approved
SDD was changed. `specs/TASK-007/status.json` is workflow-managed and was not edited manually; its
diff against the base is the earlier workflow approval record, not a candidate change.

| File | Change |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/SearchStrategy.java` | New package-private `ACTIVE` / `SEQUENTIAL` choice. |
| `src/main/java/com/sba/routeengine/search/SearchCounters.java` | New local counters: root, continuation and local Drop Off/Rent stages; Merge attempts, rejections and result candidates. All counters and the snapshot are `long` so repeated stage calls cannot overflow. A virtual step is reconciled with the union of the rates it really inspected and the rows it returned (`examined(Rate)`, `examinedCount`, `passedCount`, `traceExamined`, `stopTrace`, `reconcile`). Parallel branches use separate instances merged after both finish. |
| `src/main/java/com/sba/routeengine/search/SearchRun.java` | New immutable result of one strategy: full candidate list plus a counter snapshot for each of the five topologies. |
| `src/main/java/com/sba/routeengine/search/JointSearchOrchestrator.java` | `search` now delegates to the active run; new package-private `run(request, parameters, strategy)` composes the five topologies and records separate counters. Single 952/519 candidates are counted without a Merge attempt. |
| `src/main/java/com/sba/routeengine/search/SearchOrchestrator.java` | Added the internal strategy entry. The active path keeps the two virtual-thread branches, early `place_across` binding and unchanged failure propagation. The sequential path uses `SeaUnit.roots`, the common `RailUnit.joint` and only then loads the destination catalog once, on the first admitted pair, and reuses that selection for the rest of the request. |
| `src/main/java/com/sba/routeengine/search/SeaUnit.java`, `SingleRateUnit.java` | Root-stage counters; public results unchanged. |
| `src/main/java/com/sba/routeengine/search/RailUnit.java` | The common joint stays virtual in `connections(sea, request, parameters)` and is wrapped by `joint(...)`. For an overriding subclass the wrapper traces the rates the joint really inspected and reconciles the Rail stage with the union of the inspected and the returned rows, so a partially overlapping override counts each distinct rate once. On the standard path (`getClass() == RailUnit.class`) the recorded delta already is that union, so no trace is allocated. The four-argument joint calls `joint(...)` and then applies `place_across`, keeping the examined count and setting the passed count to the admitted continuations. |
| `src/main/java/com/sba/routeengine/search/DropOffUnit.java` | Local Drop Off selection and compatibility counters; matching counts a passed operation only when a distinct operation ID is admitted. |
| `src/main/java/com/sba/routeengine/search/RoadUnit.java` | Accepted Sea → Road search with continuation counters; a Merge attempt is recorded after the local joint and before operation filtering, then a candidate or rejection. |
| `src/main/java/com/sba/routeengine/search/SocSearchOrchestrator.java` | Accepted SOC search with Merge attempt/candidate/rejection counters; it now enters the Rail stage through `RailUnit.joint`, so an overridden joint is accounted by its actual output. The TASK-003 ambiguity exception is unchanged. |
| `src/main/java/com/sba/routeengine/search/RentUnit.java` | Local Rent direction and pair-selection counters; direction results and matching results are unchanged. |
| `src/test/java/com/sba/routeengine/search/Task007SequentialStrategyTest.java` | New isolated tests for sequential rules, the agreed small counter scenario, SOC counters, single candidates, skipped stages, the overridden Rail joint in all three override forms and both strategies (including a partial overlap of inspected and returned rows), lazy destination loading and `long` counter accumulation. 18 tests. |
| `src/test/java/com/sba/routeengine/search/Task007ReferenceComparisonTest.java` | New accepted-snapshot comparison: 11 digests, standard/instrumented active equality, full 330 multiset, 253/735 public matrix, 77 outside candidates, order-independent field/multiplicity diagnostics and real control pairs. 8 tests. |
| `specs/TASK-007/implementation.md` | This report. |

No existing test, test resource, reference CSV/tree/JSON, build file or dependency was modified. The
working tree contains only the allowed `src/main/java/com/sba/routeengine/search/**` files, the two
new test files, this report and the workflow-managed `status.json`.

## 2. Commands, exit codes, actual results

All commands were run from the repository root with:

```sh
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
export PATH="$JAVA_HOME/bin:$PATH"
```

| Command | Exit | Actual result |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-007` | 0 | `APPROVED` (attempt 1); `REWORK_REQUIRED` attempt 2, attempt 3 and attempt 4 (attempts 2–4) |
| `java -version` | 0 | Corretto 21.0.5, OpenJDK 21.0.5+11-LTS |
| `./gradlew --version` | 0 | Gradle 8.12.1; launcher JVM 21.0.5 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 1m 1s`; JUnit XML: 24 suites, 194 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task007*Test' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 6s`; 2 suites, 26 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 6s`; 1 suite, 8 tests, 0 failures, 0 errors, 0 skipped |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 48s`; 24 suites, 194 tests, 0 failures, 0 errors, 0 skipped; baseline 22 suites / 168 tests, TASK-007 2 suites / 26 tests |
| `git diff --check` | 0 | no whitespace errors |
| `git diff --check 937781028af3b6e645a3a19718344fb2a0e13118` | 0 | no whitespace errors against the approved base |
| `git rev-parse HEAD` | 0 | `9dae5fb06e8443253b816b82c0a36150ee3e8df9` (attempt-3 candidate, also `status.candidate`) |
| `git diff --name-status 937781028af3b6e645a3a19718344fb2a0e13118` | 0 | only the allowed `src/main/java/.../search` files, the two new TASK-007 tests, `implementation.md`, `review.md` and workflow `status.json`; no baseline test/resource/build/dependency change |
| `git status --short` | 0 | six modified files of this attempt: `RailUnit`, `SearchCounters`, `Task007SequentialStrategyTest`, this report, the review record and the workflow-managed `status.json` |

TDD checkpoints observed while implementing:

- Before the API existed, the targeted TASK-007 tests failed to compile on the missing strategy,
  run and counter types.
- The isolated SOC counter test failed before Rent direction accounting: expected
  `operationsExamined=3, operationsPassed=2`, actual `1/1`.
- The direct-candidate counter assertion failed before result-candidate accounting: expected direct
  candidates `10`, actual `0`; the old strict snapshot invariant also rejected `mergeAttempts=0,
  candidates=10`.
- Each change was followed by the targeted tests and then by the full suite.
- In the rework the review findings were reproduced first. The review record documents the actual
  pre-fix behaviour of every finding (empty override returning the pair `29,245`, call order
  `[Drop Off, Rail]`, `IllegalArgumentException: Inconsistent search counters` at 2 147 483 648
  examined rows, and the positional `operationIds` diagnostic on a permuted multiset). The new
  tests assert exactly those observations. The two P1 defects were additionally re-introduced in a
  temporary working copy: the targeted run then reported
  `15 tests completed, 3 failed` (`standardEntryHonorsOverriddenCommonRailJoint`,
  `sequentialLoadsDestinationOnlyAfterAnAdmittedPair`, `sequentialReportsRailFailureBeforeDropOff`);
  both files were restored and the full suite was green again.
- In this attempt the remaining counter finding was reproduced the same way: disabling the
  reconciliation of the Rail stage in a temporary working copy made
  `countsOverriddenRailJointByItsActualOutput` and
  `countsSequentialOverriddenRailJointByItsActualOutput` fail together with four counter tests
  (`17 tests completed, 6 failed`); the file was restored and the suite was green again.
- The partial-overlap finding of attempt 3 was reproduced the same way: replacing the union of the
  inspected and returned rows with `Math.max` in a temporary working copy made
  `countsPartiallyOverlappingRailJointByTheUnionOfInspectedRates` fail with
  `continuationsExamined` `3` expected and `2` actual — the exact value the review reported — while
  the other 17 tests stayed green. The file was restored and the suite was green again.

The full JUnit XML is under `build/test-results/test/TEST-*.xml`. The accepted baseline suite counts
are unchanged: `SearchOrchestratorTest` 11 (including parallel execution and failure propagation),
`Task006PublicRatesTest` 8, and the other 20 baseline suites for 149 tests; 22 baseline suites /
168 tests in total. The two new suites add 8 + 18 = 26 tests, giving 194.

## 3. AC evidence

### AC-001 — one snapshot, one set of request/parameters, standard entry stays active — PASS

Test `Task007ReferenceComparisonTest.loadReferenceAndRunBothStrategies` reads the approved
`src/test/resources/task-004/sources.json` and verifies all 11 SHA-256 values before searching:
eight source CSVs plus the saved request, expected tree and expected JSON. The source row counts are
also checked against the manifest. Both strategies are run on the same `RateSet` instances, the same
`SearchRequest` (2 → 72, unit 8, external origin null) and the same `SearchParameters` (build moment
`2024-04-05T00:00:00+03:00`).

| Reference | Rows / objects | SHA-256 |
| --- | ---: | --- |
| `direct` | 43 623 | `a97bbcb43cb42e14ba635852e02ccaec29dc9e53f5fa714c93172edcee932078` |
| `endtoend` | 39 900 | `fa166a7223a8e1d879e9ac1b9b45f3c4a52a5e731f23a24911d910df33d158fe` |
| `car` | 4 206 | `8827e4d648af9aef5a39864ce327d59379311e63c68f746ea664f3f76cd11565` |
| `sea` | 191 270 | `97165415d626faa2ca21899c670e08ab1fd6bc892301f7fc1011e80baab81115` |
| `rail` | 16 779 | `6db18bb359447819d5b51e2fedffbfc272afdd0d030a6986c81061f55c6fc11d` |
| `dropoff` | 22 784 | `eafba17ea412b0619372e24f4dd4c390f65629ab4112c6e35a46591407971a27` |
| `socsea` | 60 327 | `b43fdfdd0fd2887266c8afa694a7703fd54ef23bc0cf94471d47f1a6a68e7012` |
| `rent` | 110 716 | `2ea7338fb7793c270af4dab1062db41d5d629be9f3990da19cff99b03244e88e` |
| saved request | — | `09ce85e0d2a05a8915e08ddafa55f09f3854d3a02a8852f591dbb0b66db2f22a` |
| expected tree | 176 856 | `4b301e2b040bdc23e8b2b049e66eec731ebd980dfbc733573d867eef4e240d6a` |
| expected JSON | 254 objects | `96ed11cec6ae905621157f0ef60a289267c1358231859063b6482a33f06b4319` |

The saved request JSON is additionally checked as `on_date=2024-04-03`, `place_from=2`,
`place_to=72`, `unit_code=8`, `client_id=112`. The build moment is separate from that call date.

Test `standardEntryKeepsActiveStrategyAndItsParallelContract` proves that the standard
`JointSearchOrchestrator.search` result equals the instrumented `run(..., ACTIVE)` result and that all
five topology counters are present. The active path still starts Sea and destination branches on
virtual threads, awaits both and rethrows the first branch failure unchanged. The accepted baseline
`SearchOrchestratorTest` (11 tests) covers concurrent overlap and failure propagation, and passes
unchanged.

### AC-002 — full 330-candidate multiset, public matrix, outside-slice diagnostics — PASS

Test `bothStrategiesReturnTheSameFullMultisetBeforeAnyFilter` compares the two actual results before
any key filter:

- `RouteCandidate` multisets are equal for both strategies; the deterministically key-sorted lists
  are also equal. Both return 330 candidates with 330 distinct keys (no repeats).
- Topology split: 10 direct 952, 2 end-to-end 519, 139 Sea → Rail, 121 SOC Sea → Rail, 58 Sea → Road.
- The expected JSON public slice is 253 keys / 735 details. Both strategies have exactly one
  candidate for every public key. Public topology split: 10 / 2 / 107 / 96 / 38.
- The full result contains 77 keys outside the public slice; split 32 Sea → Rail, 25 SOC Sea → Rail,
  20 Sea → Road. The individual key `4ba60002d85ccb7d3c63a3ad7ad51ac2` is among them and present
  exactly once.
- The field diagnostic returns no differences for the real comparison. The same diagnostic is
  exercised on the individual outside key by removing it (`field=key expected=1 actual=0`),
  duplicating it (`field=key expected=1 actual=2`) and changing its `operationIds`
  (`field=operationIds`). Every message contains topology, key, field and multiplicity/value.
- Repeated runs have identical candidates and counters: `active == activeAgain` and
  `sequential == sequentialAgain`.
- The accepted `Task006PublicRatesTest` (8 tests) still passes on the standard entry, confirming the
  accepted 253-key / 735-detail expectations and the 330-candidate baseline.

The 77 outside candidates are reported, not silently dropped. TASK-006 documents their split and the
individual-rate case; the reasons for the remaining discrepancies stay in final-selection research,
as the approved SDD states.

### AC-003 — sequential Sea → Rail rules and operation sets — PASS

`Task007SequentialStrategyTest` covers the required isolated cases:

| Case | Evidence |
| --- | --- |
| One pair, same result as active | `sequentialReturnsSameCandidateAsActiveForOnePair`: active list equals sequential; types `[215, 214]`, IDs `[1, 200]`, operation `{300}`, key `Candidate.keyFor(1, 200)`. |
| Every admissible operation | `keepsEveryAdmissibleOperationOfOnePair`: one candidate with `{300, 301}`. |
| Empty result / pair without Drop Off | `excludesPairWithoutDropOff`: both strategies return empty; sequential counts 1 Merge attempt and 1 rejection. |
| Correlation is not lost | `keepsCorrelationBetweenEachSeaAndItsRail`: only `1,200` and `2,201`, never cross-pairs. |
| Inclusive period boundaries | `appliesInclusiveOperationPeriodAroundPairEnd`: pair end `2024-04-20` admits operation 300 starting 04-20 and operation 302 ending 04-20; operation 301 ending 04-19 is excluded. |
| Mismatched `place_across` | `requiresDropOffPlaceAcrossToMatchTheRail`: Rail `place_across=215`, Drop Off `214`; both strategies return empty. |

`Task007ReferenceComparisonTest.sequentialKeepsRealSeaRailPairsAndOperationSets` checks the real
controls from TASK-002:

- Sea `1808318` + Rail `1827394` → operation `{1808366}`.
- Sea `1835710` + Rail `1793141` → operations `{1792274, 1835875}`.
- Direction 2 → 204: pair `1812626,1827325` is absent for both sequential and active.

The sequential implementation reuses `SeaUnit.roots`, the common `RailUnit.connections` joint and
`DropOffUnit` applicability; it does not introduce a second rule set.

### AC-004 — counters follow executed stages — PASS

The agreed small scenario is one Sea, three Rail rates admitted by M-01–M-04 with different
`place_across`, two suitable operations for the first pair, an expired operation for the second and no
matching operation for the third. Counters are shown as
`roots ex/pass, continuations ex/pass, operations ex/pass, Merge attempts/rejections/candidates`.

| Strategy | Roots | Rail continuations | Local Drop Off operations | Merge | Result |
| --- | --- | --- | --- | --- | --- |
| ACTIVE | 1/1 | 3/2 — third Rail filtered by allowed `place_across` {214, 215} | 12/8 — destination 3/3, Sea compatibility 3/3, pair 1 3/2, pair 2 3/0 | 2/1/1 | 1 candidate, `{300, 301}` |
| SEQUENTIAL | 1/1 | 3/3 — all three pairs attempted | 12/5 — destination 3/3, pair 1 3/2, pair 2 3/0, pair 3 3/0 | 3/2/1 | 1 candidate, `{300, 301}` |

The exact snapshots are:

- active `(1, 1, 3, 2, 12, 8, 2, 1, 1)`;
- sequential `(1, 1, 3, 3, 12, 5, 3, 2, 1)`.

This is the required AC-004 expectation: active 2 attempts / 1 rejection / 1 candidate; sequential
3 attempts / 2 rejections / 1 candidate. The first pair keeps both admissible operations in one
candidate; the second is rejected by the expired operation period; the third has no operation for
its `place_across`. The same fixture keeps 952/519/SOC at all zero; Sea → Road examines the one Sea
root (1/1) and finds no Road continuation.

`countsSocDirectionAndPairSelection` additionally proves SOC accounting: `(1, 1, 1, 1, 3, 2, 1, 0, 1)`
— Rent direction selection 2 examined / 1 passed (one wrong unit is filtered), pair matching 1/1,
then Merge 1 attempt / 0 rejections / 1 candidate. SOC ambiguity still raises `SocAmbiguityException`
after the Merge attempt, as in TASK-003; no snapshot is produced for a failed request.

`countsSingleCandidatesAndKeepsTheirMergeCountersZero` proves the single-topology contract for both
strategies: two result candidates; each 952/519 topology snapshot is
`(2, 1, 0, 0, 0, 0, 0, 0, 1)` (both types share the origin bucket), Merge attempts and rejections are
zero, and the result candidate counter is the number of records.

`keepsSkippedStagesAtZero` proves that a skipped stage stays at zero: no Sea roots gives an all-zero
Sea → Rail snapshot for sequential, and an empty SOC direction gives an all-zero SOC snapshot.
`excludesPairWithoutDropOff` shows the active branch skipping Rail while sequential performs and
records the pair check.

The real accepted-snapshot run produced the following counters (same notation; `att/rej/cand`):

| Topology | Strategy | Roots | Continuations | Local operations | Merge |
| --- | --- | --- | --- | --- | --- |
| `[952]` | ACTIVE | 3980/10 | 0/0 | 0/0 | 0/0/10 |
| `[952]` | SEQUENTIAL | 3980/10 | 0/0 | 0/0 | 0/0/10 |
| `[519]` | ACTIVE | 3980/2 | 0/0 | 0/0 | 0/0/2 |
| `[519]` | SEQUENTIAL | 3980/2 | 0/0 | 0/0 | 0/0/2 |
| `[215, 214]` | ACTIVE | 11915/122 | 700806/139 | 266601/3355 | 139/0/139 |
| `[215, 214]` | SEQUENTIAL | 11915/122 | 730716/139 | 301000/2297 | 139/0/139 |
| `[995, 214]` | ACTIVE | 1914/28 | 452256/121 | 2449/140 | 121/0/121 |
| `[995, 214]` | SEQUENTIAL | 1914/28 | 452256/121 | 2449/140 | 121/0/121 |
| `[215, 1222]` | ACTIVE | 11915/122 | 153522/59 | 587298/293707 | 59/1/58 |
| `[215, 1222]` | SEQUENTIAL | 11915/122 | 153522/59 | 587298/293707 | 59/1/58 |

Observations:

- 952, 519, SOC Sea → Rail and Sea → Road use the accepted search and therefore have equal counters
  in both strategies.
- On Sea → Rail the sequential path examines 29 910 more Rail continuation rows and 34 399 more local
  operation rows. Both strategies admit 139 Rail pairs and return 139 candidates; on this snapshot no
  accepted joint pair is rejected only by `place_across`, so Merge counters coincide. The extra work
  is the Rail bucket for Sea roots for which the active branch has no compatible destination operation
  and therefore does not call Rail. The isolated small scenario is the explicit proof of the pre-Merge
  `place_across` difference (2 vs 3 attempts, 1 vs 2 rejections).
- The SOC direction stage is included in local operation counters: direction selection plus matching.
  Its counters are identical for both strategies because SOC uses the accepted search.
- For every composite topology in both strategies, the tests assert
  `mergeAttempts == candidates + mergeRejections`; single topologies have candidates and zero Merge
  counters.
- Repeated runs return the same counters, as checked by `active == activeAgain` and
  `sequential == sequentialAgain`.
- The overridden common Rail joint is counted by the union of the rates it really inspected and the
  rows it returned, in all three override forms and in both strategies; see sections 7 and 8 for the
  probes and their expected values. The accepted snapshot does not override the joint, so its
  counters are unaffected.

### AC-005 — baseline, new tests, commands and protected paths — PASS

- `clean build` and the full offline `test --rerun-tasks` both exit 0.
- JUnit XML after the full run: 24 suites / 194 tests / 0 failures / 0 errors / 0 skipped. The
  relevant files are `TEST-com.sba.routeengine.search.Task007ReferenceComparisonTest.xml`,
  `TEST-com.sba.routeengine.search.Task007SequentialStrategyTest.xml`,
  `TEST-com.sba.routeengine.search.Task006PublicRatesTest.xml` and
  `TEST-com.sba.routeengine.search.SearchOrchestratorTest.xml` under `build/test-results/test`.
- Baseline portion: 22 suites / 168 tests, including `Task006PublicRatesTest` 8 and
  `SearchOrchestratorTest` 11. No baseline test file was modified.
- TASK-007 portion: `Task007ReferenceComparisonTest` 8 tests and
  `Task007SequentialStrategyTest` 18 tests; all 26 pass.
- `git diff --check` exits 0, and so does `git diff --check` against the approved base.
  `git diff --name-status 937781028af3b6e645a3a19718344fb2a0e13118` contains only the allowed search
  production files, the two new TASK-007 tests, `implementation.md`, `review.md` and the
  workflow-managed `status.json`. There are no changes under `src/test/resources`,
  `src/main/resources`, `build.gradle`, `settings.gradle` or the dependency declarations.
- The rework working tree is uncommitted on top of the attempt-3 candidate `9dae5fb`; no commit or
  push was made and `status.json` was not edited by this implementation.

## 4. Deviations / CR / blockers

**No CR and no blocker.** No approved contract, acceptance criterion, baseline test or reference
data was changed or weakened.

Implementation notes:

1. The initial internal `Snapshot` constructor enforced the composite merge sum for every topology.
   Single 952/519 records have a result candidate but no Merge attempt, so that global check was
   removed; the invariant is now asserted explicitly for all three composite topologies in both
   strategies. This follows the approved wording “для составной топологии”.
2. The Rent direction selection is counted as local Rent work, in addition to pair matching. This
   reflects actual request work and keeps the counter unit consistent with the Drop Off destination
   lookup. SOC results are unchanged.
3. Parallel branches use separate counter instances and are merged only after both branches complete,
   as required. Counters are returned separately from candidates and never participate in filters.
4. `specs/TASK-007/status.json` is workflow-managed; its state and hashes were read, not edited by
   this implementation.
5. The `place_across` filter of the active Rail branch is applied after the virtual joint and the
   Rail stage is reconciled with the filter output, so the counter unit “passed every predicate of
   the local stage” holds for the active strategy in both override forms.

Limits of the evidence:

1. Counters are logical work counts on the accepted snapshot. Latency, throughput, heap and GC are
   outside TASK-007 and belong to TASK-008.
2. Final SQL selection, prices, transport durations and ranks, and regeneration of the reference
   tree/JSON remain outside the accepted slice.
3. The real snapshot has equal Sea → Rail Merge attempts for both strategies; the pre-Merge
   `place_across` difference is proven by the agreed isolated AC-004 scenario, not by an extra
   reference dataset.
4. The 77 candidates outside the 253-key public slice are reported, including the individual
   `4ba60002d85ccb7d3c63a3ad7ad51ac2`; they are not treated as expected public routes.
5. No status transition, commit or push was performed by this implementation. The human registers the
   candidate and submits it for review.

## 5. Outcome

**COMPLETED (rework attempt 4)** — the sequential Sea → Rail strategy is implemented and compared
with the accepted active strategy on the approved snapshot. Both return the same 330-candidate
multiset with the same 253-key / 735-detail public slice and the same 77 outside candidates; the
counters follow the actual work of the virtual Rail joint for every override form, including a
partial overlap of inspected and returned rows, and are repeatable; the accepted 168-test baseline,
including the 8 TASK-006 tests, still passes with all 26 TASK-007 tests.

## 6. Rework attempt 2 — review findings

The review record `specs/TASK-007/review.md` (verdict `REWORK_REQUIRED`, four findings, no CR) is the
input of this attempt. Every finding was reproduced from the recorded evidence, fixed in the
approved paths and covered by a new or extended test.

| # | Severity | Finding | Fix | Evidence |
| --- | --- | --- | --- | --- |
| 1 | P1 · AC-001 | The standard search bypassed the overridable common Rail joint: the four-argument `RailUnit.connections` called a private overload and read the original rate set. | The four-argument joint calls the virtual three-argument `connections` again and applies `place_across` afterwards inside the same Rail stage; continuations removed by `place_across` are subtracted from the passed count. | `Task007SequentialStrategyTest.standardEntryHonorsOverriddenCommonRailJoint`: an empty override returns an empty standard result, an override that supplies the pair returns `29,245` with Drop Off `381`. |
| 2 | P1 · AC-003/AC-004 | The sequential strategy read the Drop Off destination catalog before the joint, so the call order was `[Drop Off, Rail]`, the counters reported three examined operations without a pair, and a Drop Off failure won over a Rail failure. | The destination catalog is loaded on the first admitted pair only and reused for the rest of the request. | `sequentialLoadsDestinationOnlyAfterAnAdmittedPair` (order `[Rail]`, counters `1,1,1,0,0,0,0,0,0`), `sequentialLoadsDestinationOnceAndReusesIt` (one load, two candidates, `1,1,2,2,3,3,2,0,2`), `sequentialReportsRailFailureBeforeDropOff` (the Rail failure wins and the catalog is never touched). |
| 3 | P2 · AC-004 | The work counters used `int`, so 2 147 483 648 examined rows threw `IllegalArgumentException: Inconsistent search counters`, which also affected the standard joint entry. | Counters, accumulation and `SearchCounters.Snapshot` use `long`. | `countersAccumulatePastIntRange`: 2 147 483 648 examined / 0 passed rows produce a valid snapshot. |
| 4 | P2 · AC-002 | The comparison diagnostics matched instances of one key by position and the main check required equal lists, although traversal order is outside the contract. | The main check compares only multisets and reports the differences in its message; the diagnostic first cancels equal full records by multiplicity and then reports the remaining instances by topology, key and field, including the multiplicity difference of one key. | `diagnosticsIgnoreTheOrderOfDifferentInstancesWithTheSameKey` (a permuted multiset has no differences), `diagnosticsReportMultiplicityAndRemainingFieldDifferencesOfOneKey` (`field=key expected=2 actual=1` plus `field=operationIds`), plus the existing missing/repeated/`operationIds` cases. |

Accepted-snapshot results did not change: both strategies still return 330 candidates, the public
slice stays 253 keys / 735 details, the 77 outside keys are unchanged, and the counters of the
accepted topologies are the same as in attempt 1. The Sea → Rail difference remains +29 910 Rail
continuation examinations, +34 399 local operation examinations and −1 058 operation admissions for
`SEQUENTIAL`. The rework changed no reference data, no baseline test, no public contract and no
dependency.

## 7. Rework attempt 3 — remaining counter finding

The attempt-2 review record (verdict `REWORK_REQUIRED`, one P2 finding on AC-004, no CR) reports that
the admitted Rail continuations depended on how the overridable joint was implemented:

- an override returning two rows directly produced `0` examined and `0` passed continuations with one
  Merge attempt;
- an override calling `super` and keeping one of two rows produced `2` passed continuations with one
  Merge attempt;
- both probes expected `2` examined, `1` passed and `1` Merge attempt, and both returned the correct
  search result.

**Fix.** The Rail local stage is now reconciled with the actual output of the virtual joint instead of
adjusting a delta recorded inside it. `RailUnit.joint` takes marks on the continuation stage, calls the
virtual `connections(sea, request, parameters)`, and sets the examined delta to at least the number of
returned rows and the passed delta to the returned row count. The four-argument joint calls
`joint(...)` and applies `place_across` to the same stage, so the passed delta becomes the admitted
rows. The rows visited inside `super` are therefore not counted twice: the examined delta only grows
when an override returned rows it never visited, and the passed delta is always the stage output.
`SearchOrchestrator` (sequential) and `SocSearchOrchestrator` enter through `joint`, so the same rule
holds for every caller of the common joint.

| Probe | Expected | Actual |
| --- | --- | --- |
| ACTIVE, override returns two rows, one passes `place_across` | `1,1,2,1,3,3,1,0,1` | matches |
| ACTIVE, override calls `super` and keeps one of two rows | `1,1,2,1,3,3,1,0,1` | matches |
| SEQUENTIAL, override returns two rows | `1,1,2,2,3,2,2,1,1` | matches |
| SEQUENTIAL, override calls `super` and keeps one row | `1,1,2,1,2,2,1,0,1` | matches |

Counters are shown as `roots examined/passed, continuations examined/passed, operations
examined/passed, Merge attempts/rejections/candidates`. The first two rows are exactly the values the
review requires for the overridden joint; in the third row the override supplies both rows, so both
are admitted continuations and both pairs reach Merge, and in the fourth row the narrowed output is
one admitted continuation with one Merge attempt.

**Evidence.** `Task007SequentialStrategyTest.countsOverriddenRailJointByItsActualOutput` covers both
override forms on the standard ACTIVE path, and
`countsSequentialOverriddenRailJointByItsActualOutput` covers both forms on the sequential path. The
accepted-snapshot counters are unchanged: `[215, 214]` ACTIVE `700806/139`, SEQUENTIAL `730716/139`,
`[995, 214]` `452256/121`, `[215, 1222]` `153522/59`, `952` and `519` with zero continuation
counters, so the reconciliation is neutral for the accepted implementation. Disabling the
reconciliation in a temporary working copy makes both new tests fail, so they are sensitive to the
finding.

## 8. Rework attempt 4 — AC-004 counter union

The attempt-3 review record (verdict `REWORK_REQUIRED`, one P2 finding on AC-004, no CR) reports that
`Math.max` loses examinations when the inspected and the returned rows only partially overlap:

- the probe `Review007Supplement` lets `super.connections` inspect Rail `245` and `246`, drops `246`
  by equipment and returns `245`; the override appends `247` from another part of the same snapshot;
- the outer `place_across` filter then inspects `245` and `247` and admits only `245`, which forms the
  single candidate `29,245` with operation `381`;
- three distinct rates are inspected in one local stage, so the expectation is examined `3`,
  passed `1`, Merge `1`, while the candidate produced `2 / 1 / 1`.

**Cause.** `Math.max(recordedDelta, outputSize)` compares two sizes and cannot see that the inspected
set and the returned set overlap only partially: `2` inspected rows inside `super` and `2` returned
rows gave `max(2, 2) = 2` instead of the union size `3`.

**Fix.** The Rail stage now counts the union of the rates really inspected by the virtual call and
the rows it returned:

- `SearchCounters.Stage` gains `examined(Rate)`, which records the identity of the inspected rate
  while a trace is open, plus `traceExamined()` / `stopTrace()`;
- `RailUnit.joint` opens a trace, calls the virtual `connections`, and reconciles the stage with
  `visited + returned − revisited`, where `revisited` is the number of returned rows already
  inspected inside the call. The passed count is the returned row count;
- `RailUnit.connections(sea, request, allowedPlaceAcross, parameters)` keeps the examined count of
  `joint` — every row it filters was already inspected — and sets the passed count to the admitted
  rows;
- the standard path (`getClass() == RailUnit.class`) allocates no trace, because the accepted joint
  inspects the whole bucket and returns a subset of it, so the recorded delta already equals the
  union. This keeps the active production search free of the extra allocation.

| Probe | Expected | Actual |
| --- | --- | --- |
| ACTIVE, partial overlap (`245`, `246` inspected, `245` + `247` returned, `245` admitted) | `1,1,3,1,3,3,1,0,1` | matches |
| SEQUENTIAL, partial overlap (`245` admitted, `247` rejected by `place_across`) | `1,1,3,2,3,2,2,1,1` | matches |
| ACTIVE, override returns two rows, one passes `place_across` | `1,1,2,1,3,3,1,0,1` | matches |
| ACTIVE, override calls `super` and keeps one of two rows | `1,1,2,1,3,3,1,0,1` | matches |
| SEQUENTIAL, override returns two rows | `1,1,2,2,3,2,2,1,1` | matches |
| SEQUENTIAL, override calls `super` and keeps one row | `1,1,2,1,2,2,1,0,1` | matches |

Counters are shown as `roots examined/passed, continuations examined/passed, operations
examined/passed, Merge attempts/rejections/candidates`. The first row is exactly the expectation the
review states for the partially overlapping override.

**Evidence.** `Task007SequentialStrategyTest.countsPartiallyOverlappingRailJointByTheUnionOfInspectedRates`
covers both strategies on the partial overlap and asserts `3/1` for ACTIVE and `3/2` for SEQUENTIAL
with one candidate each. Replacing the union with `Math.max` in a temporary working copy makes this
test fail with `continuationsExamined` `3` expected and `2` actual, which is the reported defect, and
the other 17 tests of the suite stay green.

**AC-004 status.** All previously agreed counter expectations still hold unchanged: the isolated small
scenario gives ACTIVE `1,1,3,2,12,8,2,1,1` and SEQUENTIAL `1,1,3,3,12,5,3,2,1`; the accepted snapshot
gives the same per-topology values as before (`[215, 214]` ACTIVE `700806/139`, SEQUENTIAL
`730716/139`, `[995, 214]` `452256/121`, `[215, 1222]` `153522/59`, `952` `0/0`, `519` `0/0`), and the
merge sum `attempts = candidates + rejections` holds for every composite topology. Counters remain
`long`, so 2 147 483 648 examinations still produce a valid snapshot.
