# Implementation report — TASK-008 benchmark and concurrent computations

Rework after review attempt 2. This change addresses only the two findings in review attempt 2:
the pre-measurement SQL structure guard and the short journal-format test's dependency on the
request count. Approved SDD, accepted tests/resources, production search code, dependencies and
workflow status were not edited. The rework is uncommitted on the working tree as required.

| Field | Value |
| --- | --- |
| Base | `a2a53d54d49461034fd2b2982612d0ab7ea8d12e` |
| Reviewed candidate | `4dbce922de58d760f76b80a6e116cf56137ba926` |
| Review commit / Git HEAD | `6d1bbddab371e790b565a636b06c06a4f6074f3e` (“TASK-008 Rework. Iteration 2”) |
| Workflow status | `REWORK_REQUIRED` (checked, unchanged by Implementer) |
| Working tree | dirty=true (rework files uncommitted) |
| Source tree SHA-256 (39 files) | `095a0a1bc804c1ba4d535f77edd86d634bdc502a2cc2810e00f82344370a6c87` |
| Fresh smoke output | `/tmp/sba-task008-rework3.OJJ5wG/smoke-final` |
| Smoke `summary.json` SHA-256 | `9866bc46d17f65bd236a1d1be46e7d7622f0f5a761c6b21fdeaa382fde2eb61d` |

## 1. Candidate changes / files

Only the benchmark harness and its tests changed. `Task008BenchmarkModel` profiles/admission and
all `src/main/**` search code remain as reviewed.

| File | Change |
| --- | --- |
| `src/test/java/com/sba/routeengine/search/Task008Benchmark.java` | `verifyEquivalence` now receives the already built `Snapshot` along with `Orchestrators`. Before warmup it compares the joint candidates of all three modes with the accepted TASK-006 SQL structure/presentation via `Task008ReferenceStructure.differencesForModes`, adds one named check per mode, and records concrete violations in `violations` and `resultViolations`. Any mismatch makes the guard fail and the measured process throws before warmup. |
| `src/test/java/com/sba/routeengine/search/Task008ReferenceStructure.java` (new) | Mirrors the accepted TASK-006 structural and presentation comparison against the saved JSON, saved tree and loaded `RateSet` sources. Loads the expected side once for the three mode lists. Checks public JSON keys/tree rows, operation-source types, rate IDs, delivery types, base places, `operationPlace`, operation IDs, JSON projection `base_place_from`/`base_place_to`, `date_to`, and detail multisets with multiplicity. Every difference reports `key=... field=... expected=... actual=...`, including `repeated xN` and detail expected/actual counts. |
| `src/test/java/com/sba/routeengine/search/Task008ReferenceStructureTest.java` (new) | 3 tests: `operationPlace` 59→65 and JSON projection mismatch with key/field/values; repeated key `repeated x2` and detail multiplicity; per-mode checking from one loaded reference (clean/mutated/clean). |
| `src/test/java/com/sba/routeengine/search/Task008BenchmarkOutputTest.java` | Removed `included=true` and all minimum-completion/sample-count requirements from the short test. It still checks process launch/exit, journal metadata, load fields, equivalence checks including the SQL structure labels, counters, sample fields when present, zero errors, consistency of `included` with the smoke `minSamples` threshold and `exclusionReasons`, and recomputation of `completed`, `overWindow`, `errors`, `p50Nanos`, `p95Nanos`, `p99Nanos` and `throughputPerSecond` from raw samples. The sample-volume threshold stays in the benchmark profiles and summary admission logic. |

No `src/main/.../search/**` file, `build.gradle`, dependency, approved spec, accepted test/resource
or reference file changed. `specs/TASK-008/status.json` is modified only by workflow.

## 2. Commands, exit codes, actual results

All project commands ran sequentially from the project root with
`JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` and `PATH="$JAVA_HOME/bin:$PATH"`.
(One intermediate attempt launched two Gradle commands concurrently by mistake, producing transient
`NoClassDefFoundError` failures; the sequential reruns below are the reported results.)

| Command | Exit | Actual result |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-008` | 0 | `REWORK_REQUIRED`; SDD hashes matched |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 53s`, 7 tasks executed |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task008*Test' --rerun-tasks` | 0 | 7 suites, 34 tests, 0 failures/errors/skips |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task007*Test' --rerun-tasks` | 0 | 2 suites, 26 tests, 0 failures/errors/skips |
| `./gradlew --offline test --rerun-tasks` | 0 | 31 suites, 228 tests, 0 failures/errors/skips (194 accepted + 34 TASK-008) |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task008BenchmarkOutputTest' --rerun-tasks` ×5 | 0 each | 5/5 runs successful with the 600 ms no-warmup child command |
| `./gradlew --offline task008Benchmark -Ptask008Profile=smoke -Ptask008Output=/tmp/sba-task008-rework3.OJJ5wG/smoke-final` | 0 | `BUILD SUCCESSFUL in 53s`; 6 child JVMs; 53–123 completions per run; 0 errors; all included; `problems=[]`, `excluded=[]` |
| `javac -cp <test runtime classpath> -d /tmp/sba-task008-rework3.OJJ5wG/probe Review008GuardFixed.java` | 0 | Compiled mutation probe |
| `java -ea -Xms1g -Xmx1g -cp <probe>:<test runtime classpath> com.sba.routeengine.search.Review008GuardFixed` | 0 | `operationPlace` 59→65 mutation rejected: `guard passed=false`, `resultViolations=3` (one per mode), violations name key `1642435f68033c3bf93ea7727e1f320c`, field and `expected=59 actual=65` (and `jsonBasePlaceTo expected=65 actual=59`) |
| `git diff --check` | 0 | no whitespace errors |

