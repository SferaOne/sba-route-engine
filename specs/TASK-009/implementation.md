# Отчёт аудита TASK-009 — JVM Deslop и архитектурный аудит

Офлайн-аудит принятого одно-JVM среза на кандидате TASK-008 `920200b90863a3206ab1155377f3ab1fc71db90a`. Изменения рабочего кода, тестов, сборки, эталонов и контрактов не выполнялись. Отчёт содержит доказанные наблюдения, кандидатов на упрощение для решения по TASK-010 и ограничения проверки.

| Поле | Значение |
| --- | --- |
| Task ID | TASK-009 |
| Статус workflow | `APPROVED` (подтверждено `workflow.py check TASK-009`, не изменялся) |
| TASK-008 | `ACCEPTED` (подтверждено `workflow.py check TASK-008`) |
| Base (status.json) | `30d9bcef27d53ceef48c0d89c647f49bef87972f` |
| Рабочая ревизия (HEAD) | `30d9bcef27d53ceef48c0d89c647f49bef87972f` («TASK-009 Created») |
| Кандидат аудита | `920200b90863a3206ab1155377f3ab1fc71db90a` («TASK-008 Reworked 2», предок HEAD) |
| Дерево `src/main/java` кандидата | `119b871b78cca0c0324ff99d5b09b4b6496f98aa` |
| Дерево `src` кандидата / HEAD | `607319289a9a5951afa1a7a35b8276a030486fcb` / совпадает |
| Хеш исходников архива TASK-008 (`sourceTreeSha256`, 39 файлов) | `095a0a1bc804c1ba4d535f77edd86d634bdc502a2cc2810e00f82344370a6c87` |
| Архив TASK-008 | `/tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` |
| SHA-256 архива TASK-008 | `edb70e4925f5ea9057a6fd2648cd6b06e98992655a66a5bb0dc1ecf4ec4adc57` |
| JDK | Corretto `/home/maxim/.jdks/corretto-21.0.5`, `javac 21.0.5`, `jdeps 21.0.5` |
| Каталог артефактов аудита | `/tmp/sba-task009.yHXzPw` (классы, `jdeps.txt`, графы); повторная сборка — `/tmp/sba-task009.repro.rqH4CT` |
| Итог | `COMPLETED`, CR не требуется |

## 1. Вход аудита и принятый baseline (AC-001)

Зафиксированы и сверены:

- `workflow.py check TASK-009` → `APPROVED`; `workflow.py check TASK-008` → `ACCEPTED`. Файл `specs/TASK-009/status.json` изменён workflow (переход `DRAFT` → `APPROVED`), не Implementer; других изменений в рабочем дереве нет (`git status --porcelain` → только ` M specs/TASK-009/status.json`).
- Кандидат `920200b…` — предок HEAD; `git diff --stat 920200b HEAD -- src build.gradle settings.gradle` пуст, рабочее дерево `src` идентично кандидату, `git status --porcelain src build.gradle` пуст. Аудит выполнен на исходниках, извлечённых `git archive 920200b -- src/main/java` в `/tmp/sba-task009.yHXzPw`.
- `git rev-parse 920200b:src/main/java` = `119b871b…`; `git rev-parse 920200b:src` = `607319289a…` = `HEAD:src`.
- SHA-256 архива независимого ревью TASK-008 совпал: `edb70e4925f5ea9057a6fd2648cd6b06e98992655a66a5bb0dc1ecf4ec4adc57` (`sha256sum`). Архив читается, содержит 45 журналов замеров (36 итоговых: 4 группы × 9 запусков; 9 первичных `joint-c1` с окном 30 с), 6 диагностических журналов и 6 журналов `smoke`.
- `sourceTreeSha256` архива независимо пересчитан по Git-объектам кандидата: 39 файлов (`build.gradle`, 26 файлов `src/main/java/com/sba/routeengine/search`, 12 файлов `Task008*.java`), все 39 хешей совпали с `full/environment.json.revision.sourceFiles`, лишних и недостающих нет; итог `095a0a1b…` совпал с архивом. Значит измеренный в архиве код идентифицирован как кандидат `920200b`.
- В `full/environment.json`: `gitHead=920200b…`, `workingTreeDirty=true`, `gitStatus=["M specs/TASK-008/status.json"]`, `gitDiffSha256=bf18b667…` (файл статуса управляется workflow и на код не влияет). 11 SHA-256 входов манифеста присутствуют; машина i5-1135G7, 8 видимых CPU, Corretto 21.0.5, `-XX:+UseG1GC -Xms1g -Xmx1g`, страничный кэш ОС не сбрасывался.
- JUnit: независимый прогон `./gradlew --offline test --rerun-tasks` завершился с exit 0 (`BUILD SUCCESSFUL in 53s`); по JUnit XML 31 набор, **228 тестов**, 0 отказов, 0 ошибок, 0 пропусков. Прогон повторён на коде, побайтно совпадающем с кандидатом.
- SQL-срез подтверждён независимым прогоном целевых тестов: `Task006PublicRatesTest` — JSON 254 объекта / 738 деталей, публичных **253 / 735**, исключён ключ `4ba60002d85ccb7d3c63a3ad7ad51ac2`; полный поток **330** кандидатов, из них 253 общих и **77** вне среза; `Task007ReferenceComparisonTest` — 330 кандидатов в обоих режимах, разбиение 139/121/58/10/2, публичное 107/96/38/10/2, 735 деталей, 145 привязок Drop Off и 96 Rent, проекция JSON `{59=17, 65=21, 72=215}`.
- Область измерений TASK-008: один снимок из 8 CSV (489 605 строк: 43 623 + 39 900 + 4 206 + 191 270 + 16 779 + 22 784 + 60 327 + 110 716), запрос 2 → 72, оборудование 8, `placeFromExtId` не задан, момент построения `2024-04-05T00:00:00+03:00`, тип Drop Off 259, подстановка агента 8332, пустой NAK, контролируемые значения `clientId=0`, `isAgent=false`, `conditionId=0`, `ReferenceDirectories.assumeComplete()`. Профиль `full`: прогрев 15 с, окно 30 с (для `joint-c1` продлено до 60 с с сохранением первичной серии), `minSamples=1000`, 3 повтора, конкурентность 1 и 4. Сводка архива: `attempts=5`, `configurations=4`, `excluded=[]`, `problems=[]`.

## 2. Статический граф и роли (AC-002)

Метод: `javac --release 21` по 26 файлам `src/main/java` кандидата в `/tmp/sba-task009.yHXzPw/classes`, затем `jdeps -verbose:class -filter:none`. Из журнала `jdeps` выделены внутрипроектные рёбра уровня классов и отдельно нормализованные (вложенные классы свёрнуты во внешние, self-рёбра удалены).

| Артефакт | Размер | SHA-256 |
| --- | ---: | --- |
| `/tmp/sba-task009.yHXzPw/jdeps.txt` | 596 строк | `cbe4a5135f149cd10ef9add5def75eae4c26c95463aae59ef8f6b780a769e37d` |
| `/tmp/sba-task009.yHXzPw/project-edges.txt` (рёбра по формуле плана) | 125 рёбер | `2579b1fe1bd9260917414d42bf16f5c018a7d1748c2ff41b313a1aeb53791ace` |
| `/tmp/sba-task009.yHXzPw/project-edges-normalized.txt` (уровень классов) | 91 ребро | `d0b6cc35ac4ff67204fcfd83684a306cbfc2938487e890b83dc84b8dc5ec4a7a` |

