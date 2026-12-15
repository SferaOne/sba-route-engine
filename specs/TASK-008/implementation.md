# Implementation report — TASK-008 benchmark and concurrent computations

Rework after review attempt 1. All six review findings are addressed in the benchmark harness; the
approved SDD, accepted tests/resources, public behavior, dependencies and workflow status were not
edited. The measured code is the current working tree: it is identified below by Git HEAD, the dirty
state, the tracked diff hash and a SHA-256 manifest of all 37 source files used by the benchmark.

| Field | Value |
| --- | --- |
| Base | `a2a53d54d49461034fd2b2982612d0ab7ea8d12e` |
| Reviewed candidate | `f40905451d70c14d41725ed1771718f52a37d19b` |
| Review commit = measured Git HEAD | `dfca4e749c5cd2ae83bc800f31ba5d96aed1f5ab` (“TASK-008 Rework. Itration 1”) |
| Workflow status | `REWORK_REQUIRED` (unchanged by Implementer) |
| Working tree during the series | dirty=true (rework is uncommitted, as required) |
| Tracked diff SHA-256 | `4cadbd54e50efea1d7af11f0c1aa90ae5835b499c84abd738d5a8dcdeaa6306c` |
| Source tree SHA-256 (37 files) | `a7fdc5b9290651083c33021f6dba25dc0406b42f565ffe7d5fa6579a60be1dea` |
| Archive | `/tmp/sba-task008.2NIdMp/sba-task008-evidence.tar.gz` |
| Archive SHA-256 | `96a3d75ea001f82180b8baa8ce4789a631ba09d26138454f453b0e2a2ae88944` |

## 1. Candidate changes / files

This rework changes only the benchmark harness and its tests; it adds no dependency and does not
change search behavior. The candidate's `ACTIVE_INLINE` control, diagnostic timers and Gradle task
registration are unchanged from the reviewed candidate commit.

| File | Change |
| --- | --- |
| `src/test/java/com/sba/routeengine/search/Task008Benchmark.java` | Loads the snapshot and builds one `Orchestrators` set inside the load interval; takes the heap snapshot after it; reuses that set for the guard and all measurements. Starts the window only after every worker is ready, uses one `requestStart` for admission and the sample, keeps counter/report conversions out of the window, and snapshots GC immediately at the window boundaries. Rewrites summary admission: exit codes, missing journals, excluded runs, sample volume, metrics and raw samples are validated; only complete configurations get metrics/comparisons; excluded ones produce `excluded`/`problems`; the coordinator writes the summary before throwing. Records revision, source manifest, input hashes and effective limits. |
| `src/test/java/com/sba/routeengine/search/Task008BenchmarkModel.java` | Smoke profile is 1 s warmup / 2 s window / 20 samples; full remains 15 s / 30 s / 1,000. Extension doubles the window for all three modes of one scenario+concurrency pair. |
| `src/test/java/com/sba/routeengine/search/Task008BenchmarkTest.java` | Adds admission regressions: complete series needs no extension; a pure sample shortfall is the only retryable condition; request errors, non-zero exit codes, missing journals and excluded runs block retry and are reported. |
| `src/test/java/com/sba/routeengine/search/Task008Environment.java` (new) | Records Git HEAD/subject, dirty state, tracked diff hash, a 37-file source SHA-256 manifest and its tree hash, 11 input hashes, OS/CPU/memory, cgroup files, `/proc/self/status` CPU/memory affinity and JVM args. |
| `src/test/java/com/sba/routeengine/search/Task008EnvironmentTest.java` (new) | 3 tests: the source-tree hash is stable and covers the benchmark sources, revision captures HEAD/dirty/diff/tree, and limits include processors, heap, cgroup and affinity. |
| `src/test/java/com/sba/routeengine/search/Task008Equivalence.java` (new) | Full candidate-multiset comparison (exact instances first, then key, topology, arm IDs, places, dates, operations and multiplicity) and field-by-field counter comparison; errors name topology, key and field. |
| `src/test/java/com/sba/routeengine/search/Task008EquivalenceTest.java` (new) | 5 tests for key/field/multiplicity and counter differences. |