Fresh smoke journals each have 76 equivalence checks, including 3 `TASK-006 SQL structure and
presentation` labels (`ACTIVE`, `ACTIVE_INLINE`, `SEQUENTIAL`), `violations=[]`,
`resultViolations=0`, `counterMismatches=0` and `resultMismatches=0`.

The 42-minute `full` profile was not rerun in this rework. Its measured path (CSV loading,
`Orchestrators`, runner, window/GC/accounting and summary) was not changed; the only runtime
difference is the additional pre-warmup structural guard, and the only test change is the short
output test. Previous full-profile evidence remains at `/tmp/sba-task008.2NIdMp` (archive SHA-256
`96a3d75ea001f82180b8baa8ce4789a631ba09d26138454f453b0e2a2ae88944`) and was independently
reproduced in review attempt 2.

## 3. Review attempt 2 findings and resolution

1. **P1 · AC-001. Pre-measurement guard missed structural mismatches shared by all modes.**
   `verifyEquivalence` now runs the accepted TASK-006 SQL structure/presentation comparison on the
   already built snapshot before warmup for all three joint modes. A mismatch preserves
   `key=... field=... expected=... actual=...` (including multiplicity) in `equivalence.violations`,
   increments `resultViolations`, makes `equivalence.passed=false`, and stops the measured process
   before warmup. Evidence: the isolated mutation probe changed `operationPlace` 59→65 at
   `1642435f68033c3bf93ea7727e1f320c` while counters remained equal and the journal still had 330
   candidates; the fixed guard rejected it with `passed=false`, `resultViolations=3`, and concrete
   violations for all three modes. `Task008ReferenceStructureTest` also covers repeated key
   multiplicity and detail multiplicity.
2. **P2 · AC-005. Short output test depended on completing 20 requests in 600 ms without
   warmup.** The test no longer asserts `included=true` or positive/minimum completion counts, and
   no longer requires a non-empty sample list. It checks process exit code, journal fields,
   equivalence labels, zero errors, admission consistency and recomputation of all accounting fields
   from whatever raw samples were recorded. The smoke profile still has `minSamples=20`, and the
   summary admission checks are unchanged. Evidence: the focused output test passed 5/5 separate
   runs; the fresh smoke profile again included all six JVMs with 53–123 completions.

## 4. AC evidence

### AC-001 — three modes, standard entry and concurrent requests — PASSED

Fresh smoke journals report `equivalence.passed=true` with zero result/counter mismatches and 76
named checks (including all three SQL structure/presentation checks). Existing mode, standard-entry,
worker-concurrency and counter comparisons remain in place. The mutation probe confirms a
shared structural projection defect is rejected with key, field, values and multiplicity before
measurement. `Task008ReferenceStructureTest` (3 tests) and the accepted `Task006PublicRatesTest`
both pass in the full suite.

### AC-002 — three comparable runs and the required sample — PASSED on reviewed candidate; not re-measured in this rework

Previous full-profile evidence (archive above, independently reproduced in review attempt 2)
contains 36 final runs, 3 per configuration, 95,305 completions, minimum 1,467 samples, 0 errors,
90 over-window requests and 51 distinct JVMs. The measured path and profile/admission code are
unchanged in this rework; fresh smoke confirms all six processes were included with `problems=[]`.

### AC-003 — reproducible latency, throughput, load and memory — PASSED on reviewed candidate; not re-measured in this rework

Previous full evidence and archive above remain unchanged; fresh smoke journals retain load,
heap/GC, window and raw sample fields. `Task008BenchmarkOutputTest` now recomputes all accounting
fields from the raw samples on every run, independent of sample volume. No production search or
measurement-window code changed.

### AC-004 — counters and stage diagnostics explain the difference — PASSED on reviewed candidate; not re-measured in this rework

Previous full evidence and accepted TASK-007 counters remain covered by the unchanged guard and
diagnostic code. Fresh smoke reports zero counter/result mismatches and all mode/worker checks pass.

### AC-005 — build, previous tests and offline benchmark reproducible — PASSED

Fresh sequential verification: `clean build` exit 0; focused TASK-008 34 tests/7 suites exit 0;
focused TASK-007 26 tests/2 suites exit 0; full suite 228 tests/31 suites exit 0; short output test
5/5 runs exit 0; smoke profile exit 0 with 6 child JVMs, 0 errors, all included; `git diff --check`
exit 0. No accepted test/resource, dependency, production file or approved document was changed.

## 5. Deviations / CR / blockers

No change request is required and there are no blockers. Limitations:

- The full benchmark profile was not rerun after this guard/test-only rework, so the previous full
  archive identifies the reviewed measured code rather than the new source tree hash; fresh smoke
  and the mutation probe verify the new pre-measurement guard and journal behavior.
- The working tree is deliberately uncommitted; the fresh smoke environment records HEAD
  `6d1bbdd`, dirty=true and source tree SHA-256 `095a0a1b…` (39 files). This report file is outside
  the benchmark source manifest, so editing it does not change that source tree hash.
- Measurements remain from the single machine and non-isolated OS conditions documented previously.
- `specs/TASK-008/status.json` is modified only by the workflow.

## 6. Outcome

**COMPLETED.** Both review attempt 2 findings are fixed with regression tests and fresh evidence:
the pre-measurement guard rejects the specified `operationPlace` mutation with key/field/values for
all three modes before warmup, and the short output test verifies process/journal/recomputation
without depending on 20 completions in 600 ms. All sequential build and test commands pass (228
tests), the fresh smoke profile completes with 6/6 runs included, and `git diff --check` is clean.
