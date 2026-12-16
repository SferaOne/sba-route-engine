# Implementation report — TASK-010 (C-01, C-05)

## Candidate changes / files

Base: `b15bc3d0388ed5033e282342730188431b34dc49` (`HEAD`, статус workflow `APPROVED`).
Изменения находятся в рабочем дереве; коммит и `submit` выполняет человек. `status.json` изменён workflow при `approve` и Implementer не редактировался.

| Путь | Изменение |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/RateSupport.java` | Новый package-private класс: `normalized`, `keyOf`, `keyFor`, общий поток корней `rootCandidates` |
| `src/main/java/com/sba/routeengine/search/SeaUnit.java` | `roots` использует `RateSupport.rootCandidates`; удалены дублированные условия и `normalized` |
| `src/main/java/com/sba/routeengine/search/SingleRateUnit.java` | Использует общий поток корней и сохраняет дополнительный фильтр `placeTo == request.placeTo` |
| `src/main/java/com/sba/routeengine/search/RailUnit.java` | Вызовы `SeaUnit.normalized` заменены на `RateSupport.normalized` |
| `src/main/java/com/sba/routeengine/search/RoadUnit.java` | То же |
| `src/main/java/com/sba/routeengine/search/DropOffUnit.java` | То же |
| `src/main/java/com/sba/routeengine/search/RentUnit.java` | То же |
| `src/main/java/com/sba/routeengine/search/Candidate.java` | `of` использует `RateSupport.keyFor`; `Candidate.keyFor` сохранён как делегат для существующего теста; `keyOf` удалён, реализация MD5 перенесена |
| `src/main/java/com/sba/routeengine/search/RouteCandidate.java` | `single` и `seaRoad` используют `RateSupport.keyOf/keyFor`; связь с `Candidate` остаётся только в `seaRail(Candidate)` |
| `src/main/java/com/sba/routeengine/search/SocResult.java` | `of` использует `RateSupport.keyFor`; зависимость от `Candidate` удалена |
| `src/test/java/com/sba/routeengine/search/Task010RootSelectionTest.java` | Новая точечная проверка пробела покрытия: внешний пункт при заданном/отсутствующем ограничении для Sea, счётчики корней, дополнительный фильтр 952 и независимые известные ключи/нормализация |

`git diff --stat HEAD -- src` (отслеживаемые файлы): 9 файлов, 20 вставок / 52 удаления. Новые файлы: `RateSupport.java` — 53 строки, `Task010RootSelectionTest.java` — 94 строки. Полный `git diff --stat` включает также workflow-изменение `specs/TASK-010/status.json` (10 строк, 8 вставок / 2 удаления). Существующие тесты, ресурсы, `reference/`, сборка, зависимости и утверждённые SDD не изменены:

- `git diff --exit-code HEAD -- build.gradle settings.gradle gradle gradlew gradlew.bat reference src/test/resources` → exit 0.
- `git diff --exit-code HEAD -- src/test/java` → exit 0 (новый тест untracked, существующие не тронуты).
- `git diff --exit-code HEAD -- specs/TASK-010/spec.md specs/TASK-010/plan.md specs/TASK-010/tasks.md` → exit 0.
- `git diff --check` → exit 0.

## Commands, exit codes, actual results

Окружение: `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`, `PATH="$JAVA_HOME/bin:$PATH"`.
Алиас `tk-check` в shell отсутствует, поэтому использован предписанный `python3 "$HOME/.workflow/workflow.py"`.
Артефакты baseline: `/tmp/sba-task010.baseline.wRhpQW`. Артефакты candidate: `/tmp/sba-task010.candidate.NKZp2k`.

| Команда | Exit | Фактический результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-010` | 0 | `APPROVED` |
| `python3 "$HOME/.workflow/workflow.py" check TASK-009` | 0 | `ACCEPTED` |
| `java -version` | 0 | OpenJDK Corretto 21.0.5.11.1 LTS |
| `./gradlew --version` | 0 | Gradle 8.12.1, daemon JVM Corretto 21.0.5 |
| baseline `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 54s`; JUnit XML: 31 набор, 228 тестов, 0 отказов/ошибок/пропусков (`junit-baseline-summary.json`, `test-names-baseline.txt`) |
| candidate `./gradlew --offline test --tests '...SeaUnitTest' --tests '...SingleRateUnitTest' --tests '...Task010RootSelectionTest' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 2s` |
| candidate `./gradlew --offline test --tests '...Task006PublicRatesTest' --tests '...Task007*Test' --tests '...Task008*Test' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 17s`; 10 наборов, 68 тестов, 0 отказов/ошибок/пропусков |
| candidate `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 57s`; JUnit XML: 32 набора, 231 тест, 0 отказов/ошибок/пропусков |
| candidate `./gradlew --offline test --tests '...SeaUnitTest' --tests '...SingleRateUnitTest' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 2s` |
| candidate `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 54s`; 32 набора, 231 тест, 0 отказов/ошибок/пропусков |
| базовый `jdeps -verbose:class -filter:none build/classes/java/main` и `javap -c -p ...` | 0 / 0 | baseline `jdeps.txt` 596 строк sha256 `aa6238bf…`; `call-sites.txt` 2374 строки sha256 `bc91ef52…`; `project-edges.txt` 125 рёбер sha256 `2579b1fe1bd9260917414d42bf16f5c018a7d1748c2ff41b313a1aeb53791ace` (совпал с TASK-009) |
| candidate `jdeps` и `javap` по тем же классам | 0 / 0 | `jdeps.txt` 612 строк sha256 `545eb7ea…`; `call-sites.txt` 2157 строк sha256 `1d7e4145…`; `project-edges.txt` 134 ребра sha256 `007f7b2f…` |
| `javap -c -p ... com.sba.routeengine.search.RateSupport` | 0 | `ratesupport-javap.txt` (152 строки), подтверждает `normalized`, `keyOf`, `keyFor`, `rootCandidates` |
| baseline контрольная проба `Task010ControlProbe` | 0 | `control-baseline.txt`, sha256 `ca55a1df50ea44e1db9e26e7d65e80f69e92507e06b3e6ef7406d1d63a372bca` |
| candidate та же проба (тот же исходник пробы, перекомпилирован против candidate) | 0 | `control-candidate.txt`, sha256 `ca55a1df50ea44e1db9e26e7d65e80f69e92507e06b3e6ef7406d1d63a372bca`; `diff -u` с baseline пуст (`control.diff`), 2033 строки |
| candidate smoke `./gradlew --offline task008Benchmark -Ptask008Profile=smoke -Ptask008Output=.../smoke` | 0 | `BUILD SUCCESSFUL in 59s`; 2 группы × 3 режима, все `exitCode=0`, `equivalence.passed=true`, `candidateCounts={'sea-rail':139,'joint':330}`, `violations=[]`, `problems=[]` |
| `git diff --check`; проверки защищённых путей выше | 0 | пробельных ошибок и изменений защищённых путей нет |

