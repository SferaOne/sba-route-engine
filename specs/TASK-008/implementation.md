# Implementation report — TASK-008 benchmark and concurrent computations

## 1. Candidate changes / files

The candidate adds the internal `ACTIVE_INLINE` control mode, opt-in diagnostic stage timers, and
the offline `task008Benchmark` task with `smoke` and `full` profiles. The standard public entry point
still runs `ACTIVE`; no dependency, existing task, reference file, accepted test, manifest or
approved SDD was changed.

| File | Change |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/SearchStrategy.java` | Adds the package-private `ACTIVE_INLINE` control between `ACTIVE` and `SEQUENTIAL`. |
| `src/main/java/com/sba/routeengine/search/SearchOrchestrator.java` | `ACTIVE_INLINE` runs Sea and Drop Off sequentially in the request thread, then reuses the extracted early Rail selection and Merge. `ACTIVE` keeps its two virtual-thread branches and failure propagation. Diagnostic timers wrap the actual Sea, Drop Off, Rail and Merge calls; they are off unless a collector is installed. |
| `src/main/java/com/sba/routeengine/search/JointSearchOrchestrator.java` | Diagnostic timers around 952, 519, Sea → Rail, SOC, Road and the nested Road Sea/connection calls. Candidate order and counters are unchanged. |
| `src/main/java/com/sba/routeengine/search/SocSearchOrchestrator.java` | Diagnostic timers around Rent direction, Rent matching, SOC Sea/Rail and SOC Merge. Behavior is unchanged. |
| `src/main/java/com/sba/routeengine/search/SearchDiagnostics.java` | New opt-in process-wide collector for nested stage timings; `timed` is a no-op when disabled. It is enabled only for a separate diagnostic process. |
| `src/test/java/com/sba/routeengine/search/Task008ActiveInlineTest.java` | 4 tests: same candidates/counters as ACTIVE, inline thread order, Sea failure before Drop Off, four concurrent requests with isolated counters. |
| `src/test/java/com/sba/routeengine/search/Task008BenchmarkModel.java` | Matrix, nearest-rank percentile, accounting and median/range helpers. |
| `src/test/java/com/sba/routeengine/search/Task008Benchmark.java` | Offline coordinator, single measured process, equivalence guard, warmup/measurement windows, raw journals, diagnostics, summary and SHA-256 index. |
| `src/test/java/com/sba/routeengine/search/Task008BenchmarkTest.java` | 7 tests: nearest-rank arithmetic, accounting, full 36-run matrix and rotation, smoke profile, median/range/overlap, summary metric extraction. |
| `src/test/java/com/sba/routeengine/search/Task008DiagnosticsTest.java` | 3 tests: collector aggregation/inert scope, ACTIVE and ACTIVE_INLINE stage names, no collector outside its scope. |
| `src/test/java/com/sba/routeengine/search/Task008BenchmarkOutputTest.java` | One child-JVM smoke run of the single-process entry: process launch, guard, journal keys, raw offsets and counters. |
| `build.gradle` | Registers `task008Benchmark` on the existing test runtime classpath with the agreed G1 heap arguments; no dependency or existing task change. |
| `specs/TASK-008/implementation.md` | This report. |

`specs/TASK-008/status.json` was changed by `tk-approve` only, not manually. The old
`specs/TASK-008/change-request.md` was not touched.

## 2. Commands, exit codes, actual results

All commands were run from the repository root with:

```sh
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
export PATH="$JAVA_HOME/bin:$PATH"
```

| Command | Exit | Actual result |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-008` | 0 | `APPROVED`, attempt 0, hashes matched |
| `java -version` | 0 | Corretto 21.0.5, OpenJDK 21.0.5+11-LTS |
| `./gradlew --version` | 0 | Gradle 8.12.1, launcher JVM Corretto 21.0.5 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 52s`; build includes the test task |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task008*Test' --rerun-tasks` | 0 | 4 suites, 15 tests, 0 failures, 0 errors, 0 skipped (JUnit XML) |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task007*Test' --rerun-tasks` | 0 | 2 suites, 26 tests, 0 failures, 0 errors, 0 skipped (JUnit XML) |
| `./gradlew --offline test --rerun-tasks` | 0 | 28 suites, 209 tests, 0 failures, 0 errors, 0 skipped; 194 accepted tests + 15 TASK-008 tests |
| `./gradlew --offline task008Benchmark -Ptask008Profile=smoke -Ptask008Output=/tmp/sba-task008-fixed.l9cIlR/smoke` | 0 | `BUILD SUCCESSFUL in 34s`; 6 measured child JVMs, 2 configurations, format/journal checks only |
| `./gradlew --offline task008Benchmark -Ptask008Profile=full -Ptask008Output=/tmp/sba-task008-fixed.l9cIlR/full` | 0 | `BUILD SUCCESSFUL in 41m 45s`; 36 final measured JVMs + 9 primary-series JVMs + 6 diagnostic JVMs |
| `python3 /tmp/sba-task008-fixed.l9cIlR/verify.py /tmp/sba-task008-fixed.l9cIlR/full full` | 0 | 462,273 independent checks, 0 problems (raw `run.json` -> percentiles, throughput, load, heap, counters, matrix) |
| `python3 /tmp/sba-task008-fixed.l9cIlR/verify.py /tmp/sba-task008-fixed.l9cIlR/smoke` | 0 | 1,410 independent checks, 0 problems |
| `git diff --check` | 0 | no whitespace errors |