Воспроизводимость: сборка и `jdeps` повторены в отдельном каталоге `/tmp/sba-task009.repro.rqH4CT` (exit 0/0); `jdeps.txt` совпал побайтно (`cbe4a513…`), `project-edges.txt` совпал (`2579b1fe…`), `diff -u` пуст.

Разметка ролей (по исходникам кандидата):

| Роль | Классы |
| --- | --- |
| Загрузка и хранение | `RateCsvLoader`, `RateSet`, `Rate`, `MissingColumns`, `RateSourceException`, `ReferenceDirectories`, `SearchRequest`, `SearchParameters`, `SearchStrategy` |
| PU и каталоги операций | `SeaUnit` (215, 995), `RailUnit` (214), `RoadUnit` (1222), `DropOffUnit` (259), `RentUnit` (996), `SingleRateUnit` (952, 519) |
| Оркестрация и модели | `SearchOrchestrator`, `SocSearchOrchestrator`, `JointSearchOrchestrator`, `Candidate`, `RouteCandidate`, `RoadConnection`, `SocResult`, `SocAmbiguityException`, `SearchRun` |
| Диагностика | `SearchCounters`, `SearchDiagnostics` |

**Контрольная связь `RoadUnit` → `DropOffUnit`.** Подтверждена в `project-edges.txt` и в исходнике: `RoadUnit.connections` вызывает `dropOff.matching(sea, road, dropOff.operationsAt(road.placeFrom(), parameters))` ([RoadUnit.java:45–46](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L45)). Характер — прямой вызов методов каталога Drop Off из PU (не через оркестратор): `operationsAt` — package-private ([DropOffUnit.java:30](../../src/main/java/com/sba/routeengine/search/DropOffUnit.java#L30)), `matching` — public ([DropOffUnit.java:58](../../src/main/java/com/sba/routeengine/search/DropOffUnit.java#L58)). Обратной связи нет: `DropOffUnit` не ссылается на `RoadUnit`. Сопоставление с принятым срезом: TASK-004 ALT-03 требует Drop Off с `dropoff.place_to = road.place_from`, `place_across = road.place_across`, исходными сторонами Sea, оборудованием, alarm и включительным периодом вокруг конца пары; пара без операции исключается ([TASK-004](../TASK-004/spec.md), [BR-05](../../docs/business-rules/rules-catalog.md)). Переданный `road` в `matching` семантически используется как второе плечо пары (`dateTo`, `placeAcross`), что соответствует ALT-03. Один экземпляр `DropOffUnit` и один `RateSet` Drop Off разделяются `SearchOrchestrator` (Sea → Rail) и `RoadUnit` (Sea → Road) — в benchmark ([Task008Benchmark.java:1600–1610](../../src/test/java/com/sba/routeengine/search/Task008Benchmark.java#L1600)) и в тестах.

**Статические циклы.** На нормализованном графе (уровень классов) компонент сильной связности размера > 1 нет (Tarjan, скрипт аудита). На сыром графе есть только локальные группы «внешний класс ↔ его вложенные классы»: `SearchCounters` + `$Counter/$Scope/$Snapshot/$Stage/$Stage$1`; `SearchDiagnostics` + `$Collector/$Scope/$StageTiming`; `SearchOrchestrator` + `$1`. Межклассовых циклов и циклов между владельцами нет; рёбра направлены от оркестраторов к PU, моделям, счётчикам и диагностике, `Rate` — лист.

**Переходы между владельцами (ручная сверка).**

1. `RoadUnit` → `DropOffUnit` — данные каталога Drop Off, контрольная связь (см. выше).
2. `DropOffUnit`, `RailUnit`, `RoadUnit`, `RentUnit`, `SingleRateUnit` → `SeaUnit` — только вызов статического `SeaUnit.normalized(Integer)` (NULL → 0): [RailUnit.java:96–99,134](../../src/main/java/com/sba/routeengine/search/RailUnit.java#L96), [RoadUnit.java:62–64,94](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L62), [DropOffUnit.java:87](../../src/main/java/com/sba/routeengine/search/DropOffUnit.java#L87), [RentUnit.java:52,56](../../src/main/java/com/sba/routeengine/search/RentUnit.java#L52), [SingleRateUnit.java:30](../../src/main/java/com/sba/routeengine/search/SingleRateUnit.java#L30). Зависимости от данных или логики Sea нет — это утилита нормализации, размещённая в классе-владельце Sea.
3. `SocSearchOrchestrator` → `RailUnit.joint` (package-private, общий стык M-01–M-04 без `place_across`) и `SearchOrchestrator.sequential` → `RailUnit.joint`; `SearchOrchestrator.merge` (ACTIVE/ACTIVE_INLINE) → `RailUnit.connections(sea, request, allowedPlaceAcross, parameters)`. Цикла нет, оба оркестратора не зависят друг от друга.
4. `JointSearchOrchestrator` → `SearchOrchestrator` и `SocSearchOrchestrator` (композиция оркестраторов, без обратной связи), → `SeaUnit.roots` (переиспользование Sea-владельца для Road-ветки), → `SingleRateUnit`, → `RoadUnit`.
5. `RouteCandidate` и `SocResult` → `Candidate` только из-за статических `Candidate.keyOf/keyFor` (MD5 ключа дерева): [Candidate.java:42–54](../../src/main/java/com/sba/routeengine/search/Candidate.java#L42), [RouteCandidate.java:54,62](../../src/main/java/com/sba/routeengine/search/RouteCandidate.java#L54), [SocResult.java:35](../../src/main/java/com/sba/routeengine/search/SocResult.java#L35).

**Границы, оставленные архитектурной гипотезой.** `ARCHITECTURE.md` и [service-classification.md](../../docs/domain/service-classification.md) фиксируют владельца 259, 996 и 519 как открытый, а 952 — как отдельную возможность Rail. В коде 952 и 519 объединены в `SingleRateUnit` ([SingleRateUnit.java:13–36](../../src/main/java/com/sba/routeengine/search/SingleRateUnit.java#L13)), в `RailUnit` остаётся только 214; Drop Off и Rent — самостоятельные каталоги. Это не нарушение принятого контракта, а фактическая раскладка владельцев, которую нужно учесть при выборе границ шардов в TASK-011.

## 3. Матрица проверенных областей и находки (AC-003)

Каждая находка содержит место в коде, наблюдаемое поведение/связь, основание в контракте, влияние, статус доказательства и способ перепроверки. Ссылки на строки даны по кандидату `920200b`.

### 3.1. PU, операции и оркестрация

| Область | Что проверено | Наблюдение / статус |
| --- | --- | --- |
| Владельцы и операции | `SeaUnit`, `RailUnit`, `RoadUnit`, `DropOffUnit`, `RentUnit`, `SingleRateUnit`, три оркестратора; граф и исходники | **F-01.** Владельцы: Sea (215, 995), Rail (214), Road (1222), Drop Off (259), Rent (996), Single (952, 519). Подтверждено. Границы 259/996/519 открыты гипотезой (см. §2). |
| Контрольная связь | `RoadUnit.connections` → `DropOffUnit`; TASK-004 ALT-03 | **F-02.** Прямой вызов каталога Drop Off из PU, не через оркестратор; обратной связи нет; соответствует ALT-03. Подтверждено. |
| Статические циклы | Tarjan по нормализованному и сырому графу | **F-03.** Межклассовых циклов нет; только вложенные классы. Подтверждено. |
| Прямые вызовы между владельцами | `JointSearchOrchestrator` → `SearchOrchestrator`/`SocSearchOrchestrator`; `SocSearchOrchestrator` → `RailUnit.joint`; PU → `SeaUnit.normalized`; `RouteCandidate`/`SocResult` → `Candidate.keyOf` | **F-04.** Зависимости допустимы в принятом срезе; `normalized` и `keyOf/keyFor` — утилитарные связи, создающие в графе ложное впечатление зависимости от владельца. Подтверждено. |
| Стратегии | `SearchStrategy`, `SearchOrchestrator.search(…, strategy)`, `JointSearchOrchestrator.run` | **F-05.** `SEQUENTIAL` и `ACTIVE_INLINE` применяются только к Sea → Rail; SOC, Sea → Road, 952, 519 используют принятый поиск — соответствует TASK-007. Не дефект. |
| Передача ошибок | `SearchOrchestrator.active` (join + unwrap + propagate), `activeInline`, `sequential` | **F-06.** Ошибки веток `ACTIVE` передаются неизменёнными (`RuntimeException`/`Error`), покрыто `SearchOrchestratorTest`. Подтверждено. |

### 3.2. Доступ к данным и локальность

| Область | Что проверено | Наблюдение / статус |
| --- | --- | --- |
| Загрузка CSV | `RateCsvLoader.load` и `sha256` | **F-07.** Каждый CSV читается дважды: сначала целиком для SHA-256 ([RateCsvLoader.java:37,102–114](../../src/main/java/com/sba/routeengine/search/RateCsvLoader.java#L37)), затем повторно для разбора ([RateCsvLoader.java:42](../../src/main/java/com/sba/routeengine/search/RateCsvLoader.java#L42)). Для 8 файлов ≈ 151,4 MiB это двойной объём чтения в фазе загрузки. Замер фазы загрузки архива: 2,55–3,37 с (включает чтение, проверку SHA и построение всех структур); раздельного вклада двойного чтения нет. Подтверждено (код), влияние на задержку не измерялось. |
| Индексы `RateSet` | `RateSet.of/index` ([RateSet.java:24–28,53–62](../../src/main/java/com/sba/routeengine/search/RateSet.java#L24)); фактические вызовы `withPlaceFrom/withPlaceTo` в рабочем снимке benchmark ([Task008Benchmark.java:1591–1615](../../src/test/java/com/sba/routeengine/search/Task008Benchmark.java#L1591)) | **F-08.** `RateSet` всегда строит оба индекса (`byPlaceFrom`, `byPlaceTo`) независимо от роли набора. В рабочем снимке benchmark построено 18 индексов `RateSet` (8 наборов × 2 + 2 у объединённого 952/519) и один `RentUnit.byDirection`; реально читаются 7: `byPlaceFrom` для `sea`, `socsea`, `rail`, `car`, объединённого 952/519; `byPlaceTo` для `dropoff`; `RentUnit.byDirection`. Не читаются 12: оба индекса `direct` и `endtoend` (используется только `.rates()`), `byPlaceTo` для `sea`/`socsea`/`rail`/`car`/объединённого 952/519, оба индекса `rent` (`RentUnit` строит свой `byDirection`), `byPlaceFrom` для `dropoff`. Подтверждено (код + места вызовов). Влияние — время и память фазы загрузки (измерено: 2,55–3,37 с, +157,53–157,92 МБ heap на весь снимок); на задержку запроса не влияет. Отдельного измерения доли неиспользуемых индексов нет. |
| Копии и производные представления | `concat` + `RateSet.of` для 952/519; `RentUnit.byDirection` | **F-09.** Объединённый `RateSet` 952+519 (83 523 ставки) создаётся копированием списка, повторной сортировкой, проверкой уникальности id и построением двух индексов, хотя исходные `RateSet` `direct` и `endtoend` остаются в снимке (дублируются списки и индексы, объекты `Rate` общие). Места: [Task008Benchmark.java:1608–1609](../../src/test/java/com/sba/routeengine/search/Task008Benchmark.java#L1608), [Task004ReferenceDatasetTest.java:1011](../../src/test/java/com/sba/routeengine/search/Task004ReferenceDatasetTest.java#L1011), [Task006PublicRatesTest.java:592–593](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L592), [Task007ReferenceComparisonTest.java:125–126](../../src/test/java/com/sba/routeengine/search/Task007ReferenceComparisonTest.java#L125). Подтверждено (код). Влияние — память/время загрузки; отдельного измерения нет. |
| Совместный доступ к снимку | `RateSet`/`Rate` immutable; `active` ветви на разных наборах; композиция benchmark | **F-10.** Совместно используются: `RateSet sea` (два `SeaUnit`), `RateSet rail` (два `RailUnit`), `DropOffUnit` (`SearchOrchestrator` и `RoadUnit`). Мутаций нет (`List.copyOf`, `Map.copyOf`, `Rate` — record). Параллельные ветви `ACTIVE` читают разные наборы (`sea`, `dropoff`). Подтверждено. Нарушений не найдено. |
| Граница расчёта и эталонов | `grep` по `src/main/java` на `reference`, `expected-results`, `result.json`, `prc_rate_tree`; `ReferenceDirectories` | **F-11.** Production-код не обращается к `reference/`: совпадения только в javadoc/именах. `RateCsvLoader` читает переданный вызывающим путь; справочники задаются явным допущением `ReferenceDirectories.assumeComplete()`. Всё чтение эталонов — в тестах (`Task004Csv`, `Task006PublicRatesTest`, `Task008ReferenceStructure`, `Task008Benchmark.verifyReferenceHashes`). Подтверждено. Нарушений не найдено. |
| Композиция снимка в тестах | 4 полные композиции `Orchestrators` | **F-12.** Одинаковый wiring повторён в [Task004ReferenceDatasetTest.java:1005–1012](../../src/test/java/com/sba/routeengine/search/Task004ReferenceDatasetTest.java#L1005), [Task006PublicRatesTest.java:585–594](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L585), [Task007ReferenceComparisonTest.java:119–127](../../src/test/java/com/sba/routeengine/search/Task007ReferenceComparisonTest.java#L119), [Task008Benchmark.java:1599–1610](../../src/test/java/com/sba/routeengine/search/Task008Benchmark.java#L1599) (плюс мини-композиции в изолированных тестах). Подтверждено (код). Влияние — риск расхождения конфигурации между проверками; production-кода не касается. |
| Идентификация кода в архиве | `Task008Environment.sourceFiles` ([Task008Environment.java:83–94](../../src/test/java/com/sba/routeengine/search/Task008Environment.java#L83)); пересчёт по Git | **F-13.** `sourceTreeSha256` покрывает 39 файлов (`build.gradle`, production, `Task008*`), но benchmark исполняет также `Task004Csv.sha256/forEach`, Jackson и (в тестах) `SearchFixture`; они не входят в 39. Полная идентификация обеспечивается связкой `gitHead` + `workingTreeDirty` + `gitDiffSha256`; в архиве `gitStatus=["M specs/TASK-008/status.json"]`, что не влияет на код. Подтверждено; см. ограничения (§8). |

### 3.3. Ответственность и избыточность

| Область | Что проверено | Наблюдение / статус |
| --- | --- | --- |
| Корни M-01 | `SeaUnit.roots` ([SeaUnit.java:24–45](../../src/main/java/com/sba/routeengine/search/SeaUnit.java#L24)) и `SingleRateUnit.roots` ([SingleRateUnit.java:22–36](../../src/main/java/com/sba/routeengine/search/SingleRateUnit.java#L22)) | **F-14.** 5 из 6 предикатов идентичны (`deliveryType`, `unitType`, `placeFromExtId` с нормализацией, `placeFrom != placeTo`, `dateTo != null && rootEndAtOrAfterBuildMoment`); `SingleRateUnit` добавляет `placeTo == request.placeTo`. Подтверждено построчным сравнением. Кандидат C-01. |
| Стык Rail/Road | `RailUnit.connections(3-арг)` ([RailUnit.java:87–111](../../src/main/java/com/sba/routeengine/search/RailUnit.java#L87)), `RailUnit.joint` (54–79), `connections(4-арг)` (31–44); `RoadUnit.joins` ([RoadUnit.java:57–74](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L57)) | **F-15.** `hasJoinDirectories` ≡ `hasDestinationDirectories`; `nakClientMatches` идентичны дословно; `chartererMatches` совпадает, кроме исключения места 58 только в Rail (ALT-02: «Для 1222 сравнение действует и в месте 58»); остальные предикаты стыка (оборудование, alarm, ext, `placeTo == request.placeTo`, даты, строгий интервал) идентичны. В `RoadUnit.joins` проверка `road.placeFrom() == sea.placeTo()` дублирует бакет `rates.withPlaceFrom(sea.placeTo())` ([RoadUnit.java:38,60](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L38)). Подтверждено. Кандидат C-02. |
| Перегрузки RailUnit и счётчики | `RailUnit.joint` (54–79), `SearchCounters.Stage` (25–74), `Counter` (188–244) | **F-16.** Три точки входа `RailUnit` и механизм `traceExamined/stopTrace/examined(Rate)/reconcile` нужны для точного учёта при переопределении `RailUnit` в тестах TASK-007 ([Task007SequentialStrategyTest.java:268–285,426–435,495–517](../../src/test/java/com/sba/routeengine/search/Task007SequentialStrategyTest.java#L268), [SocSearchOrchestratorTest.java:214](../../src/test/java/com/sba/routeengine/search/SocSearchOrchestratorTest.java#L214)); в production-пути (`getClass() == RailUnit.class`) trace не используется. Обосновано контрактом счётчиков TASK-007 AC-004, но является основной сложностью учёта. Подтверждено. Кандидат C-06 (требует решения по контракту счётчиков). |
| Drop Off операции | `DropOffUnit.compatibleWith` (44–51), `matching` (58–83), `compatible` (85–91) | **F-17.** В пути Sea → Rail `matching` получает список, уже отфильтрованный `compatibleWith` ([SearchOrchestrator.java:130,142](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L130), `activeInline` 115–121, `sequential` 173–178), и повторно проверяет `compatible` для каждого элемента; в пути Sea → Road вход — `operationsAt` (без фильтра), поэтому проверка необходима. Повторная проверка не меняет результат и счётчики (`examined/passed` считаются одинаково), влияет только на объём работы. Подтверждено. Кандидат C-07 (низкий приоритет). |
| Диагностика | `SearchDiagnostics` ([SearchDiagnostics.java:18–27,33–51,79–94](../../src/main/java/com/sba/routeengine/search/SearchDiagnostics.java#L18)); вызовы `timed` в горячем пути | **F-18.** `Collector current` — process-wide `volatile`, `use()` без синхронизации: корректно только для одного активного диагностируемого запроса в процессе. В сериях latency/throughput диагностика выключена (в измеряемых `run.json` нет этапов, `Task008Benchmark` строка 52), в диагностических процессах — по одному запросу (6 журналов). Подтверждено (код + журналы). Ограничение для TASK-011, не дефект TASK-008. |
| Диагностика в горячем пути | `SearchOrchestrator.merge` (129,138,141), `activeInline` (116–119), `sequential` (159,169,172,177), `SocSearchOrchestrator` (32,40,42,45), `JointSearchOrchestrator` (49,59,69,78,87,89,91) | **F-19.** `timed(stage, Supplier)` создаёт лямбду/Supplier на каждый корень/пару даже при выключенной диагностике. Влияние на задержку/аллокации отдельно не измерено: все три режима включают эти вызовы. Гипотеза, требуется измерение (кандидат C-08). |
| Пул потоков на запрос | `SearchOrchestrator.active` ([SearchOrchestrator.java:72](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L72)) | **F-20.** `Executors.newVirtualThreadPerTaskExecutor()` создаётся на каждый запрос; пул не переиспользуется между запросами. Входит в измеренный эффект `ACTIVE` vs `ACTIVE_INLINE` (архив TASK-008). Отдельного вклада нет; кандидат C-09 (требует протокола TASK-008). |
| Модели и контракты | `Candidate`, `SocResult`, `RouteCandidate`; фабрики и ключи | **F-21.** Три модели — разные принятые публичные контракты TASK-002/003/004, не дублирование. Дублируются только тривиальные `min/max` (7 копий: `Candidate`, `RailUnit`, `DropOffUnit`, `RentUnit`, `RoadUnit`, `RouteCandidate`, `SocResult`) и MD5-утилита размещена в `Candidate`. Подтверждено. Кандидат C-05 (мелкий). |
| Предикаты и преобразования | `Rate`, `RateSet`, `RateCsvLoader`, `RouteCandidate` | **F-22.** Предикаты SQL-путей сосредоточены в PU, преобразования мест — в `RouteCandidate`/`Candidate`; дублирования бизнес-логики между ветвями, кроме F-14/F-15, не найдено. Различие Rail/Road по месту 58 и NAK обосновано разными SQL-предикатами (BR-02/BR-04, ALT-02). Подтверждено. |
| Тестовые компараторы | `Task007ReferenceComparisonTest.differences/compareFields/byKey` (371–444) и `Task008Equivalence` ([Task008Equivalence.java:23–161](../../src/test/java/com/sba/routeengine/search/Task008Equivalence.java#L23)) | **F-23.** `Task008Equivalence` почти дословно повторяет сравнение TASK-007 (добавлены `counterDifferences` и `requireSame`). Подтверждено. Кандидат C-03. |
| Структурная сверка TASK-006 | `Task006PublicRatesTest` и `Task008ReferenceStructure` ([Task008ReferenceStructure.java:36–120](../../src/test/java/com/sba/routeengine/search/Task008ReferenceStructure.java#L36)) | **F-24.** Две независимые реализации ожиданий и сравнения по сохранённым JSON/дереву (253 ключа, 735 деталей, проекции, `operationPlace`); `Task008ReferenceStructure` создана по замечанию ревью TASK-008 и не переиспользует `Task006PublicRatesTest`. Ожидания обеих строятся из JSON/дерева/CSV, а не из production-кода. Подтверждено. Кандидат C-04 (тестовый код, с оговоркой). |
| Намеренная независимость | `RateCsvLoader` vs `Task004Csv`; `verification.Comparator` vs RouteCandidate-компараторы | **F-25.** Разные контракты и намеренно независимые реализации (независимый CSV-парсер TASK-004; JSON-компаратор TASK-001). Не избыточность. Подтверждено. |
| Кэширование | `build.gradle` зависимости; поиск Caffeine | **F-26.** Зависимостей, кроме `spring-boot-starter-test` и `jackson-databind`, нет ([build.gradle:20–23](../../build.gradle#L20)); Caffeine и кэширование производных результатов не подключены. По `ARCHITECTURE.md` необходимость кэша не подтверждена; в TASK-008 не требовалось. Подтверждено. |

### 3.4. Воспроизводимость

| Область | Что проверено | Наблюдение / статус |
| --- | --- | --- |
| Сборка снимка | `RateCsvLoader`, `RateSet`, манифест `src/test/resources/task-004/sources.json` | **F-27.** Манифест фиксирует 8 CSV с SHA-256 и числом строк (489 605), запрос, момент построения, параметры, контролируемые значения. `RateCsvLoader` проверяет SHA-256, заголовок как контракт, обязательные/отсутствующие колонки через `MissingColumns`, сообщает файл/строку/поле. `RateSet` сортирует по id и отвергает дубликаты id. Подтверждено независимым прогоном (Task004ReferenceDatasetTest и др.). |
| Сравнение мультимножеств | `Task007ReferenceComparisonTest`, `Task008Equivalence`, `Task008ReferenceStructure`, `Task006PublicRatesTest` | **F-28.** Сравнение до фильтров по ключу, полям и кратности; 330/253/77, 735 деталей, 145/96, проекции, счётчики. Независимый прогон подтвердил значения (system-out, §1). Подтверждено. |
| Область эталона SQL | JSON `client_id=0` → 253, дерево 253 ключей по 1 строке, 735 деталей, 77 вне среза (включая индивидуальный ключ `4ba60002…`), дата запроса 2024-04-03 и момент построения 2024-04-05 разделены | **F-29.** Подтверждено тестами и отчётами TASK-006/007/008; отдельного расхождения не найдено. |
| Счётчики и диагностические этапы | `SearchCounters` (9 полей × 5 топологий), `SearchDiagnostics` (этапы Sea, Rail, Road, 952/519, Drop Off, Rent, Merge, `parallel.wall`) | **F-30.** Счётчики совпали с таблицей TASK-007 (system-out: 139/0/139, 121/0/121, 59/1/58, 10/2; `rootsPassed` 122/28/122; continuations 700806/139, 452256/121, 153522/59). В архиве 6 диагностических журналов (по одному на сценарий × режим), в измеряемых журналах этапов нет. Подтверждено. |
| Архив и артефакты | `summary.json`, `environment.json`, `run.json`, `diagnostics` | **F-31.** 45 журналов замеров (36 итоговых + 9 первичных), 6 диагностических, 6 smoke; `excluded=[]`, `problems=[]`; итоговые окна 30 с и 60 с (`joint-c1`); `minSamples=1000`; 15 с прогрев; одинаковые JVM-аргументы; `sourceTreeSha256` пересчитан и совпал (§1). Подтверждено. |
| Влияние на задержку/память | Замеры TASK-008 | **F-32.** Измерения относятся к одному снимку, запросу 2 → 72, оборудованию 8, машине i5-1135G7 (8 CPU), G1 1 ГиБ, без сброса страничного кэша. Ни одно из наблюдений F-07…F-09, F-17, F-19, F-20 не имеет отдельного измерения вклада; заявлять эффект на задержку/память по ним нельзя. Подтверждено как ограничение. |

## 4. Кандидаты на упрощение для TASK-010 (AC-004)

Каждое предложение содержит участок, причину, связанный контракт, инварианты, риск, минимальный регрессионный прогон и критерий результата. Приоритет — оценочная рекомендация Implementer; выбор среза делает владелец.

### C-01. Общий предикат M-01 корня (F-14)

- **Участок:** `SeaUnit.roots(int, SearchRequest, SearchParameters)` и `SingleRateUnit.roots(...)`.
- **Причина:** 5 из 6 предикатов дублированы; различие — только проверка `placeTo == request.placeTo` в `SingleRateUnit`.
- **Контракт:** TASK-002 M-01, TASK-004 ALT-01, BR-01.
- **Инварианты:** те же `rootsExamined/rootsPassed` (счётчики считают до и после всей цепочки, порядок предикатов на них не влияет); те же корни: 10/2 (952/519), 122 (215), 28 (995) по system-out; 330/253/735.
- **Риск:** низкий; изменение порядка фильтров не влияет на результат и счётчики, но затрагивает два PU и baseline-тесты `SeaUnitTest`, `SingleRateUnitTest`.
- **Минимальный регрессионный прогон:** `./gradlew --offline test --rerun-tasks` (228 тестов), отдельно `Task007ReferenceComparisonTest` (счётчики и 330/253/735), `Task008*Test`.
- **Критерий результата:** дублированный предикат отсутствует, все 228 тестов проходят, счётчики TASK-007 и состав 330/253/735 без изменений.

### C-02. Общий предикат стыка Rail/Road и удаление избыточной проверки (F-15)

- **Участок:** `RailUnit.connections(3-арг)`/`hasJoinDirectories`/`chartererMatches`/`nakClientMatches` и `RoadUnit.joins`/`hasDestinationDirectories`/`chartererMatches`/`nakClientMatches`; проверка `road.placeFrom() == sea.placeTo()` в `RoadUnit.joins`.
- **Причина:** `hasJoinDirectories` ≡ `hasDestinationDirectories`, `nakClientMatches` дословно идентичны, `chartererMatches` отличается только исключением места 58 (Rail), остальные предикаты совпадают; `placeFrom` уже гарантирован бакетом `withPlaceFrom(sea.placeTo())`.
- **Контракт:** TASK-002 M-01–M-04, TASK-004 ALT-02/03, BR-02/03/04/10.
- **Инварианты:** те же 330 кандидатов (139/121/58/10/2), Merge 139/0/139, 121/0/121, 59/1/58; счётчики `continuationsExamined/Passed` 700806/139, 452256/121, 153522/59; место 58 для 214 (исключение) и 1222 (без исключения); NAK-ветка.
- **Риск:** средний — место 58 и NAK легко перепутать между Rail и Road; затрагивает `RoadUnitTest`, `RailUnitTest`, `Task004ReferenceDatasetTest`, `Task007*`.
- **Минимальный регрессионный прогон:** полный 228 тестов + `Task007ReferenceComparisonTest`; при изменении пути поиска (порядок/число проверок) — сопоставимый протокол TASK-008 (см. §7 TASK-008 spec) для подтверждения отсутствия регрессии задержки.
- **Критерий результата:** дублированный стык отсутствует, 330/253/735 и счётчики TASK-007 совпадают, тесты места 58 и NAK проходят.

### C-03. Общий тестовый компаратор `RouteCandidate` (F-23)

- **Участок:** `Task007ReferenceComparisonTest.differences/compareFields/byKey` и `Task008Equivalence`.
- **Причина:** почти дословное дублирование (≈70 строк); `Task008Equivalence` добавляет сравнение счётчиков.
- **Контракт:** TASK-007 AC-002, TASK-008 AC-001.
- **Инварианты:** те же сообщения о различиях (`topology=… key=… field=… expected=… actual=…`), та же семантика кратности; тесты мутаций (`missing/repeated/field`) остаются.
- **Риск:** низкий/средний — baseline-тесты; требуется сохранить текстовые маркеры, на которые опираются `assertIssue`.
- **Минимальный регрессионный прогон:** `./gradlew --offline test --rerun-tasks` (228), отдельно `Task007*Test`, `Task008*Test`.
- **Критерий результата:** один компаратор, все тесты и сообщения сохранены.

### C-04. Общие ожидания структурной сверки TASK-006 (F-24)

- **Участок:** `Task006PublicRatesTest` (построение ожиданий из JSON/дерева) и `Task008ReferenceStructure` (481 строка).
- **Причина:** две реализации правил TASK-006 (253/735, проекции, `operationPlace`, типы операций, детали); расхождение реализаций может ослабить одну из проверок.
- **Контракт:** TASK-006 AC-001–004, TASK-008 AC-001 (P1 ревью 3).
- **Инварианты:** ожидания по-прежнему строятся из JSON/дерева/CSV, не из production-логики; сохраняются все виды различий (`repeated xN`, `operationPlace`, `jsonBasePlaceTo` и др.) и независимость от production-кода.
- **Риск:** средний — baseline-тесты TASK-006 (8) и TASK-008 (3); объединение не должно уменьшить набор проверяемых полей.
- **Минимальный регрессионный прогон:** полный 228 + `Task006PublicRatesTest`, `Task008ReferenceStructureTest`, `Task007ReferenceComparisonTest`.
- **Критерий результата:** одна реализация ожиданий, все проверки и мутационные тесты проходят.

### C-05. Вынести утилиты `normalized` и `keyOf/keyFor` из владельческих классов (F-04, F-21)

- **Участок:** `SeaUnit.normalized` ([SeaUnit.java:47–49](../../src/main/java/com/sba/routeengine/search/SeaUnit.java#L47)), `Candidate.keyOf/keyFor` ([Candidate.java:42–54](../../src/main/java/com/sba/routeengine/search/Candidate.java#L42)); при желании — общий `min/max`.
- **Причина:** утилитарные статические методы создают в графе зависимости PU от `SeaUnit` и моделей от `Candidate`, хотя данные и логика владельца не используются.
- **Контракт:** поведение не меняется (нормализация NULL → 0, MD5 ключа).
- **Инварианты:** те же значения нормализации и ключей (MD5); те же 330/253/735.
- **Риск:** низкий — механическая замена вызовов; тесты используют `SeaUnit.normalized`/`Candidate.keyFor` (нужно сохранить или обновить вызовы в тестах, baseline-тесты не ослабляются).
- **Минимальный регрессионный прогон:** полный 228.
- **Критерий результата:** в нормализованном графе нет рёбер PU → `SeaUnit` и `RouteCandidate`/`SocResult` → `Candidate` по утилитам; тесты проходят.

### C-06. Упрощение перегрузок `RailUnit` и trace-механизма счётчиков (F-16)

- **Участок:** `RailUnit.connections(3-арг)/joint/connections(4-арг)`, `SearchCounters.Stage.traceExamined/stopTrace/examined(Rate)/reconcile`, `Counter`.
- **Причина:** три точки входа и trace-механизм (~80 строк) нужны только для честного учёта при переопределении `RailUnit` в тестах TASK-007; в production-ветке trace не используется.
- **Контракт:** TASK-007 AC-004 (счётчики при переопределении), TASK-002/003/004.
- **Инварианты:** все 9 полей счётчиков по 5 топологиям, включая `continuationsExamined/Passed` при переопределении; 330/253/735.
- **Риск:** высокий — затрагивает принятый контракт счётчиков и тесты `Task007SequentialStrategyTest` (18), `SocSearchOrchestratorTest`; без явного решения владельца о счётчиках не рекомендуется.
- **Минимальный регрессионный прогон:** полный 228, отдельно `Task007*Test` (26), `Task008EquivalenceTest`.
- **Критерий результата:** сокращение кода без изменения счётчиков и результатов; либо решение владельца о пересмотре контракта счётчиков (тогда — новый SDD).

### C-07. Убрать повторную проверку `compatible` в пути Sea → Rail (F-17)

- **Участок:** `DropOffUnit.matching` и вызовы из `SearchOrchestrator` (`merge`, `activeInline`, `sequential`).
- **Причина:** `matching` повторно проверяет `compatible`, хотя в Sea → Rail список уже отфильтрован `compatibleWith`; в Sea → Road проверка нужна.
- **Контракт:** TASK-002 M-05, TASK-004 ALT-03, счётчики TASK-007 (повторный просмотр учитывается по контракту).
- **Инварианты:** результат и счётчики `operationsExamined/Passed` не меняются (проверка не влияет на счётчики); 330/253/735.
- **Риск:** низкий/средний — нужно не изменить счётчики и сохранить проверку для Road.
- **Минимальный регрессионный прогон:** полный 228 + `Task007ReferenceComparisonTest` (счётчики операций).
- **Критерий результата:** в Sea → Rail `compatible` не проверяется повторно, Road-путь сохраняет проверку, счётчики и результаты совпадают.

### C-08. Убрать создание Supplier в горячем пути при выключенной диагностике (F-19)

- **Участок:** `SearchDiagnostics.timed(stage, Supplier)` и вызовы в `SearchOrchestrator`, `SocSearchOrchestrator`, `JointSearchOrchestrator`.
- **Причина:** при выключенной диагностике каждый вызов всё равно создаёт лямбду/Supplier.
- **Контракт:** TASK-008 (диагностика opt-in, в сериях выключена), поведение поиска не меняется.
- **Инварианты:** результаты, счётчики, значения диагностических этапов при включённой диагностике.
- **Риск:** средний — изменение пути поиска; эффект на задержку **не измерен**, поэтому без протокола TASK-008 (сопоставимый прогон) предложение не подтверждено.
- **Минимальный регрессионный прогон:** полный 228 + `Task008DiagnosticsTest`; при заявке на ускорение — сопоставимый протокол TASK-008.
- **Критерий результата:** либо измеренное улучшение при неизменных результатах и диагностике, либо предложение отклоняется.

### C-09. Переиспользование executor между запросами `SearchOrchestrator` (F-20)

- **Участок:** `SearchOrchestrator.active`.
- **Причина:** `Executors.newVirtualThreadPerTaskExecutor()` создаётся на каждый запрос.
- **Контракт:** TASK-002 (параллельные ветви, передача ошибок), TASK-008 (замеры).
- **Инварианты:** те же результаты/счётчики, передача ошибок, закрытие ресурсов.
- **Риск:** средний/высокий — жизненный цикл executor, поведение при ошибках; выигрыш не измерен (разница ACTIVE и ACTIVE_INLINE в архиве в пределах разброса, см. TASK-008 review).
- **Минимальный регрессионный прогон:** полный 228 + `SearchOrchestratorTest`, `Task008ActiveInlineTest`; при заявке на ускорение — протокол TASK-008.
- **Критерий результата:** измеренное улучшение без изменения поведения; иначе отклоняется.

### C-10. Индексы `RateSet` по роли владельца (F-08, F-09)

- **Участок:** `RateSet.of/index`, места создания наборов в композиции снимка (benchmark и тесты).
- **Причина:** всегда строятся оба индекса; в рабочем снимке benchmark 12 из 19 индексных структур не читаются; объединённый `RateSet` 952/519 дублирует списки/индексы `direct` и `endtoend`.
- **Контракт:** неизменность состава снимка, результатов 330/253/735 и счётчиков; фаза загрузки входит в измерения TASK-008.
- **Инварианты:** те же данные и результаты; те же 489 605 строк; счётчики запроса не меняются.
- **Риск:** средний — сигнатура `RateSet.of` используется в 40+ местах тестов; нужно сохранить поведение (можно добавить перегрузку/фабрику, не меняя существующую).
- **Минимальный регрессионный прогон:** полный 228; для заявления эффекта на загрузку/память — сопоставимый протокол TASK-008 (загрузка, heap, серия задержки).
- **Критерий результата:** неиспользуемые индексы не строятся; измеренное сокращение времени загрузки/памяти при неизменных результатах и задержке запроса.

### Исключённые или неподтверждённые гипотезы

| Гипотеза | Причина исключения / статус |
| --- | --- |
| Статические циклы между PU или оркестраторами | Не подтверждено: SCC размера > 1 на уровне классов нет (F-03). |
| Дублирование бизнес-логики между `Candidate`, `SocResult`, `RouteCandidate` | Не подтверждено: разные принятые контракты TASK-002/003/004 (F-21). |
| `RateCsvLoader` дублирует `Task004Csv` | Намеренно независимая реализация для проверки (F-25). |
| `JointSearchOrchestrator` не применяет `SEQUENTIAL` к SOC/Road/952/519 | Соответствует TASK-007 (F-05). |
| `DropOffUnit.matching` повторно проверяет `compatible` | Подтверждено как избыточная работа в Sea → Rail, но результат и счётчики не меняются; в Road-пути проверка необходима; вынесено в C-07 с низким приоритетом. |
| Диагностика включена в сериях задержки | Не подтверждено: в измеряемых `run.json` этапов нет; диагностика — отдельные процессы (F-18, F-30). |
| Накладные расходы диагностики в hot path | Не измерено; гипотеза C-08. |
| Создание executor на запрос — узкое место | Не измерено; разница ACTIVE/ACTIVE_INLINE в архиве в пределах разброса; гипотеза C-09. |
| Кэширование производных результатов (Caffeine) | Не подключено и не требовалось; необходимость не подтверждена (F-26). |

## 5. Команды, exit codes и журналы (AC-005)

Все команды выполнены из корня проекта с `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` и `PATH="$JAVA_HOME/bin:$PATH"`. Примечание: `rg` в окружении отсутствует, поэтому `rg --files` заменён на `find`, а `rg -F` — на `grep -F`.

| Команда | Exit | Фактический результат |
| --- | ---: | --- |
| `python3 scripts/workflow.py check TASK-009` | 0 | `APPROVED` |
| `python3 "$HOME/.workflow/workflow.py" check TASK-009` | 0 | `APPROVED` |
| `python3 "$HOME/.workflow/workflow.py" check TASK-008` | 0 | `ACCEPTED` |
| `python3 "$HOME/.workflow/workflow.py" submit TASK-009` | 1 | `Commit or resolve working tree changes first`: рабочие изменения (`M specs/TASK-009/status.json` от `approve`, `?? specs/TASK-009/implementation.md`) не закоммичены. Статус остался `APPROVED`; коммит выполняет человек (Implementer не изменяет историю/индекс Git) |
| `javac -version`; `jdeps --version` | 0 / 0 | `javac 21.0.5`; `21.0.5` |
| `git rev-parse HEAD`; `git rev-parse 920200b…`; `git rev-parse 920200b…:src/main/java`; `git rev-parse 920200b…:src` | 0 | `30d9bcef…`; `920200b…`; `119b871b…`; `607319289a…` |
| `git merge-base --is-ancestor 920200b… HEAD` | 0 | кандидат — предок HEAD |
| `git diff --stat 920200b… HEAD -- src build.gradle settings.gradle` | 0 | пусто (рабочий код идентичен кандидату) |
| `git status --porcelain` | 0 | только ` M specs/TASK-009/status.json` (изменён workflow) |
| `git diff --name-status 30d9bcef… 920200b…` | 0 | `M specs/TASK-008/review.md`, `M specs/TASK-008/status.json`, `D specs/TASK-009/{plan,spec,status,tasks}.md` (base TASK-009 — коммит после принятия TASK-008; код в диапазон не входит) |
| `git diff --check`; `git diff --check 30d9bcef… 920200b…` | 0 / 0 | пробельных ошибок нет |
| `git archive 920200b… -- src/main/java \| tar -x -C /tmp/sba-task009.yHXzPw` | 0 | 26 файлов |
| `find … -name '*.java' -print0 \| xargs -0 javac --release 21 -d …/classes` | 0 | классы собраны (26 файлов + вложенные) |
| `jdeps -verbose:class -filter:none …/classes > …/jdeps.txt` | 0 | 596 строк, SHA-256 `cbe4a513…` |
| `awk … project-edges.txt` | 0 | 125 рёбер, SHA-256 `2579b1fe…` |
| `grep -F 'com.sba.routeengine.search.RoadUnit -> com.sba.routeengine.search.DropOffUnit' project-edges.txt` | 0 | контрольная связь найдена |
| Повторная сборка в `/tmp/sba-task009.repro.rqH4CT` + `diff -u` графов | 0 / 0 | `project-edges.txt` и `jdeps.txt` идентичны |
| Tarjan по графам (Python) | 0 | SCC > 1: нет; сырой граф — только вложенные классы |
| `sha256sum /tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` | 0 | `edb70e49…` (совпал с review.md) |
| Пересчёт `sourceTreeSha256` по 39 файлам кандидата (Python) | 0 | `095a0a1b…` совпал с архивом; 0 расхождений по файлам |
| Инвентаризация архива (Python: summary/attempts/diagnostics/smoke) | 0 | 45/6/6 журналов; `excluded=[]`, `problems=[]` |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 53s`; 31 набор, 228 тестов, 0 отказов/ошибок/пропусков |
| Разбор JUnit XML и system-out (`Task006PublicRatesTest`, `Task007ReferenceComparisonTest`) | 0 | 253/735/330/77/107/96/38/10/2, проекции, счётчики TASK-007 |
| `grep`/`sed` по исходникам кандидата (места находок F-01…F-32) | 0 | подтверждение мест и строк |

**Расположение журналов и артефактов:**

- `/tmp/sba-task009.yHXzPw/jdeps.txt` — сырой вывод `jdeps` (SHA-256 `cbe4a5135f149cd10ef9add5def75eae4c26c95463aae59ef8f6b780a769e37d`).
- `/tmp/sba-task009.yHXzPw/project-edges.txt` — внутрипроектные рёбра (SHA-256 `2579b1fe1bd9260917414d42bf16f5c018a7d1748c2ff41b313a1aeb53791ace`).
- `/tmp/sba-task009.yHXzPw/project-edges-normalized.txt` — нормализованный граф уровня классов, **хеш нормализованного графа** (SHA-256 `d0b6cc35ac4ff67204fcfd83684a306cbfc2938487e890b83dc84b8dc5ec4a7a`, 91 ребро).
- `/tmp/sba-task009.yHXzPw/classes` и `/tmp/sba-task009.yHXzPw/src` — скомпилированные классы и извлечённые исходники кандидата.
- `/tmp/sba-task009.repro.rqH4CT` — повторная независимая сборка графа.
- Архив TASK-008: `/tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` (SHA-256 `edb70e49…`).

Во время аудита изменены только `specs/TASK-009/implementation.md` и артефакты в `/tmp/sba-task009.*` (плюс игнорируемые Git каталоги `build/` и `.gradle/` после тестового прогона). `specs/TASK-009/status.json` изменён workflow, не Implementer.

## 6. Результаты по критериям приёмки

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | Выполнено | `APPROVED`/`ACCEPTED`; кандидат `920200b…`; дерево `119b871b…`; `sourceTreeSha256` `095a0a1b…` пересчитан и совпал; архив `edb70e49…`; 228 тестов (независимый прогон, JUnit XML); 36 итоговых запусков (45 журналов − 9 первичных); область измерений (2 → 72, unit 8, снимок 8 CSV, i5-1135G7, 8 CPU, G1 1 ГиБ); 253 общих маршрута в потоке 330 (system-out Task006/Task007). |
| AC-002 | Выполнено | `javac`/`jdeps` повторены дважды, граф совпал побайтно; нормализованный граф и его хеш `d0b6cc35…`; контрольная связь `RoadUnit` → `DropOffUnit` найдена и подтверждена в исходнике ([RoadUnit.java:45–46](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L45)); циклы перепроверены (SCC > 1 нет); переходы между владельцами разобраны по классам (§2). |
| AC-003 | Выполнено | Матрица по всем четырём областям спецификации (§3.1–3.4); для каждой находки F-01…F-32 указаны код, контракт, влияние, статус и способ перепроверки; области без находок (совместный доступ, граница эталонов, кэширование) содержат перечень проверенных входов и связей. |
| AC-004 | Выполнено | Кандидаты C-01…C-10 с участком, причиной, контрактом, инвариантами, риском, минимальным регрессионным прогоном и критерием; для предложений с заявкой на ускорение указана необходимость протокола TASK-008; исключённые/неподтверждённые гипотезы перечислены отдельно (§4). |
| AC-005 | Выполнено | Команды, exit codes, рабочая ревизия и `git diff --name-status base candidate` зафиксированы (§5); хеш нормализованного графа и расположение журналов указаны; изменены только разрешённые документы задачи и `/tmp/sba-task009.*`. |

## 7. Отклонения от плана

1. `rg` недоступен в окружении: `rg --files` заменён на `find … -name '*.java'`, `rg -F` — на `grep -F`. На результат не влияет.
2. Дополнительно к плану выполнен `./gradlew --offline test --rerun-tasks` для независимого подтверждения 228 тестов (AC-001) и создан нормализованный граф `project-edges-normalized.txt` (AC-002, AC-005). Артефакты сборки — в игнорируемых `build/` и `.gradle/`.
3. Дополнительно выполнен независимый пересчёт `sourceTreeSha256` архива по Git-объектам кандидата (привязка архива к ревизии).
4. Длительный benchmark TASK-008 не перезапускался: по плану сверка принятых измерений выполняется по архиву. Значения задержки/памяти не пересчитывались.
5. `git diff --name-status 30d9bcef… 920200b…` показывает удаление `specs/TASK-009/*`, потому что base TASK-009 — коммит после принятия TASK-008; поставка кода TASK-008 в этот диапазон не входит, а `git diff --stat 920200b HEAD -- src build.gradle` пуст.

## 8. Известные ограничения

- Аудит статический, офлайн, на одном кандидате; поведение под нагрузкой и рефлексия не проверялись. Внешний JVM Deslop не применялся (отсутствует в утверждённом `tools.lock.json`).
- Влияние находок F-07, F-08, F-09, F-17, F-19, F-20 на задержку или память отдельно не измерено; допустимы только утверждения о наблюдаемой работе кода и о том, что соответствующие структуры входят в измеренную фазу загрузки/запросы TASK-008. Для любых заявок на ускорение нужен сопоставимый протокол TASK-008.
- `sourceTreeSha256` архива покрывает 39 файлов и не включает `Task004Csv`, `verification.JsonUtil`, `SearchFixture` и Jackson; полная идентификация достигается связкой `gitHead` + `gitDiffSha256` + `workingTreeDirty` (в архиве единственный изменённый файл — `specs/TASK-008/status.json`). Воспроизвести `gitDiffSha256=bf18b667…` без сохранённого dirty-содержимого нельзя; на код это не влияет.
- `SearchDiagnostics` корректен только для одного диагностируемого запроса на процесс; для многопоточного runtime (TASK-011) это ограничение.
- Границы владения 259, 996, 519 и размещение 952 остаются открытыми по `ARCHITECTURE.md`; аудит их не решает.

## 9. Нерешённые вопросы и CR

- Противоречий между утверждёнными документами не выявлено; `change-request.md` не создавался.
- Передача на ревью (`submit TASK-009`) требует чистого рабочего дерева и фиксирует `candidate = HEAD`, поэтому сначала человек коммитит `specs/TASK-009/status.json` и `specs/TASK-009/implementation.md`, затем выполняет `tk-submit TASK-009` (или `python3 "$HOME/.workflow/workflow.py" submit TASK-009`).
- Открытые вопросы для владельца: выбор среза TASK-010 из C-01…C-10 (рекомендуемый первый набор — C-01, C-02, C-05, C-03 без изменения контрактов; C-06 — только при пересмотре контракта счётчиков; C-08/C-09/C-10 — при отдельном согласовании измерений); размещение каталога Drop Off и владельца 259/996/519/952 для TASK-011.

**Итог:** `COMPLETED` — аудит выполнен, отчёт и доказательства подготовлены для независимого ревью.