Сравнение JUnit XML: все 228 имён baseline присутствуют в candidate (`missing_baseline_names=[]`); добавлены 3 теста `Task010RootSelectionTest`. System-out существующих 31 набора побайтно совпадает с baseline; отличается только новый набор. Сводка: `junit-summary.json`.

## AC evidence (passed / failed / not verified)

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | PASSED | `RateSupport.rootCandidates` содержит один набор общих условий: бакет `rates.withPlaceFrom(request.placeFrom())`, `deliveryType`, `unitType`, необязательный `placeFromExtId` через `normalized`, `placeFrom != placeTo`, `dateTo != null && rootEndAtOrAfterBuildMoment(dateTo)`. `SeaUnit.roots` вызывает его напрямую; `SingleRateUnit.roots` добавляет `rate.placeTo() == request.placeTo()`. `peek(examined)` стоит до фильтров, `peek(passed)` — после всех фильтров в каждом владельце. Повторены `SeaUnitTest` и `SingleRateUnitTest` (exit 0), добавлена точечная проверка `Task010RootSelectionTest`: внешний пункт задан/не задан, тип, оборудование, разные места, `null` конца, граница полуночи/истечения, отдельная доставка 952, счётчики `7/1` и `7/2` для Sea, `8/1` для 952. Контрольные счётчики baseline и candidate идентичны: Sea 215 `rootsExamined=11915, rootsPassed=122`; SOC Sea 995 `1914/28`; 952 `3980/10`; 519 `3980/2`. Контрольные ID/ключи TASK-004 присутствуют в неизменном полном выводе пробы: 952 `1838911` → `923067f2fbad43c4cb6631dbbfdae021`, 519 `1815422` → `a05baa800e01c78214485d7fda3f56e7`, пара `1828033,1813157` → `1642435f68033c3bf93ea7727e1f320c`; ключи также проверены независимыми константами в новом тесте. |
| AC-002 | PASSED | Реализация `normalized`, `keyOf`, `keyFor` перенесена в package-private `RateSupport`, не зависящий от `SeaUnit`/`Candidate`/`RouteCandidate`/`SocResult`. Рабочие вызовы `SeaUnit.normalized` в Rail, Road, Drop Off, Rent и SingleRate заменены: в исходниках и `javap` candidate 0 вызовов `SeaUnit.normalized` (было 13 строк / 17 вызовов в 5 файлах). `Candidate.of` и `RouteCandidate`/`SocResult` используют `RateSupport.keyFor/keyOf`; в `javap` candidate 0 вызовов `Candidate.keyOf/keyFor` из `RouteCandidate`/`SocResult` (baseline: `Candidate.keyOf` в `RouteCandidate.single`, `Candidate.keyFor` в `RouteCandidate.seaRoad` и `SocResult.of`). `Candidate.keyFor` сохранён делегатом и вызывается существующим `Task007SequentialStrategyTest` (проходит). `RouteCandidate` сохраняет связь с `Candidate` в `seaRail(Candidate)`; `SocResult → Candidate` удалена. Подтверждены `null→0`, `0→0`, `7→7` и прежний MD5 для одиночного/двухплечевого контроля. |
| AC-003 | PASSED | Одинаковая проба `Task010ControlProbe` на baseline и candidate дала побайтно одинаковый вывод (`control.diff` пуст): `SearchOrchestrator.search` 139 кандидатов; три режима `SearchOrchestrator` по 139; `JointSearchOrchestrator.search` 330; три режима `JointSearchOrchestrator` по 330; `SocSearchOrchestrator.search` 121. Полные поля кандидатов, кратность, проекции, операции и девять счётчиков по каждой топологии и режиму совпали. JUnit system-out подтверждает SQL-срез: 254/738 объекта/детали, публичное 253/735, исключён `4ba60002d85ccb7d3c63a3ad7ad51ac2`, полный поток 330, 77 вне среза, проекция `{59=17, 65=21, 72=215}`, 145 Drop Off и 96 Rent, разбиения 139/121/58/10/2 и 107/96/38/10/2. Ошибки, штатный режим, конкурентность и диагностические этапы покрыты прошедшими `SearchOrchestratorTest`, `Task007*Test`, `Task008*Test`. |
| AC-004 | PASSED | Повторные реализации общих предикатов корней: 5 дублированных условий в двух методах → 0 (общие условия определены один раз в `RateSupport.rootCandidates`; всего filter-выражений корней 11 → 6 с сохранённым `placeTo` в SingleRate). Нормализованные проектные рёбра классов: 125 → 134. Удалено 6 рёбер: `DropOffUnit→SeaUnit`, `RailUnit→SeaUnit`, `RentUnit→SeaUnit`, `RoadUnit→SeaUnit`, `SingleRateUnit→SeaUnit`, `SocResult→Candidate`. Добавлено 15: 9 рёбер `{Candidate, DropOffUnit, RailUnit, RentUnit, RoadUnit, RouteCandidate, SeaUnit, SingleRateUnit, SocResult}→RateSupport` и 6 исходящих `RateSupport→{Rate, RateSet, SearchCounters, SearchCounters$Stage, SearchParameters, SearchRequest}`. Это увеличение общего числа рёбер вызвано выделением одного общего класса; целевые утилитарные связи PU→SeaUnit (5→0) и SocResult→Candidate (1→0) удалены. `RouteCandidate→Candidate` остаётся для преобразования `seaRail(Candidate)`, `SearchOrchestrator/SocSearchOrchestrator/JointSearchOrchestrator→SeaUnit` — композиция владельцев. Списки рёбер и diff: `project-edges.txt`, `project-edges.diff`; список изменённых файлов выше; байткод: `call-sites.txt`, `ratesupport-javap.txt`. Защищённые тесты, входы, сборка, зависимости и контракты не изменены (exit 0 проверок выше). |
| AC-005 | PASSED | Все офлайн-команды плана выполнены с exit 0, включая полный `clean build`, `test --rerun-tasks` (231 тест: все 228 baseline + 3 добавленных), целевые наборы, `smoke` и `jdeps`/`javap`. `git diff --check` exit 0. Расхождения с baseline отсутствуют; конфликтов контрактов нет. Заявлений о задержке/памяти не делается: smoke использован только как проверка запуска и формата. |