TDD checkpoints observed:

- `Task008ActiveInlineTest` failed to compile before `SearchStrategy.ACTIVE_INLINE` existed.
- `Task008BenchmarkTest` failed to compile before the model existed.
- `Task008DiagnosticsTest` failed to compile before the collector existed.
- The summary metric test failed to compile before `Task008Benchmark.summaryMetrics` existed.
- An early output test loaded a second full snapshot inside the Gradle test JVM and ran out of
  heap; it now launches the benchmark in a child JVM, matching the process boundary. The full suite
  then passed.
- An initial full benchmark artifact was discarded after independent recomputation found that the
  summary truncated throughput to integers and read `loadDurationNanos` as zero. The extraction was
  fixed, a regression test was added, the smoke profile was rechecked, and the full matrix was
  rerun. The artifact below is from the corrected code; no measurement protocol changed.

## 3. AC evidence

### AC-001 — three modes, standard entry and concurrent requests — PASSED

Every full measured process ran the same guard before warmup; all 45 journals report
`equivalence.passed=true`, and the verifier checked it independently. The guard performs 8 named
checks:

- 11 SHA-256 values from the manifest: 8 source CSVs plus the saved request, tree and JSON;
- the complete candidate multisets: 139 for Sea → Rail and 330 for the joint search;
- the TASK-006 public slice: 253 unique keys and 735 details present;
- `JointSearchOrchestrator.search(...)` equals the explicit `ACTIVE` run;
- `ACTIVE`, `ACTIVE_INLINE` and `SEQUENTIAL` produce equal full multisets;
- `ACTIVE` and `ACTIVE_INLINE` counters are equal;
- 952/519 have zero Merge attempts, and composite Merge attempts equal candidates + rejections;
- four concurrent requests retain result and counters for both scenarios.

`SearchStrategy.ACTIVE_INLINE` is implemented in `SearchOrchestrator.activeInline`: `sea.roots`,
`dropOff.atDestination`, then the same private `merge(...)` body used by `ACTIVE`. The test
`Task008ActiveInlineTest.activeInlineRunsInitialBranchesSequentiallyOnTheCallingThread` records the
calling thread; diagnostics contain no `parallel.wall` for `ACTIVE_INLINE`. Counters from the fresh full
run match TASK-007 exactly:

| Topology/mode | Roots examined/passed | Continuations examined/passed | Operations examined/passed | Merge attempts/rejections/candidates |
| --- | --- | --- | --- | --- |
| Sea → Rail `ACTIVE` and `ACTIVE_INLINE` | 11915/122 | 700806/139 | 266601/3355 | 139/0/139 |
| Sea → Rail `SEQUENTIAL` | 11915/122 | 730716/139 | 301000/2297 | 139/0/139 |

The joint run keeps the accepted split: 10 direct 952, 2 end-to-end 519, 139 Sea → Rail, 121 SOC
Sea → Rail, 58 Sea → Road = 330. Four concurrent requests use a new `SearchCounters` per request
and the verifier observed four distinct worker IDs with overlapping request intervals in every
4-concurrency run.

### AC-002 — three comparable runs and the required sample — PASSED

The full profile performed 36 final runs: 2 scenarios × 3 modes × 2 concurrency levels × 3
independent JVMs. Each final run has a unique PID, the required `-XX:+UseG1GC -Xms1g -Xmx1g`
arguments, 15 s warmup, equal windows within its scenario/concurrency, and rotated mode order
(orders 0, 1, 2 across repeats). All 36 final runs are included, with 106,379 completed samples in
total; the smallest final run has 1,671 samples, above the required 1,000. The final series records
90 over-window requests, 0 request errors and 0 counter mismatches in every measured run.