No `src/main/.../search/**` file changed in this rework; the reviewed candidate's main-code delta
(`SearchStrategy`, `SearchOrchestrator`, `JointSearchOrchestrator`, `SocSearchOrchestrator`,
`SearchDiagnostics`) and `build.gradle` task registration remain as reviewed. The candidate test
files `Task008ActiveInlineTest`, `Task008BenchmarkOutputTest` and `Task008DiagnosticsTest` are also
unchanged; their 8 tests are included in the 31 TASK-008 tests below.

## 2. Commands, exit codes, actual results

All project commands ran from the project root with
`JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` and `PATH="$JAVA_HOME/bin:$PATH"`. The two verifier
commands ran from `/tmp/sba-task008.2NIdMp` and took the repository root as their second argument.

| Command | Exit | Actual result |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-008` | 0 | `REWORK_REQUIRED`; spec/plan/tasks hashes matched |
| `java -version` | 0 | `openjdk version "21.0.5" 2024-10-15 LTS`, Corretto 21.0.5.11.1 |
| `./gradlew --version` | 0 | Gradle 8.12.1, launcher JVM Corretto 21.0.5 |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 53s`, 7 tasks executed |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task008*Test' --rerun-tasks` | 0 | 6 suites, 31 tests, 0 failures/errors/skips |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task007*Test' --rerun-tasks` | 0 | 2 suites, 26 tests, 0 failures/errors/skips |
| `./gradlew --offline test --rerun-tasks` | 0 | 30 suites, 225 tests, 0 failures/errors/skips (194 accepted + 31 TASK-008) |
| `./gradlew --offline task008Benchmark -Ptask008Profile=smoke -Ptask008Output="$task008_output/smoke"` | 0 | 6 child JVMs; windows 2 s; 50–125 completions; 0 errors; all included |
| `./gradlew --offline task008Benchmark -Ptask008Profile=full -Ptask008Output="$task008_output/full"` | 0 | `BUILD SUCCESSFUL in 42m 7s`; 45 measured journals + 6 diagnostics; 36 final runs |
| `git diff --check` | 0 | no whitespace errors |
| `python3 /tmp/sba-task008.2NIdMp/verify_task008.py full /home/maxim/Documents/Docs/miSources/java/sba-route-engine` | 0 | 291,133 independent checks, 0 problems |
| `python3 /tmp/sba-task008.2NIdMp/verify_task008.py smoke /home/maxim/Documents/Docs/miSources/java/sba-route-engine` | 0 | 2,593 independent checks, 0 problems |

`task008_output` was a fresh `mktemp -d /tmp/sba-task008.XXXXXX` directory
(`/tmp/sba-task008.2NIdMp`). All benchmark output is outside tracked files. The smoke profile is a
process/format probe, not a performance proof; the full profile is the measured matrix.

## 3. Review findings and resolution

1. **Load and heap excluded part of the working indexes; reference hashing was inside the load;
   CSVs were hashed twice.** `prepare()` now verifies the three reference hashes in its own timed
   interval, then times exactly the eight CSV reads plus construction of the single `Orchestrators`
   instance (Sea/Rail/Drop Off, SOC with `RentUnit.byDirection`, the combined 952/519
   `SingleRateUnit`, Road). The post-load heap snapshot is taken after this construction, and the
   same instance is used by the guard and the measured runner. `RateCsvLoader` verifies each CSV
   SHA once. Evidence: every journal has `load.structuresBuilt=true`, seven named
   `load.searchStructures`, `load.referenceVerificationNanos` of 58.98–73.69 ms, load of
   2,449.1–3,068.4 ms and heap delta of 157.5–157.8 MB (the previous report's 156.3 MB was taken
   before these indexes were built). The independent verifier checked 8 sources / 489,605 rows and
   the positive post-GC heap delta in all 45 measured journals.
2. **The window started before workers were ready; admission and reporting work polluted it.** The
   measure loop now waits on the readiness latch before setting `windowStart`, releases the workers
   at that timestamp, and uses one `requestStart` both for admission and for `startOffsetNanos`.
   The runner only invokes the search; candidate/counter comparison happens in the guard before
   warmup, and aggregation after joins. GC snapshots are taken immediately before releasing the
   workers and at the deadline before joins/aggregation. Evidence in all 36 final runs: first request
   offsets 12,201–64,688 ns (previously 1.50–4.72 ms), worker start spread 0–90,687 ns, GC “before”
   offset −49…−123 ns, GC “after” offset within 0.24 ms of the deadline. The 4-concurrency journals
   contain four first requests inside that spread.
3. **The summary admitted incomplete series and used excluded results.** `validateRun` now requires
   `exitCode=0`, an existing `run.json`, matching id/profile/scenario/mode/concurrency/repeat/window,
   `included=true`, `errors=0`, zero counter/result mismatches, `equivalence.passed=true`, at least
   `minSamples` completed samples, positive metrics, raw samples and no exclusion reasons. Metrics
   and comparisons are emitted only for a complete 3×3 group; an excluded group gets empty metrics,
   no comparisons, an `excluded` entry and a `problems` entry. A pure sample shortfall is the only
   retryable condition; an exit code, missing journal, request error or equivalence failure is a hard
   problem. After writing `summary.json`, the coordinator throws if `problems` is non-empty, so a
   failed series cannot return success while keeping its report. Evidence: the 30 s `joint-c1`
   attempt (all nine runs 863–927 samples) is preserved under `attempts/w30000` and excluded; the
   final 60 s attempt has 1,541–1,812 samples and all runs included; the full summary has
   `problems=[]` and `excluded=[]`. `Task008BenchmarkTest` covers the pure-shortfall, request-error,
   exit-code, missing-journal and excluded-run cases.
4. **The archive identified the base commit, not the measured code, and omitted limits.** Every
   `run.json` and `environment.json` now record HEAD `dfca4e7`, subject, dirty=true, tracked diff
   SHA-256, a 37-file source manifest with tree hash `a7fdc5b9…`, the 11 input hashes, and effective
   limits: Linux 7.0.0-48-generic, x86_64, i5-1135G7, 8 visible CPUs, 38.85 GiB RAM, cgroup
   `cpu.max=max 100000`, `cpu.weight=100`, `memory.max=max`, `memory.high=max`,
   `Cpus_allowed_list=0-7`, `Mems_allowed_list=0`, max heap 1,073,741,824 bytes, measured JVM args
   `-XX:+UseG1GC -Xms1g -Xmx1g`. The independent verifier recomputed every source file hash and the
   tree hash from the actual working tree and checked the 45 measured journals; all 51 journals
   (including the six diagnostics) share the same revision and limits. Because the rework is
   deliberately uncommitted, the tree hash, not the base SHA, is the exact identity; submission will
   register these same bytes.
5. **The guard covered only `ACTIVE` at concurrency 4 and reported a generic error.** The guard now
   compares the full candidate multiset (exact instance, then topology/key/rate IDs/places/dates/
   operations/multiplicity) and all nine counter fields for every scenario, every mode, and both
   concurrency 1 and 4, for every worker, against the single-run baseline. Failures name topology,
   key, field, expected and actual. Each measured journal records 73 checks, including 60
   per-worker result/counter checks, and all 45 journals report `equivalence.passed=true`, zero
   result/counter violations, 139 Sea → Rail and 330 joint candidates. The 253-key/735-detail SQL
   slice is checked once per key; detail-to-candidate correspondence remains covered by the
   unchanged `Task006PublicRatesTest` (part of the 225 green tests).
6. **The `joint-c1` conclusion contradicted the summary; p95 was not rechecked.** The conclusion is
   recomputed from the new 60 s series. Both `joint-c1` comparison pairs overlap on this sample for
   p50, p95, p99 and throughput (8 of 8 metric pairs): `ACTIVE_INLINE` p50 34.45 [33.61..36.76] ms
   vs `SEQUENTIAL` 33.08 [33.00..33.95] ms, and throughput 28.83 [26.68..29.68] vs 30.12
   [29.37..30.20] req/s; the
   `ACTIVE`/`ACTIVE_INLINE` pair likewise overlaps (34.41 [33.39..36.77] vs 34.45 [33.61..36.76] ms;
   28.95 [25.68..29.87] vs 28.83 [26.68..29.68] req/s). No direction is claimed for `joint-c1`. The
   previous “all comparisons overlap” sentence was based on the old series/medians; it is replaced
   by the range table in AC-004, which also lists p95 for every comparison.

## 4. AC evidence

### AC-001 — three modes, standard entry and concurrent requests — PASSED

Every full measured process ran the guard before warmup on the same `Orchestrators` instance used for
measurement. All 45 measured journals report `equivalence.passed=true`, zero result/counter
violations, 139 Sea → Rail candidates and 330 joint candidates. The guard verifies the following (the
journal records 73 named checks):

- complete candidate multisets for `ACTIVE` vs `ACTIVE_INLINE` and `ACTIVE` vs `SEQUENTIAL`;
- identical `ACTIVE`/`ACTIVE_INLINE` counters and the accepted `SEQUENTIAL` excess;
- the standard `search(...)` entry equals `ACTIVE` for both scenarios;
- the joint topology split 10/2/139/121/58 and the 139/330 controlled counts;
- 253 public keys present once and 735 reference details;
- Merge sums and zero Merge work for 952/519;
- result and counter equality for every worker at concurrency 1 and 4: 2 scenarios × 3 modes ×
  (1 + 4 workers) × 2 checks = 60, plus 12 cross-mode checks and the final pass mark.

`Task008Equivalence` mirrors the accepted TASK-007 comparison and reports the first differing
topology/key/field with expected and actual values; `Task008EquivalenceTest` covers candidate,
field, multiplicity and counter differences. `ACTIVE_INLINE` still runs `sea.roots` and
`dropOff.atDestination` sequentially on the request thread and then uses the same early Rail
selection and Merge; `Task008ActiveInlineTest` (4 tests) records the calling thread and the absence
of `parallel.wall` in diagnostics. The accepted counters reproduce exactly:

| Topology/mode | Roots exam/passed | Continuations exam/passed | Operations exam/passed | Merge att/rej/cand |
| --- | --- | --- | --- | --- |
| Sea → Rail `ACTIVE` and `ACTIVE_INLINE` | 11915/122 | 700806/139 | 266601/3355 | 139/0/139 |
| Sea → Rail `SEQUENTIAL` | 11915/122 | 730716/139 | 301000/2297 | 139/0/139 |

### AC-002 — three comparable runs and the required sample — PASSED

The full profile produced 36 final runs: 2 scenarios × 3 modes × 2 concurrency levels × 3 independent
JVMs. In addition, the nine primary 30 s `joint-c1` runs were preserved, and six diagnostic
processes ran separately: 51 distinct PIDs in total, sequential start/finish times, one measured JVM
at a time. Each final run records the required `-XX:+UseG1GC -Xms1g -Xmx1g`, 15 s warmup, the
group's common window, rotated mode order (orders 0/1/2 across repeats) and worker IDs. The final 36
runs contain 95,305 completed samples; the smallest has 1,467 (above 1,000); 0 request errors, 0
counter/result mismatches, and 90 over-window requests (1 per c1 run, 4 per c4 run).

The approved extension was used once. At 30 s all nine `joint-c1` runs fell below 1,000 samples, so
all three modes were rerun with an equal 60 s window; the primary series is kept separately.

| Primary `joint-c1` 30 s | r1 | r2 | r3 | Final 60 s | r1 | r2 | r3 |
| --- | ---: | ---: | ---: | --- | ---: | ---: | ---: |
| `ACTIVE` | 876 | 863 | 882 | `ACTIVE` | 1792 | 1737 | 1541 |
| `ACTIVE_INLINE` | 901 | 864 | 871 | `ACTIVE_INLINE` | 1781 | 1730 | 1601 |
| `SEQUENTIAL` | 927 | 899 | 894 | `SEQUENTIAL` | 1812 | 1807 | 1762 |

No other configuration was extended. Window readiness is measured: the first request of each final
run started 12,201–64,688 ns after the common start (worker spread 0–90,687 ns), so the previous
1.50–4.72 ms of dead time is gone from the throughput denominator.

### AC-003 — reproducible latency, throughput, load and memory — PASSED

The independent verifier recomputed every percentile with the nearest-rank rule, throughput as
`completed / windowSeconds`, and all sample intervals from the raw journals. It reported 291,133
checks and 0 problems for the full archive (2,593 checks for smoke). The summary stores the median
and range of the three independent runs; values are `median [min..max]`, latency in ms, throughput
in req/s, completions in requests.

| Group | Mode | p50 | p95 | p99 | req/s | Completed |
| --- | --- | ---: | ---: | ---: | ---: | ---: |
| sea-rail-c1 | ACTIVE | 18.33 [18.00..20.20] | 19.83 [19.00..21.91] | 20.81 [19.85..24.65] | 54.33 [48.90..55.47] | 1630 [1467..1664] |
| sea-rail-c1 | ACTIVE_INLINE | 18.58 [18.12..19.12] | 21.24 [18.98..22.16] | 25.91 [19.58..28.23] | 52.73 [51.00..55.20] | 1582 [1530..1656] |
| sea-rail-c1 | SEQUENTIAL | 17.44 [15.97..19.66] | 18.43 [16.68..23.18] | 19.12 [17.11..32.45] | 57.30 [49.37..62.60] | 1719 [1481..1878] |
| sea-rail-c4 | ACTIVE | 22.69 [22.20..24.40] | 35.79 [33.05..37.75] | 37.73 [37.52..39.66] | 167.40 [154.43..169.10] | 5022 [4633..5073] |
| sea-rail-c4 | ACTIVE_INLINE | 23.97 [22.80..24.64] | 25.31 [24.18..25.59] | 26.50 [25.14..27.95] | 165.63 [162.77..174.13] | 4969 [4883..5224] |
| sea-rail-c4 | SEQUENTIAL | 22.38 [21.81..22.48] | 23.39 [22.83..23.54] | 24.10 [23.53..24.22] | 178.13 [177.37..182.87] | 5344 [5321..5486] |
| joint-c1 | ACTIVE | 34.41 [33.39..36.77] | 35.33 [34.20..50.02] | 36.63 [35.30..70.08] | 28.95 [25.68..29.87] | 1737 [1541..1792] |
| joint-c1 | ACTIVE_INLINE | 34.45 [33.61..36.76] | 35.61 [34.35..41.44] | 40.55 [35.75..48.52] | 28.83 [26.68..29.68] | 1730 [1601..1781] |
| joint-c1 | SEQUENTIAL | 33.08 [33.00..33.95] | 33.96 [33.80..34.77] | 35.32 [34.86..36.10] | 30.12 [29.37..30.20] | 1807 [1762..1812] |
| joint-c4 | ACTIVE | 55.09 [53.15..57.37] | 81.65 [68.97..86.32] | 89.34 [85.23..95.19] | 69.63 [65.17..70.90] | 2089 [1955..2127] |
| joint-c4 | ACTIVE_INLINE | 53.62 [53.29..55.79] | 88.33 [63.16..88.76] | 96.31 [89.03..97.76] | 70.10 [66.67..73.17] | 2103 [2000..2195] |
| joint-c4 | SEQUENTIAL | 51.11 [50.86..54.15] | 59.30 [53.81..86.50] | 82.73 [59.45..103.08] | 76.80 [68.50..78.40] | 2304 [2055..2352] |

Load and memory are measured before warmup, outside the latency/throughput window. The load interval
covers the eight CSV reads and all working structures used by the ready snapshot; reference hash
verification is timed separately.

| Group | Mode | Load ms | Heap delta MB | Load GC (count / ms) | Measurement GC (count / ms) |
| --- | --- | ---: | ---: | ---: | ---: |
| sea-rail-c1 | ACTIVE | 2654.9 [2589.7..2713.8] | 157.6 [157.6..157.8] | 9 / 154 [154..168] | 1 / 2 [1..2] |
| sea-rail-c1 | ACTIVE_INLINE | 2667.9 [2600.9..2686.5] | 157.6 [157.6..157.6] | 9 / 159 [154..164] | 1 / 1 [1..1] |
| sea-rail-c1 | SEQUENTIAL | 2663.2 [2570.7..2752.4] | 157.6 [157.6..157.7] | 9 / 158 [151..168] | 1 / 1 [1..1] |
| sea-rail-c4 | ACTIVE | 2600.3 [2598.0..2687.1] | 157.6 [157.6..157.6] | 9 / 156 [152..161] | 4 / 4 [3..5] |
| sea-rail-c4 | ACTIVE_INLINE | 2671.7 [2666.5..2683.6] | 157.6 [157.6..157.7] | 9 / 149 [148..152] | 4 / 4 [4..5] |
| sea-rail-c4 | SEQUENTIAL | 2687.6 [2667.9..2708.7] | 157.6 [157.6..157.7] | 9 / 154 [154..156] | 3 / 3 [3..4] |
| joint-c1 | ACTIVE | 2489.7 [2484.5..2543.9] | 157.6 [157.5..157.7] | 9 / 149 [149..150] | 9 / 10 [9..12] |
| joint-c1 | ACTIVE_INLINE | 2483.7 [2473.3..2696.4] | 157.6 [157.6..157.7] | 9 / 148 [147..155] | 9 / 11 [10..12] |
| joint-c1 | SEQUENTIAL | 2474.8 [2461.9..2501.4] | 157.7 [157.7..157.7] | 9 / 157 [148..162] | 10 / 12 [11..12] |
| joint-c4 | ACTIVE | 2850.9 [2783.7..2861.8] | 157.7 [157.6..157.7] | 9 / 164 [161..166] | 11 / 15 [15..16] |
| joint-c4 | ACTIVE_INLINE | 2908.7 [2901.9..3068.4] | 157.6 [157.6..157.6] | 9 / 164 [158..177] | 11 / 15 [15..15] |
| joint-c4 | SEQUENTIAL | 2834.7 [2823.2..3000.0] | 157.7 [157.6..157.7] | 9 / 161 [158..179] | 12 / 17 [15..18] |

A representative journal (`sea-rail-ACTIVE-c1-r1`) records: load 2,713.8 ms; heap used 5,896,808
bytes after the pre-load GC and 163,533,832 bytes after the post-load GC, delta 157,637,024 bytes;
9 load collections / 168 ms; 1 measurement collection / 2 ms; reference verification 66.2 ms. The
heap procedure is `MemoryMXBean.gc()` followed by a 50 ms pause for both snapshots; load and
measurement GC scopes are disjoint. Rows are 43,623 direct + 39,900 end-to-end + 4,206 car +
191,270 sea + 16,779 rail + 22,784 drop-off + 60,327 SOC sea + 110,716 rent = 489,605.

Input SHA-256 values (8 CSVs + saved request/tree/JSON) are in `environment.json`; each profile's
`sha256.txt` indexes every generated file (104 files full, 14 smoke). No OS page cache was cleared
(agreed in the plan); load is comparable within this machine, not as a cold-cache figure.

### AC-004 — counters and stage diagnostics explain the difference — PASSED

All 45 measured journals reproduce the accepted TASK-007 counters. `ACTIVE` and `ACTIVE_INLINE` are
identical in both scenarios; `SEQUENTIAL` differs only by the accepted local examination/operation
counts. The joint split is 10 direct 952 + 2 end-to-end 519 + 139 Sea → Rail + 121 SOC Sea → Rail +
58 Sea → Road = 330; 952/519 have zero Merge work, and composite Merge attempts equal
candidates + rejections (139 = 139 + 0, 121 = 121 + 0, 59 = 58 + 1).

The separate diagnostic run executed 3 iterations for each scenario/mode, in its own processes,
after the matrix. Median stage times in ms (nested stages may overlap; do not sum):

| Scenario | Mode | Sea | Drop Off | Rail | Merge | Parallel wall | 952 | 519 | SOC | Road |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| sea-rail | ACTIVE | 1.35 | 0.10 | 16.10 | 20.76 | 1.56 | — | — | — | — |
| sea-rail | ACTIVE_INLINE | 1.20 | 0.08 | 15.92 | 20.03 | — | — | — | — | — |
| sea-rail | SEQUENTIAL | 1.13 | 0.09 | 15.15 | 16.82 | — | — | — | — | — |
| joint | ACTIVE | 1.31 | 0.10 | 19.12 | 23.92 | 1.48 | 0.21 | 0.16 | 10.92 | 10.75 |
| joint | ACTIVE_INLINE | 1.29 | 0.11 | 17.53 | 22.01 | — | 0.22 | 0.11 | 9.82 | 9.66 |
| joint | SEQUENTIAL | 1.29 | 0.12 | 16.24 | 18.44 | — | 0.30 | 0.14 | 9.83 | 10.06 |

The corrected comparison view follows. Each cell is `left median; right median; range overlap`.
Only the p95/p99 ranges of `ACTIVE` vs `ACTIVE_INLINE` at `sea-rail-c4`, and the p50/p95/p99/
throughput ranges of `ACTIVE_INLINE` vs `SEQUENTIAL` at `sea-rail-c4`, do not overlap. Both
`joint-c1` comparison pairs overlap on every metric (8 of 8 metric pairs), so no direction is
claimed there.

| Group | Comparison | p50 | p95 | p99 | req/s |
| --- | --- | --- | --- | --- | --- |
| sea-rail-c1 | ACTIVE → ACTIVE_INLINE | 18.33; 18.58; yes | 19.83; 21.24; yes | 20.81; 25.91; yes | 54.33; 52.73; yes |
| sea-rail-c1 | ACTIVE_INLINE → SEQUENTIAL | 18.58; 17.44; yes | 21.24; 18.43; yes | 25.91; 19.12; yes | 52.73; 57.30; yes |
| sea-rail-c4 | ACTIVE → ACTIVE_INLINE | 22.69; 23.97; yes | 35.79; 25.31; no | 37.73; 26.50; no | 167.40; 165.63; yes |
| sea-rail-c4 | ACTIVE_INLINE → SEQUENTIAL | 23.97; 22.38; no | 25.31; 23.39; no | 26.50; 24.10; no | 165.63; 178.13; no |
| joint-c1 | ACTIVE → ACTIVE_INLINE | 34.41; 34.45; yes | 35.33; 35.61; yes | 36.63; 40.55; yes | 28.95; 28.83; yes |
| joint-c1 | ACTIVE_INLINE → SEQUENTIAL | 34.45; 33.08; yes | 35.61; 33.96; yes | 40.55; 35.32; yes | 28.83; 30.12; yes |
| joint-c4 | ACTIVE → ACTIVE_INLINE | 55.09; 53.62; yes | 81.65; 88.33; yes | 89.34; 96.31; yes | 69.63; 70.10; yes |
| joint-c4 | ACTIVE_INLINE → SEQUENTIAL | 53.62; 51.11; yes | 88.33; 59.30; yes | 96.31; 82.73; yes | 70.10; 76.80; yes |

The `sea-rail-c4` divergence is consistent with CPU oversubscription: `ACTIVE` runs two virtual-thread
branches per worker (eight concurrent branches on eight visible CPUs), while `ACTIVE_INLINE` runs
one stream per worker; its p95/p99 tail is lower although throughput ranges overlap. This is an
observation on this sample, not a proven cause. No speed-up threshold was defined, so the report
makes no speed-up claim.

### AC-005 — build, previous tests and offline benchmark reproducible — PASSED

The exact commands and exit codes are in section 2. The full suite has 30 suites / 225 tests: all 194
accepted tests are preserved, plus 31 TASK-008 tests in six suites (BenchmarkTest 15,
EquivalenceTest 5, ActiveInlineTest 4, EnvironmentTest 3, DiagnosticsTest 3, BenchmarkOutputTest 1).
The focused TASK-007 run has 26 tests; the focused TASK-008 run has 31. JUnit XML reports 0 failures,
0 errors and 0 skipped. `build.gradle` changes are unchanged from the reviewed candidate and only
register the task; dependencies and existing tasks are untouched.

The smoke profile launched six separate JVMs (2 scenarios × 3 modes, concurrency 1) with 1 s warmup /
2 s window / minimum 20 samples: 50–125 completions per run, 0 request errors, all included,
`problems=[]`. It verifies process launch, equivalence, summary admission and output format only.
The full profile launched 45 measured JVMs plus 6 diagnostic JVMs (51 distinct PIDs), produced the 36
final runs above and the SHA-256-indexed archive below. The working tree contains only allowed paths:
the benchmark test files, this report and the workflow-managed `status.json`; `git diff --check` is
clean, and the obsolete `specs/TASK-008/change-request.md` is untouched.

## 5. Deviations / CR / blockers

No change request is required: the approved specification, acceptance criteria, public contracts,
dependencies, protected tests/resources and designated reference files were not changed.
`ACTIVE_INLINE` remains an internal control; the standard entry remains `ACTIVE`. There are no
blockers.

Limitations recorded for the reviewer:

- The full series was measured on the uncommitted rework tree, because Implementer must not commit.
  Its identity is HEAD `dfca4e7`, dirty=true, tracked diff hash `4cadbd54…` and the 37-file source
  tree hash `a7fdc5b9…`; every measured journal records the same values. Submission will register
  these same bytes, so the tree hash remains the exact identity even though HEAD then changes.
- The OS page cache was not cleared, as agreed. The first process of each group reads local files;
  later processes can benefit from a warm cache. Load values are not cold-cache figures.
- Measurements are from one shared desktop Linux machine (Ubuntu 26.04.1, kernel 7.0.0-48-generic,
  x86_64, i5-1135G7, 8 visible CPUs, 38.85 GiB RAM). The cgroup exposes no CPU or memory cap
  (`cpu.max=max`, `memory.max=max`), so the machine was not otherwise isolated: CPU frequency
  scaling, background OS work and JIT/GC variability remain. G1 with fixed 1 GiB heap was used.
- One extension was required (`joint-c1` to 60 s). Both the primary 30 s and final 60 s series are
  preserved; all three modes of that group use the same 60 s window, and only the final series feeds
  the summary.
- The benchmark harness and its tests changed in this rework; no search implementation changed.
- `specs/TASK-008/status.json` is modified only by the workflow and was not hand-edited.

Archive and raw data (outside tracked files):

- Output root: `/tmp/sba-task008.2NIdMp` (`smoke/`, `full/`, `commands/`, `verify_task008.py`,
  `report_data.py`)
- Archive: `/tmp/sba-task008.2NIdMp/sba-task008-evidence.tar.gz`
- Size: 4,548,547 bytes (4.5 MB)
- SHA-256: `96a3d75ea001f82180b8baa8ce4789a631ba09d26138454f453b0e2a2ae88944`
- `full/summary.json` SHA-256: `63bf5555e5ead7ad5f9ad34886599b8145471116fa536b2a8e6af6fc961d17c6`
- `full/environment.json` SHA-256: `544df6ee44a73c1bc90001adaedb9ad52cb7ec81f49b800f261ca090c91e62ca`
- `smoke/summary.json` SHA-256: `62c6f0130a19ca21592b692f8b5a25c93ef82159b1468a2fd2ffd52e19c24598`
- Journals: `full/attempts/w*/**/run.json` (45 measured), `full/diagnostics/**/run.json` (6),
  `smoke/attempts/w2000/**/run.json` (6), plus each profile's `sha256.txt`
- `verify_task008.py` is the independent checker used for the 291,133 full and 2,593 smoke checks; it
  reads only saved JSON journals, recomputes hashes from the working tree and imports no project
  class.

## 6. Outcome

**COMPLETED.** All six review findings are fixed and all five acceptance criteria pass on the fresh
evidence: 36 final runs (three independent JVMs per configuration) with 95,305 completions, minimum
1,467 samples, 0 request errors and 90 over-window requests; 45 measured + 6 diagnostic processes
with 51 unique PIDs; the 30 s `joint-c1` primary series preserved and the equal 60 s rerun complete;
73 equivalence checks per process covering both concurrency levels for every mode with 0 violations;
load measured after all working structures are built (157.5–157.8 MB heap delta, 489,605 rows,
reference verification timed separately); window starts within 0.065 ms of the common release with
GC boundaries at the deadlines; revision and limits recorded and independently verified; 225 green
tests (194 accepted + 31 TASK-008); clean `git diff --check`; and a SHA-256-addressed archive. No
change request is required.