Контрольные файлы:

- `/tmp/sba-task010.baseline.wRhpQW/control-baseline.txt`, `jdeps.txt`, `call-sites.txt`, `project-edges.txt`, `junit-baseline/`, `junit-baseline-summary.json`, `test-names-baseline.txt`.
- `/tmp/sba-task010.candidate.NKZp2k/control-candidate.txt`, `control.diff`, `jdeps.txt`, `call-sites.txt`, `project-edges.txt`, `project-edges.diff`, `ratesupport-javap.txt`, `junit-candidate/`, `junit-summary.json`, `smoke/summary.json`, логи сборки/целевых прогонов/полного прогона/smoke.

## Deviations / CR / blockers

- Добавлен один новый тестовый файл `Task010RootSelectionTest.java` (3 проверки) для пробела покрытия: SeaUnitTest не проверял несовпадение заданного внешнего пункта, а также счётчики корней и независимые константы ключей/нормализации. Существующие baseline-тесты не изменялись.
- Алиас `tk-check` в shell отсутствует; использован `python3 "$HOME/.workflow/workflow.py"` по `AGENTS.md`.
- Противоречий между утверждёнными документами и контрактами не обнаружено; `change-request.md` не создавался.
- Коммит, `submit`, `approve` и изменение `status.json` не выполнялись Implementer.

Outcome: COMPLETED