`joint-c1` needed the approved extension: its 30 s primary series produced fewer than 1,000
completed requests in eight of nine runs, so all three modes were rerun with one equal 60 s window.
The primary series is kept under `attempts/w30000`; the final series under `attempts/w60000`.

| Primary joint-c1 run (30 s) | Completed | Included in primary comparison |
| --- | ---: | --- |
| ACTIVE r1 / r2 / r3 | 892 / 944 / 973 | no / no / no |
| ACTIVE_INLINE r1 / r2 / r3 | 930 / 958 / 978 | no / no / no |
| SEQUENTIAL r1 / r2 / r3 | 988 / 994 / 1004 | no / no / yes |

No other configuration was extended. The verifier checked each final run's two or four worker IDs,
their observed overlap, window equality and separate PIDs.

### AC-003 — reproducible latency, throughput, load and memory — PASSED

The summary stores the median and range of the three independent runs. Values below are `median
[min..max]`, latency in ms, throughput in requests/s, completed samples in requests.

| Configuration | Mode | p50 | p99 | Throughput | Completed |
| --- | --- | ---: | ---: | ---: | ---: |
| sea-rail-c1 | ACTIVE | 16.30 [14.91..16.74] | 20.01 [16.76..23.82] | 59.20 [58.57..66.47] | 1776 [1757..1994] |
| sea-rail-c1 | ACTIVE_INLINE | 16.30 [15.18..17.38] | 19.10 [16.39..32.50] | 61.30 [55.70..65.47] | 1839 [1671..1964] |
| sea-rail-c1 | SEQUENTIAL | 13.73 [13.56..14.58] | 15.91 [14.61..17.42] | 70.90 [67.93..73.33] | 2127 [2038..2200] |
| sea-rail-c4 | ACTIVE | 22.06 [21.52..22.56] | 37.32 [34.67..37.72] | 174.43 [166.10..174.93] | 5233 [4983..5248] |
| sea-rail-c4 | ACTIVE_INLINE | 22.84 [20.95..23.98] | 25.48 [23.47..26.26] | 175.80 [167.13..187.80] | 5274 [5014..5634] |
| sea-rail-c4 | SEQUENTIAL | 18.68 [18.40..19.73] | 21.31 [20.81..21.89] | 211.47 [201.13..214.77] | 6344 [6034..6443] |
| joint-c1 | ACTIVE | 31.66 [30.97..31.98] | 35.66 [33.22..37.49] | 31.42 [30.92..32.12] | 1885 [1855..1927] |
| joint-c1 | ACTIVE_INLINE | 31.24 [30.66..32.69] | 33.48 [32.77..38.19] | 31.88 [30.35..32.48] | 1913 [1821..1949] |
| joint-c1 | SEQUENTIAL | 29.93 [29.81..30.23] | 32.57 [32.21..35.02] | 33.03 [32.97..33.42] | 1982 [1978..2005] |
| joint-c4 | ACTIVE | 50.11 [48.85..52.06] | 77.56 [75.72..83.04] | 77.53 [72.17..79.53] | 2326 [2165..2386] |
| joint-c4 | ACTIVE_INLINE | 46.02 [45.75..51.79] | 75.68 [54.39..96.98] | 83.87 [71.50..85.93] | 2516 [2145..2578] |
| joint-c4 | SEQUENTIAL | 48.81 [42.75..49.82] | 78.89 [54.63..85.56] | 78.03 [76.60..91.20] | 2341 [2298..2736] |

The independent verifier recomputed every percentile with the nearest-rank rule and throughput
from `completed / windowSeconds` using only samples whose status is `COMPLETED` and whose offsets
lie inside the common window. It reported 462,273 checks and 0 problems; it also reconciled the
summary medians/ranges and the overlap flags against the raw journals.

Load and memory were measured before the warmup, outside the latency/throughput window:

| Scenario/conc. | Mode | Load, s (median [range]) | Rows | Heap delta, MB | Load GC count/time | Measurement GC count/time |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| sea-rail-c1 | all three | 2.711–2.797 [2.685..3.072] | 489,605 | 156.3 [156.2..156.4] | 11 / 241–246 ms | 1 [1..2] / 4 [4..8] ms |
| sea-rail-c4 | all three | 2.820–2.865 [2.756..2.925] | 489,605 | 156.3 [156.3..156.4] | 11 / 234–240 ms | 4 [3..4] / 16 [12..17] ms |
| joint-c1 | all three | 2.712–2.767 [2.685..2.806] | 489,605 | 156.3 [156.2..156.4] | 11 / 238–241 ms | 10–11 / 40–43 ms |
| joint-c4 | all three | 3.038–3.137 [2.733..3.271] | 489,605 | 156.3 [156.3..156.3] | 11 / 245–263 ms | 12–14 / 45–47 ms |

A representative fresh run (`sea-rail-ACTIVE-c1-r1`) recorded: load 2.711 s; heap used before the
load 2,673,944 bytes after the GC request, 158,955,384 bytes after the load, delta 156,281,440
bytes; 11 load collections / 234 ms; 1 measurement collection / 4 ms. The heap procedure is
`MemoryMXBean.gc()` followed by a 50 ms pause, with both before/after used values recorded. The
load GC count reflects the two explicit GC requests made for the heap snapshots; measurement GC
counters are the bean delta over the measured window. Row counts are 43,623 direct + 39,900 end-to-end + 4,206
car + 191,270 sea + 16,779 rail + 22,784 drop-off + 60,327 SOC sea + 110,716 rent = 489,605.

Input SHA-256 values are in `environment.json` (11 entries), and `sha256.txt` in each profile
indexes every generated file. Raw per-request offsets, statuses and the full summary are in the
archive below.

### AC-004 — counters and stage diagnostics explain the difference — PASSED

The accepted TASK-007 counters reproduce exactly: 139 Sea → Rail candidates; composite Merge sums
hold for 215,214 / 995,214 / 215,1222; 952 and 519 have zero Merge attempts/rejections. `ACTIVE`
and `ACTIVE_INLINE` counters are identical in all scenarios; `SEQUENTIAL` differs only by the
accepted local examination and operation counts (730,716 continuations, 301,000 operations).

The separate diagnostic process ran 3 iterations for each scenario/mode with the timers enabled.
Median total per request (ms; nested stages may overlap and must not be summed):

| Scenario | Mode | Sea | Drop Off | Parallel wall | Rail | Merge | 952 | 519 | SOC | Road | Rent direction | Rent matching |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| sea-rail | ACTIVE | 2.02 | 0.20 | 2.26 | 30.86 | 45.69 | 0 | 0 | 0 | 0 | 0 | 0 |
| sea-rail | ACTIVE_INLINE | 1.22 | 0.15 | 0 | 16.77 | 26.66 | 0 | 0 | 0 | 0 | 0 | 0 |
| sea-rail | SEQUENTIAL | 1.61 | 0.21 | 0 | 17.69 | 24.87 | 0 | 0 | 0 | 0 | 0 | 0 |
| joint | ACTIVE | 1.45 | 0.23 | 1.70 | 21.70 | 30.14 | 0.34 | 0.21 | 12.47 | 17.48 | 0.09 | 0.60 |
| joint | ACTIVE_INLINE | 1.40 | 0.13 | 0 | 17.92 | 25.44 | 0.26 | 0.18 | 13.36 | 21.18 | 0.08 | 0.60 |
| joint | SEQUENTIAL | 1.21 | 0.14 | 0 | 17.70 | 24.11 | 0.27 | 0.41 | 15.40 | 14.03 | 0.14 | 0.80 |

The measured comparison shows where the ranges overlap (unstable on this sample) and where they do
not:

| Comparison | p50 finding | p99 finding | Throughput finding |
| --- | --- | --- | --- |
| ACTIVE vs ACTIVE_INLINE, sea-rail-c1 | equal at 16.30 ms, ranges overlap | 20.01 vs 19.10 ms, overlap | 59.20 vs 61.30 req/s, overlap |
| ACTIVE vs ACTIVE_INLINE, sea-rail-c4 | 22.06 vs 22.84 ms, overlap | 37.32 vs 25.48 ms, no overlap | 174.43 vs 175.80 req/s, overlap |
| ACTIVE_INLINE vs SEQUENTIAL, sea-rail-c1 | 16.30 vs 13.73 ms, no overlap | 19.10 vs 15.91 ms, overlap | 61.30 vs 70.90 req/s, no overlap |
| ACTIVE_INLINE vs SEQUENTIAL, sea-rail-c4 | 22.84 vs 18.68 ms, no overlap | 25.48 vs 21.31 ms, no overlap | 175.80 vs 211.47 req/s, no overlap |
| ACTIVE vs ACTIVE_INLINE, joint-c4 | 50.11 vs 46.02 ms, overlap | 77.56 vs 75.68 ms, overlap | 77.53 vs 83.87 req/s, overlap |
| ACTIVE_INLINE vs SEQUENTIAL, joint-c4 | 46.02 vs 48.81 ms, overlap | 75.68 vs 78.89 ms, overlap | 83.87 vs 78.03 req/s, overlap |

All four `joint-c1` comparisons overlap, so no direction is claimed there. The counters plus the
stage table show the expected structural story: `ACTIVE` starts two branches and records the
parallel wall; `ACTIVE_INLINE` removes the parallel segment but keeps the same Merge work;
`SEQUENTIAL` examines more Rail continuations and operations for the accepted strategy. No
threshold was defined, so the report makes no speed-up claim.

### AC-005 — build, previous tests and offline benchmark reproducible — PASSED

The exact commands and exit codes are in section 2. The full test suite had 28 suites / 209 tests
(194 accepted tests + 15 TASK-008 tests), all green in JUnit XML; the focused TASK-007 run had 26
tests and the focused TASK-008 run had 15. `build.gradle` changes only add the task; existing
dependencies and tasks are untouched. The benchmark output stayed outside tracked files. The
`git diff --name-status a2a53d5` shows `build.gradle`, `status.json`, `SearchStrategy`,
`SearchOrchestrator`, `JointSearchOrchestrator` and `SocSearchOrchestrator`; the remaining
candidate files are new and are listed in section 1. `git diff --check` returned 0.

The smoke profile launched 6 separate JVMs (2 scenarios × 3 modes, concurrency 1) and verified
process launch, equivalence and journal/summary format. It is not a performance proof: its warmup
is 0.5 s and its window is 1 s; observed smoke completions were 43/59/69 for sea-rail and 28/29/31
for joint, with 0 errors.

## 4. Deviations / CR / blockers

No change request is required: the approved specification, acceptance criteria, public contracts,
dependencies and protected tests/resources were not changed. `ACTIVE_INLINE` is an internal
control mode; the standard entry remains `ACTIVE`.

Limitations recorded for the reviewer:

- The OS page cache was not cleared, as agreed in the plan. Each process verifies/reads its own
  files; later processes can benefit from a warm cache. Load timings are 2.68–3.27 s across the
  full matrix, but comparisons between machines must not treat them as cold-cache measurements.
- Measurements are from one shared Linux machine (Ubuntu 26.04.1, kernel 7.0.0-48-generic,
  x86_64, Core i5-1135G7, 8 visible CPUs, 38 GiB RAM, no cgroup CPU/memory limit file). CPU
  frequency scaling, background OS work and JIT/GC variability remain. Single-JVM G1 with fixed
  1 GiB heap was used; the machine was not otherwise isolated.
- One extension was necessary (`joint-c1` to 60 s). Both the primary 30 s series and the final
  60 s series are preserved in the archive; all three modes of that group use the same 60 s window.
- The benchmark's own summary aggregation was corrected during self-review (fractional throughput,
  nested load duration). The first full run was discarded; the final archive is from the corrected
  code. This affects reporting only; the measurement protocol and raw layout did not change.
- The obsolete `specs/TASK-008/change-request.md` remains untouched.
- `specs/TASK-008/status.json` is modified only by the workflow approval step and was not hand
  edited.

Archive and raw data (outside tracked files):

- Output root: `/tmp/sba-task008-fixed.l9cIlR` (contains `smoke/`, `full/`, `full.log`, `verify.py`)
- Archive: `/tmp/sba-task008-evidence.tar.gz`
- Archive size: 4.6 MB
- Archive SHA-256: `1900f96f8a682755f521837f635789a00664168de3792b852d7ca55822c24937`
- Raw journals: `full/attempts/w*/**/run.json` (45 measured runs: 36 under `w30000`, including
  the 9 primary `joint-c1` runs, plus 9 final `joint-c1` runs under `w60000`),
  `full/diagnostics/**/run.json` (6 diagnostic runs), `full/summary.json`,
  `full/environment.json`, `full/sha256.txt`
- Smoke journals: `smoke/attempts/w1000/**/run.json`, `smoke/summary.json`,
  `smoke/environment.json`, `smoke/sha256.txt`
- `verify.py`: the independent checker used for the 462,273 full and 1,410 smoke checks; it reads
  only the saved JSON journals and summary, with no repository imports.

## 5. Outcome

**COMPLETED.** All five acceptance criteria are passed with: 45 full measured journals and 6
diagnostic journals; 36 final runs with three independent JVMs per configuration and at least 1,671
samples per final run; a verified nearest-rank/throughput reconciliation with 462,273 checks and 0
problems; reproducible accepted counters and stage diagnostics; 209 green tests (194 accepted + 15
TASK-008); successful smoke and full offline runs; and a SHA-256-addressed archive. No change
request and no blocker remain.
