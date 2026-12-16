# Отчёт аудита TASK-009 — JVM Deslop и архитектурный аудит

Офлайн-аудит принятого одно-JVM среза на кандидате TASK-008 `920200b90863a3206ab1155377f3ab1fc71db90a`. Изменения рабочего кода, тестов, сборки, эталонов и контрактов не выполнялись. Отчёт содержит доказанные наблюдения, кандидатов на упрощение для решения по TASK-010 и ограничения проверки. Доработка попытки 1 исправила формулировки F-08, F-17, F-19, F-20, F-22 и предложений C-07, C-09, C-10. Доработка попытки 2 уточняет F-17/C-07 для переопределяемого каталога Drop Off, приводит C-08 к F-19 и фиксирует решение владельца по архиву; код не менялся.

| Поле | Значение |
| --- | --- |
| Task ID | TASK-009 |
| Статус workflow | `REWORK_REQUIRED` (подтверждено `workflow.py check TASK-009`; вердикт ревью попытки 2 — `REWORK_REQUIRED`) |
| TASK-008 | `ACCEPTED` (подтверждено `workflow.py check TASK-008`) |
| Base (status.json) | `30d9bcef27d53ceef48c0d89c647f49bef87972f` |
| Зарегистрированный кандидат TASK-009 (ревью) | `8af42f7b93360b3a2f414e5d7d5b4f759b9cf957` («TASK-009 Rework»); предыдущая попытка — `3be349a3576c41fbe9c614d596aa40c022192eaa` |
| Рабочая ревизия доработки (HEAD) | `8af42f7b93360b3a2f414e5d7d5b4f759b9cf957`; рабочее дерево на входе доработки: `M specs/TASK-009/change-request.md` (решение владельца), `M specs/TASK-009/review.md` (Reviewer, попытка 2), `M specs/TASK-009/status.json` (workflow); `implementation.md` не изменялся, исходники не изменялись |
| Кандидат аудита | `920200b90863a3206ab1155377f3ab1fc71db90a` («TASK-008 Reworked 2», предок base TASK-009) |
| Дерево `src/main/java` кандидата | `119b871b78cca0c0324ff99d5b09b4b6496f98aa` |
| Дерево `src` кандидата / зарегистрированного кандидата / HEAD | `607319289a9a5951afa1a7a35b8276a030486fcb` / совпадает / совпадает |
| Хеш исходников архива TASK-008 (`sourceTreeSha256`, 39 файлов) | `095a0a1bc804c1ba4d535f77edd86d634bdc502a2cc2810e00f82344370a6c87` (независимо пересчитан по Git) |
| Архив TASK-008 (путь из принятого ревью) | `/tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` — на момент доработки отсутствует; требование наличия архива снято решением владельца от 16.12.2026, CR-1 закрыт |
| SHA-256 архива TASK-008 (по `review.md`) | `edb70e4925f5ea9057a6fd2648cd6b06e98992655a66a5bb0dc1ecf4ec4adc57` — файл не проверялся; основание — опубликованное ревью TASK-008 |
| JDK | Corretto `/home/maxim/.jdks/corretto-21.0.5`, `javac 21.0.5`, `jdeps 21.0.5` |
| Каталог артефактов доработки | `/tmp/sba-task009.rework.vruEFY` (классы, `jdeps.txt`, графы, проба); повторная сборка — `/tmp/sba-task009.rework2.XjnS3r`; артефакты ревью попытки 1 — `/tmp/sba-task009.review.FhTvlO`; попытки 2 — `/tmp/sba-task009.review2.hc5yQq` |
| Итог | `COMPLETED`: замечания попытки 2 исправлены; CR-1 закрыт решением владельца |

## 0. Ответ на замечания ревью

### 0.1. Попытка 2

| № | Приоритет | Что сделано |
| --- | --- | --- |
| 1 | P2, AC-004, C-07 | F-17 и C-07 уточнены: пропуск повторного `compatible` допускается только при подтверждённой фильтрации базовым `compatibleWith`; при переопределении `compatibleWith`/`matching` или подклассе `DropOffUnit` сохраняется публичный путь с проверкой, результаты и исключения переопределений. Записан воспроизводимый сценарий TASK-010 (операции 300/301, базовый и переопределённый каталог) и критерий регрессии со счётчиками и мультимножествами. |
| 2 | Уточнение C-08 | Формулировка приведена к F-19: `javap` подтверждает `invokedynamic` и передачу `Supplier` в `timed`; фактические аллокации после JIT остаются гипотезой и требуют измерения. |

### 0.2. Попытка 1

| № | Приоритет | Что сделано |
| --- | --- | --- |
| 1 | P1, AC-001/AC-003 | Архив по записанному пути отсутствует; поиск по имени и по SHA-256 среди 384 архивов не нашёл копию. Точное восстановление по сумме невозможно. Открыт `change-request.md` (CR-1); позднее CR-1 закрыт решением владельца от 16.12.2026 (требование архива снято). |
| 2 | P1, AC-003/AC-004 | Формулировка F-17 исправлена: повторная проверка `compatible` избыточна только в общем `merge` режимов `ACTIVE`/`ACTIVE_INLINE`. `SEQUENTIAL` и Sea → Road передают нефильтрованный список, поэтому там проверка обязательна. C-07 ограничен активными режимами (в попытке 2 условие уточнено до подтверждённой фильтрации и сохранения переопределений, см. §0.1), сохраняет второй проход и единицу учёта просмотров; проба `[300]`/`[300, 301]` → `{300}` воспроизведена. |
| 3 | P2, AC-003/AC-004 | F-08, F-19, F-20 и C-09 приведены к §8: диапазоны `ACTIVE`/`ACTIVE_INLINE` расходятся в `joint-c1` (p95, throughput) и `joint-c4` (p95, p99, throughput); сравнение охватывает весь переход, вклад executor отдельно не измерен. Байткод подтверждает `Supplier`, аллокации после JIT остаются гипотезой; влияние удаления индексов на задержку запроса не проверено. |
| 4 | P2, AC-005 | §5 и §7 исправлены: поставка TASK-009 — `git diff --name-status 30d9bce 3be349a` (`A specs/TASK-009/implementation.md`, `M specs/TASK-009/status.json`); `30d9bce..920200b` — обратное сравнение с принятым TASK-008, а не поставка TASK-009. Указаны актуальные пути артефактов. |

## 1. Вход аудита и принятый baseline (AC-001)

Зафиксированы и сверены:

- `workflow.py check TASK-009` → `REWORK_REQUIRED` (exit 0); `workflow.py check TASK-008` → `ACCEPTED` (exit 0). `specs/TASK-009/status.json` переведён workflow (`attempt=2`, `candidate=8af42f7…`), `review.md` дополнен Reviewer (попытка 2), `change-request.md` содержит решение владельца; Implementer их не изменял. Исходники, тесты и сборка не менялись.
- Кандидат аудита `920200b…` — предок base `30d9bce…` и зарегистрированного кандидата `8af42f7…`; `git merge-base --is-ancestor 920200b HEAD` = 0, `git diff --exit-code 920200b 8af42f7 -- src build.gradle settings.gradle gradle gradlew gradlew.bat reference` = 0, `git diff --stat 30d9bce 8af42f7 -- src` пуст. Аудит выполнен на исходниках, извлечённых `git archive 920200b -- src/main/java`.
- `git rev-parse 920200b:src/main/java` = `119b871b…`; `920200b:src` = `607319289a…` = `8af42f7:src` = `HEAD:src`.
- Архив TASK-008: при первой попытке SHA-256 `edb70e49…` совпал с `specs/TASK-008/review.md`; архив содержал 45 журналов замеров (36 итоговых: 4 группы × 9 запусков; 9 первичных `joint-c1`), 6 диагностических журналов и 6 `smoke`. На момент попытки 2 по записанному пути `/tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` файла нет; поиск по имени и по SHA-256 среди 384 доступных архивов копию не нашёл. Владелец 16.12.2026 снял требование наличия и проверки ZIP: CR-1 закрыт, основанием служат опубликованное принятое ревью TASK-008 и Git-доказательства. Поэтому сумма ZIP и состав сырых журналов не перепроверены; 36 итоговых запусков и область измерений остаются по опубликованному принятому ревью.
- `sourceTreeSha256` независимо пересчитан по Git-объектам кандидата: 39 файлов (`build.gradle`, 26 файлов `src/main/java/com/sba/routeengine/search`, 12 файлов `Task008*.java`), пофайловые хеши соответствуют перечню принятого ревью, итог `095a0a1b…`. Это доказательство не требует ZIP; сами `full/environment.json` и сырые журналы недоступны, их проверка снята решением владельца.
- Манифест `sources.json` (проверен в репозитории): 8 CSV / 489 605 строк, 11 SHA-256 (8 входов, запрос, дерево, JSON), запрос 2 → 72, оборудование 8, `placeFromExtId` не задан, момент построения `2024-04-05T00:00:00+03:00`, тип Drop Off 259, подстановка агента 8332, пустой NAK, `clientId=0`, `isAgent=false`, `conditionId=0`, `ReferenceDirectories.assumeComplete()`. Параметры профиля и машина — по опубликованному принятому ревью TASK-008: i5-1135G7, 8 видимых CPU, Corretto 21.0.5, `-XX:+UseG1GC -Xms1g -Xmx1g`, страничный кэш ОС не сбрасывался; `full`: прогрев 15 с, окно 30 с (для `joint-c1` — 60 с с сохранением первичной серии), `minSamples=1000`, 3 повтора, конкурентность 1 и 4.
- JUnit: `./gradlew --offline test --rerun-tasks` — exit 0, `BUILD SUCCESSFUL in 57s`; по JUnit XML 31 набор, **228 тестов**, 0 отказов, 0 ошибок, 0 пропусков. Прогон выполнен на коде `8af42f7`, побайтно совпадающем с baseline по `src`.
- SQL-срез подтверждён свежим прогоном целевых тестов: `Task006PublicRatesTest` — JSON 254 объекта / 738 деталей, публичных **253 / 735**, исключён ключ `4ba60002d85ccb7d3c63a3ad7ad51ac2`; полный поток **330** кандидатов, из них 253 общих и **77** вне среза; `Task007ReferenceComparisonTest` — 330 кандидатов в обоих режимах, разбиение 139/121/58/10/2, публичное 107/96/38/10/2, 735 деталей, 145 привязок Drop Off и 96 Rent, проекция JSON `{59=17, 65=21, 72=215}`.
- Первоначальный аудит (до очистки `/tmp`) зафиксировал в архиве `attempts=5`, `configurations=4`, `excluded=[]`, `problems=[]`; в попытке 2 это не перепроверено из-за отсутствия архива; проверка снята решением владельца.

## 2. Статический граф и роли (AC-002)

Метод: `javac --release 21` по 26 файлам `src/main/java` кандидата в `/tmp/sba-task009.rework.vruEFY/classes`, затем `jdeps -verbose:class -filter:none`. Из журнала `jdeps` выделены внутрипроектные рёбра уровня классов и отдельно нормализованные (вложенные классы свёрнуты во внешние, self-рёбра удалены).

| Артефакт | Размер | SHA-256 |
| --- | ---: | --- |
| `/tmp/sba-task009.rework.vruEFY/jdeps.txt` | 596 строк | `cbe4a5135f149cd10ef9add5def75eae4c26c95463aae59ef8f6b780a769e37d` |
| `/tmp/sba-task009.rework.vruEFY/project-edges.txt` (рёбра по формуле плана) | 125 рёбер | `2579b1fe1bd9260917414d42bf16f5c018a7d1748c2ff41b313a1aeb53791ace` |
| `/tmp/sba-task009.rework.vruEFY/project-edges-normalized.txt` (уровень классов) | 91 ребро | `d0b6cc35ac4ff67204fcfd83684a306cbfc2938487e890b83dc84b8dc5ec4a7a` |

Воспроизводимость: сборка и `jdeps` повторены в отдельном каталоге `/tmp/sba-task009.rework2.XjnS3r` (exit 0/0); `jdeps.txt` совпал побайтно (`cbe4a513…`), `project-edges.txt` совпал (`2579b1fe…`), `diff -u` пуст. Дополнительно `diff -u` с `jdeps.txt` независимого ревью `/tmp/sba-task009.review.FhTvlO` пуст.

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
| Индексы `RateSet` | `RateSet.of/index` ([RateSet.java:24–28,53–62](../../src/main/java/com/sba/routeengine/search/RateSet.java#L24)); фактические вызовы `withPlaceFrom/withPlaceTo` в рабочем снимке benchmark ([Task008Benchmark.java:1591–1615](../../src/test/java/com/sba/routeengine/search/Task008Benchmark.java#L1591)) | **F-08.** `RateSet` всегда строит оба индекса (`byPlaceFrom`, `byPlaceTo`) независимо от роли набора. В рабочем снимке benchmark построено 18 индексов `RateSet` (8 наборов × 2 + 2 у объединённого 952/519) и один `RentUnit.byDirection`; реально читаются 7: `byPlaceFrom` для `sea`, `socsea`, `rail`, `car`, объединённого 952/519; `byPlaceTo` для `dropoff`; `RentUnit.byDirection`. Не читаются 12: оба индекса `direct` и `endtoend` (используется только `.rates()`), `byPlaceTo` для `sea`/`socsea`/`rail`/`car`/объединённого 952/519, оба индекса `rent` (`RentUnit` строит свой `byDirection`), `byPlaceFrom` для `dropoff`. Подтверждено (код + места вызовов). Влияние — время и память фазы загрузки (измерено: 2,55–3,37 с, +157,53–157,92 МБ heap на весь снимок); в запросе benchmark эти 12 структур не читаются. Влияние их удаления на задержку запроса отдельно не измерено и остаётся предметом проверки (C-10); отдельного измерения их доли в heap также нет. |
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
| Drop Off операции | `DropOffUnit.compatibleWith` (44–51), `matching` (58–83), `compatible` (85–91); публичный конструктор `SearchOrchestrator` (32) | **F-17.** В базовом `DropOffUnit` повторная проверка `compatible` избыточна в общем `merge` режимов `ACTIVE` и `ACTIVE_INLINE`: там `matching` получает список после базового `compatibleWith` ([SearchOrchestrator.java:129–142](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L129), [DropOffUnit.java:67](../../src/main/java/com/sba/routeengine/search/DropOffUnit.java#L67)). `SEQUENTIAL` передаёт список из `atDestination` (фильтр только по месту и типу операции, [SearchOrchestrator.java:172–178](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L172)), а Sea → Road — `operationsAt` без фильтра совместимости ([RoadUnit.java:45–46](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L45)); в этих путях проверка `compatible` необходима. Однако `SearchOrchestrator` принимает `DropOffUnit` через публичный конструктор ([SearchOrchestrator.java:32](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L32)), а `compatibleWith` и `matching` переопределяемы. Проба Reviewer ([dropoff-recheck.log](/tmp/sba-task009.review2.hc5yQq/dropoff-recheck.log)) с операциями 300/301 (одинаковые место стыка и период, разные исходные стороны): базовый каталог даёт вход `matching` `[300]` в `ACTIVE`/`ACTIVE_INLINE` и `[300, 301]` в `SEQUENTIAL`, результат всех режимов `{300}`; подкласс, чей `compatibleWith` возвращает обе операции, даёт вход `[300, 301]` во всех режимах, унаследованный `matching` возвращает `{300}`. Пропуск `compatible` только по режиму принял бы 301 в активных режимах для такого подкласса. Условие оптимизации — подтверждённая фильтрация базовым `compatibleWith`; иначе проверка сохраняется. Кандидат C-07 (средний/высокий при переопределениях). |
| Диагностика | `SearchDiagnostics` ([SearchDiagnostics.java:18–27,33–51,79–94](../../src/main/java/com/sba/routeengine/search/SearchDiagnostics.java#L18)); вызовы `timed` в горячем пути | **F-18.** `Collector current` — process-wide `volatile`, `use()` без синхронизации: корректно только для одного активного диагностируемого запроса в процессе. В сериях latency/throughput диагностика выключена (в измеряемых `run.json` нет этапов, `Task008Benchmark` строка 52), в диагностических процессах — по одному запросу (6 журналов). Подтверждено (код + журналы). Ограничение для TASK-011, не дефект TASK-008. |
| Диагностика в горячем пути | `SearchOrchestrator.merge` (129,138,141), `activeInline` (116–119), `sequential` (159,169,172,177), `SocSearchOrchestrator` (32,40,42,45), `JointSearchOrchestrator` (49,59,69,78,87,89,91) | **F-19.** `timed(stage, Supplier)` получает `Supplier` на каждый корень/пару даже при выключенной диагностике. `javap -c -p` подтверждает `invokedynamic`/`invokestatic SearchDiagnostics.timed` в горячем пути. Создаётся ли отдельная аллокация после JIT, не доказано; влияние на задержку/аллокации отдельно не измерено, все три режима включают эти вызовы. Гипотеза, требуется измерение (кандидат C-08). |
| Пул потоков на запрос | `SearchOrchestrator.active` ([SearchOrchestrator.java:72](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L72)) | **F-20.** `Executors.newVirtualThreadPerTaskExecutor()` создаётся на каждый запрос; пул не переиспользуется между запросами. Разница `ACTIVE` и `ACTIVE_INLINE` в архиве TASK-008 охватывает весь переход между способами запуска ветвей, а не только жизненный цикл executor; отдельного вклада нет. Кандидат C-09 (требует протокола TASK-008). |
| Модели и контракты | `Candidate`, `SocResult`, `RouteCandidate`; фабрики и ключи | **F-21.** Три модели — разные принятые публичные контракты TASK-002/003/004, не дублирование. Дублируются только тривиальные `min/max` (7 копий: `Candidate`, `RailUnit`, `DropOffUnit`, `RentUnit`, `RoadUnit`, `RouteCandidate`, `SocResult`) и MD5-утилита размещена в `Candidate`. Подтверждено. Кандидат C-05 (мелкий). |
| Предикаты и преобразования | `Rate`, `RateSet`, `RateCsvLoader`, `RouteCandidate` | **F-22.** Предикаты SQL-путей сосредоточены в PU, преобразования мест — в `RouteCandidate`/`Candidate`; дублирования бизнес-логики между ветвями, кроме F-14/F-15, не найдено. Правило NAK совпадает в Rail и Road, как требует ALT-02/BR-04. Различие Rail/Road относится к сравнению фрахтователя: исключение места 58 есть только в Rail ([RailUnit.java:16,120–128](../../src/main/java/com/sba/routeengine/search/RailUnit.java#L16), [RoadUnit.java:83–88](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L83)) и обосновано разными SQL-предикатами (BR-02, ALT-02). Подтверждено. |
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
| Архив и артефакты | `summary.json`, `environment.json`, `run.json`, `diagnostics` | **F-31.** По записи первоначального аудита: 45 журналов замеров (36 итоговых + 9 первичных), 6 диагностических, 6 smoke; `excluded=[]`, `problems=[]`; итоговые окна 30 с и 60 с (`joint-c1`); `minSamples=1000`; 15 с прогрев; одинаковые JVM-аргументы. `sourceTreeSha256` пересчитан по Git и совпал (§1). Повторная инвентаризация архива в доработке невозможна (CR-1). |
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
- **Критерий результата:** в нормализованном графе нет рёбер PU → `SeaUnit` и `RouteCandidate`/`SocResult` → `Candidate` по утилитам; тесты проходят. Эффект оценивается фактическим сокращением кода и связей, а не задержкой.

### C-06. Упрощение перегрузок `RailUnit` и trace-механизма счётчиков (F-16)

- **Участок:** `RailUnit.connections(3-арг)/joint/connections(4-арг)`, `SearchCounters.Stage.traceExamined/stopTrace/examined(Rate)/reconcile`, `Counter`.
- **Причина:** три точки входа и trace-механизм (~80 строк) нужны только для честного учёта при переопределении `RailUnit` в тестах TASK-007; в production-ветке trace не используется.
- **Контракт:** TASK-007 AC-004 (счётчики при переопределении), TASK-002/003/004.
- **Инварианты:** все 9 полей счётчиков по 5 топологиям, включая `continuationsExamined/Passed` при переопределении; 330/253/735.
- **Риск:** высокий — затрагивает принятый контракт счётчиков и тесты `Task007SequentialStrategyTest` (18), `SocSearchOrchestratorTest`; без явного решения владельца о счётчиках не рекомендуется.
- **Минимальный регрессионный прогон:** полный 228, отдельно `Task007*Test` (26), `Task008EquivalenceTest`.
- **Критерий результата:** сокращение кода без изменения счётчиков и результатов; либо решение владельца о пересмотре контракта счётчиков (тогда — новый SDD).

### C-07. Убрать повторную проверку `compatible` только при подтверждённой фильтрации (F-17)

- **Участок:** `SearchOrchestrator.merge` (общий для `ACTIVE` и `ACTIVE_INLINE`), `DropOffUnit.compatibleWith`/`matching` и их переопределения.
- **Причина:** в общем `merge` базовый `compatibleWith` уже отфильтровал список по исходным сторонам Sea, оборудованию и нормализованному alarm; `matching` повторно проверяет `compatible`. В `SEQUENTIAL` вход — `atDestination`, в Sea → Road — `operationsAt`; эти списки не фильтруются по совместимости, поэтому там проверка необходима.
- **Условие оптимизации:** пропускать повторный `compatible` можно только при подтверждении, что список получен из базового `compatibleWith` и отфильтрован по исходным сторонам Sea, оборудованию и нормализованному alarm. Предлагаемое условие для TASK-010: `SearchOrchestrator.merge` вызывает отдельную package-private точку входа (например, `matchingPrepared`) только при `dropOff.getClass() == DropOffUnit.class`; иначе вызывается публичный `matching` с проверкой `compatible`. Точная форма точки входа выбирается при реализации; подтверждение фильтрации должно быть явным, а не выводиться только из режима.
- **Сохранение публичных вызовов:** `compatibleWith` и `matching` остаются переопределяемыми; публичный `matching` сохраняет сигнатуру и вызывается для любого каталога, для которого фильтрация не подтверждена. Если каталог переопределяет `compatibleWith` или `matching` (или является подклассом `DropOffUnit`), вызывается переопределённый метод по обычному динамическому связыванию, его результат и исключение сохраняются; оптимизированный путь не подменяет переопределение. Для базового `DropOffUnit` `matching` сохраняет проход, единицу учёта повторного просмотра и значения `operationsExamined/Passed`.
- **Контракт:** TASK-002 M-05, TASK-004 ALT-03, контракт счётчиков TASK-007: повторный просмотр ставки в другом вызове этапа учитывается повторно.
- **Инварианты:** результат, ошибки и `operationsExamined/Passed` не меняются; второй проход `matching` сохраняется и учитывается по принятой единице; `SEQUENTIAL` и Sea → Road сохраняют проверку; 330/253/735 без изменений.
- **Воспроизводимый сценарий TASK-010:** одна пара Sea → Rail, операции 300 (совместима) и 301 (другие исходные стороны) с одинаковыми местом стыка и периодом. Базовый каталог: вход `matching` `[300]` в `ACTIVE`/`ACTIVE_INLINE` и `[300, 301]` в `SEQUENTIAL`, результат всех режимов `{300}`. Подкласс, чей `compatibleWith` возвращает обе операции: вход `[300, 301]` во всех режимах, унаследованный `matching` возвращает `{300}`. Отдельно проверить, что переопределённый `matching` вызывается и его исключение передаётся вызывающему коду.
- **Риск:** средний/высокий — переопределяемый каталог и счётчики; нельзя выводить безопасность оптимизации только из режима.
- **Минимальный регрессионный прогон:** полный 228 + `DropOffUnitTest`, `SearchOrchestratorTest`, `RoadUnitTest`, `Task007SequentialStrategyTest`, `Task007ReferenceComparisonTest`, `Task008EquivalenceTest`, `Task008ActiveInlineTest`; сравнить полные мультимножества 330 кандидатов, их состав и кратность, проекции и 735 деталей для 253 общих маршрутов; счётчики по каждому режиму с baseline; проверить передачу ошибок.
- **Критерий результата:** повторный `compatible` не выполняется только при подтверждённой фильтрации; при переопределении `compatibleWith`/`matching`, в `SEQUENTIAL` и Sea → Road проверка сохраняется; результаты, счётчики и ошибки совпадают.

### C-08. Убрать создание Supplier в горячем пути при выключенной диагностике (F-19)

- **Участок:** `SearchDiagnostics.timed(stage, Supplier)` и вызовы в `SearchOrchestrator`, `SocSearchOrchestrator`, `JointSearchOrchestrator`.
- **Причина:** при выключенной диагностике `timed(stage, Supplier)` всё равно получает `Supplier`; `javap` подтверждает `invokedynamic` и передачу `Supplier`. Создаёт ли JIT отдельную аллокацию, не доказано; это гипотеза, требующая измерения.
- **Контракт:** TASK-008 (диагностика opt-in, в сериях выключена), поведение поиска не меняется.
- **Инварианты:** результаты, счётчики, значения диагностических этапов при включённой диагностике.
- **Риск:** средний — изменение пути поиска; эффект на задержку/аллокации **не измерен**, поэтому без протокола TASK-008 (сопоставимый прогон) предложение не подтверждено.
- **Минимальный регрессионный прогон:** полный 228 + `Task008DiagnosticsTest`; при заявке на ускорение — сопоставимый протокол TASK-008.
- **Критерий результата:** либо измеренное улучшение при неизменных результатах и диагностике, либо предложение отклоняется.

### C-09. Переиспользование executor между запросами `SearchOrchestrator` (F-20)

- **Участок:** `SearchOrchestrator.active`.
- **Причина:** `Executors.newVirtualThreadPerTaskExecutor()` создаётся на каждый запрос.
- **Контракт:** TASK-002 (параллельные ветви, передача ошибок), TASK-008 (замеры).
- **Инварианты:** те же результаты/счётчики, передача ошибок, закрытие ресурсов.
- **Риск:** средний/высокий — жизненный цикл executor, поведение при ошибках. Выигрыш не измерен: диапазоны `ACTIVE` и `ACTIVE_INLINE` частично перекрываются, но p95 и throughput расходятся в `joint-c1`, а p95, p99 и throughput — в `joint-c4`. Разница охватывает весь переход между способами запуска ветвей; отдельного замера вклада executor нет.
- **Минимальный регрессионный прогон:** полный 228 + `SearchOrchestratorTest`, `Task008ActiveInlineTest`; при заявке на ускорение — протокол TASK-008.
- **Критерий результата:** измеренное улучшение без изменения поведения; иначе отклоняется.

### C-10. Индексы `RateSet` по роли владельца (F-08, F-09)

- **Участок:** `RateSet.of/index`, места создания наборов в композиции снимка (benchmark и тесты).
- **Причина:** всегда строятся оба индекса; в рабочем снимке benchmark 12 из 19 индексных структур не читаются; объединённый `RateSet` 952/519 дублирует списки/индексы `direct` и `endtoend`.
- **Контракт:** неизменность состава снимка, результатов 330/253/735 и счётчиков; фаза загрузки входит в измерения TASK-008.
- **Инварианты:** те же данные и результаты; те же 489 605 строк; счётчики запроса не меняются; сохраняется проверка уникальности ID между 952 и 519 и счётчики просмотров общего бакета.
- **Риск:** средний — сигнатура `RateSet.of` используется в 40+ местах тестов; нужно сохранить поведение (можно добавить перегрузку/фабрику, не меняя существующую).
- **Минимальный регрессионный прогон:** полный 228; для заявления эффекта на загрузку/память — сопоставимый протокол TASK-008 (загрузка, heap, серия задержки).
- **Критерий результата:** неиспользуемые индексы не строятся; измеренное сокращение времени загрузки/памяти при неизменных результатах; влияние на задержку запроса проверяется отдельно и не заявляется без измерения.

### Исключённые или неподтверждённые гипотезы

| Гипотеза | Причина исключения / статус |
| --- | --- |
| Статические циклы между PU или оркестраторами | Не подтверждено: SCC размера > 1 на уровне классов нет (F-03). |
| Дублирование бизнес-логики между `Candidate`, `SocResult`, `RouteCandidate` | Не подтверждено: разные принятые контракты TASK-002/003/004 (F-21). |
| `RateCsvLoader` дублирует `Task004Csv` | Намеренно независимая реализация для проверки (F-25). |
| `JointSearchOrchestrator` не применяет `SEQUENTIAL` к SOC/Road/952/519 | Соответствует TASK-007 (F-05). |
| `DropOffUnit.matching` повторно проверяет `compatible` | Подтверждено как избыточная работа только при подтверждённой фильтрации базовым `compatibleWith` в общем `merge`; в `SEQUENTIAL` и Road, а также при переопределениях `compatibleWith`/`matching` проверка необходима. Результат и счётчики не меняются; C-07 обусловлен подтверждённой фильтрацией. |
| Диагностика включена в сериях задержки | Не подтверждено: в измеряемых `run.json` этапов нет; диагностика — отдельные процессы (F-18, F-30). |
| Накладные расходы диагностики в hot path | Байткод подтверждает передачу `Supplier` в `timed`; аллокации после JIT не доказаны, влияние не измерено; гипотеза C-08. |
| Создание executor на запрос — узкое место | Не измерено. Диапазоны `ACTIVE`/`ACTIVE_INLINE` расходятся в `joint-c1` (p95, throughput) и `joint-c4` (p95, p99, throughput), но разница охватывает весь переход между способами запуска ветвей; вклад жизненного цикла executor отдельно не измерен; гипотеза C-09. |
| Кэширование производных результатов (Caffeine) | Не подключено и не требовалось; необходимость не подтверждена (F-26). |

## 5. Команды, exit codes и журналы (AC-005)

Все команды доработки попытки 2 выполнены из корня проекта с `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` и `PATH="$JAVA_HOME/bin:$PATH"`. `rg` в окружении отсутствует, поэтому `rg --files` заменён на `find`, `rg -F` — на `grep -F`. `specs/TASK-009/status.json` изменён workflow; `review.md` дополнен Reviewer; `change-request.md` содержит решение владельца; Implementer их не изменял.

| Команда | Exit | Фактический результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-009` | 0 | `REWORK_REQUIRED` |
| `python3 "$HOME/.workflow/workflow.py" check TASK-008` | 0 | `ACCEPTED` |
| `javac -version`; `jdeps --version` | 0 / 0 | `javac 21.0.5`; `21.0.5` |
| `git rev-parse HEAD`; `git rev-parse 30d9bce…`; `git rev-parse 920200b…`; `git rev-parse 8af42f7…` | 0 | `8af42f7…`; `30d9bce…`; `920200b…`; `8af42f7…` |
| `git rev-parse 920200b…:src/main/java`; `920200b:src`; `8af42f7:src`; `HEAD:src` | 0 | `119b871b…`; `607319289a…`; `607319289a…`; `607319289a…` |
| `git merge-base --is-ancestor 920200b… HEAD` | 0 | кандидат аудита — предок зарегистрированного кандидата |
| `git diff --exit-code 920200b… 8af42f7… -- src reference gradle gradlew gradlew.bat build.gradle settings.gradle ARCHITECTURE.md .ai/adr` | 0 | код, тесты, ресурсы, сборка и ADR совпадают с принятым baseline |
| `git diff --name-status 30d9bce… 8af42f7…` | 0 | `A specs/TASK-009/change-request.md`, `A specs/TASK-009/implementation.md`, `A specs/TASK-009/review.md`, `M specs/TASK-009/status.json` — фактическая поставка TASK-009 |
| `git diff --name-status 3be349a… 8af42f7…` | 0 | `A specs/TASK-009/change-request.md`, `M specs/TASK-009/implementation.md`, `A specs/TASK-009/review.md`, `M specs/TASK-009/status.json` — доработка попытки 2 |
| `git diff --name-status 30d9bce… 920200b…` | 0 | `M specs/TASK-008/review.md`, `M specs/TASK-008/status.json`, `D specs/TASK-009/{plan,spec,status,tasks}.md` — обратное сравнение с принятым TASK-008, не поставка TASK-009 |
| `git diff --check`; `git diff --check 30d9bce… 8af42f7…`; `git diff --check 3be349a… 8af42f7…` | 0 / 0 / 0 | пробельных ошибок нет |
| `git status --porcelain` | 0 | на входе попытки 2: ` M specs/TASK-009/change-request.md`, ` M specs/TASK-009/review.md`, ` M specs/TASK-009/status.json` |
| `ls -l /tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` | 1 | файл отсутствует; требование снято владельцем, CR-1 закрыт |
| `find /tmp /var/tmp /home/maxim -type f -name 'TASK-008-review3-evidence.zip'`; `find / -xdev -type f -name …` | 0 / 0 | совпадений нет |
| `find /home /tmp /var/tmp -type f \( -name '*.zip' -o -name '*.tar.gz' -o -name '*.tgz' \) -size +1M -print0 \| xargs -0 -n1 -P4 sha256sum \| grep edb70e49…` | grep 1 | `NO_MATCH_BY_SHA`; проверено 384 архива; требование снято владельцем |
| `git archive 920200b… -- src/main/java \| tar -x -C /tmp/sba-task009.rework.vruEFY` | 0 | 26 файлов |
| `find … -name '*.java' -print0 \| xargs -0 javac --release 21 -d …/classes` | 0 | классы собраны (26 файлов + вложенные) |
| `jdeps -verbose:class -filter:none …/classes > …/jdeps.txt` | 0 | 596 строк, SHA-256 `cbe4a513…` |
| `awk … project-edges.txt` | 0 | 125 рёбер, SHA-256 `2579b1fe…` |
| `grep -F 'com.sba.routeengine.search.RoadUnit -> com.sba.routeengine.search.DropOffUnit' project-edges.txt` | 0 | контрольная связь найдена |
| Нормализация вложенных классов (Python) + `sha256sum` | 0 | 91 ребро, SHA-256 `d0b6cc35…` |
| Tarjan по графам (Python) | 0 | SCC > 1: нет; сырой граф — только вложенные классы |
| Повторная сборка в `/tmp/sba-task009.rework2.XjnS3r` + `diff -u` графов | 0 / 0 | `project-edges.txt` и `jdeps.txt` идентичны |
| `diff -u /tmp/sba-task009.review.FhTvlO/jdeps.txt …/jdeps.txt` | 0 | независимый граф Reviewer попытки 1 совпал побайтно |
| `diff -u /tmp/sba-task009.review2.hc5yQq/jdeps.txt …/jdeps.txt`; `diff -u` `project-edges.txt` и `project-edges-normalized.txt` | 0 / 0 | графы Reviewer попытки 2 совпали побайтно (`cbe4a513…`, `2579b1fe…`, `d0b6cc35…`) |
| `javap -c -p -classpath …/classes com.sba.routeengine.search.SearchOrchestrator` | 0 | `Supplier` и `SearchDiagnostics.timed` подтверждены в горячем пути |
| `javac --release 21 -cp …/classes -d …/probe <DropOffAudit + SearchFixture>`; `java -ea -cp … com.sba.routeengine.search.DropOffAudit` | 0 / 0 | базовый каталог: `ACTIVE`/`ACTIVE_INLINE` input `[300]`, `SEQUENTIAL` input `[300, 301]`, результат всех трёх `{300}` |
| `javac --release 21 -cp …/classes -d …/probe2 <DropOffRecheck + SearchFixture>`; `java -ea -cp … com.sba.routeengine.search.DropOffRecheck` | 0 / 0 | базовый каталог: input `[300]`/`[300]`/`[300, 301]`; подкласс с `compatibleWith` без фильтрации: input `[300, 301]` во всех режимах; результат всех `{300}` |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 57s`; 31 набор, 228 тестов, 0 отказов/ошибок/пропусков |
| Разбор JUnit XML и system-out (`Task006PublicRatesTest`, `Task007ReferenceComparisonTest`) | 0 | 253/735/330/77/107/96/38/10/2, проекции, счётчики TASK-007 |
| Пересчёт `sourceTreeSha256` по 39 файлам кандидата (Python по Git-объектам) | 0 | `095a0a1b…`; 39 файлов, расхождений нет |
| `grep`/`sed` по исходникам кандидата (места находок F-01…F-32) | 0 | подтверждение мест и строк |

**Расположение журналов и артефактов доработки:**

- `/tmp/sba-task009.rework.vruEFY/jdeps.txt` — сырой вывод `jdeps` (SHA-256 `cbe4a5135f149cd10ef9add5def75eae4c26c95463aae59ef8f6b780a769e37d`).
- `/tmp/sba-task009.rework.vruEFY/project-edges.txt` — внутрипроектные рёбра (SHA-256 `2579b1fe1bd9260917414d42bf16f5c018a7d1748c2ff41b313a1aeb53791ace`).
- `/tmp/sba-task009.rework.vruEFY/project-edges-normalized.txt` — нормализованный граф уровня классов, **хеш нормализованного графа** (SHA-256 `d0b6cc35ac4ff67204fcfd83684a306cbfc2938487e890b83dc84b8dc5ec4a7a`, 91 ребро).
- `/tmp/sba-task009.rework.vruEFY/classes` и `/tmp/sba-task009.rework.vruEFY/src` — скомпилированные классы и извлечённые исходники кандидата; `normalize.py`, `scc.py`, `scc.log` — скрипты и журнал проверки.
- `/tmp/sba-task009.rework.vruEFY/dropoff-audit.log` — вывод пробы Drop Off; `/tmp/sba-task009.rework.vruEFY/search-orchestrator-bytecode.txt` — `javap` (SHA-256 `d04e903f…`).
- `/tmp/sba-task009.rework2.XjnS3r` — повторная независимая сборка графа; `jdeps.diff` и `edges.diff` пусты.
- `/tmp/sba-task009.review.FhTvlO` — артефакты независимого ревью попытки 1 (`jdeps.txt`, `project-edges-normalized.txt`, `scc.log`, `DropOffAudit.java`, `dropoff-audit.log`); сохранены и использованы для сверки.
- `/tmp/sba-task009.review2.hc5yQq` — артефакты ревью попытки 2 (`jdeps.txt`, `project-edges.txt`, `project-edges-normalized.txt`, `static.log`, `DropOffRecheck.java`, `dropoff-recheck.log`, `junit-summary.txt`); сохранены и использованы для сверки.
- `/home/maxim/Documents/Docs/miSources/java/sba-route-engine/build/test-results/test` — JUnit XML прогона 57 с.
- Архив TASK-008: `/tmp/sba-task008-review3.QJjGTS/TASK-008-review3-evidence.zip` записан в принятом ревью, но на момент доработки отсутствует; требование снято владельцем, CR-1 закрыт. Каталоги первой попытки `/tmp/sba-task009.yHXzPw` и `/tmp/sba-task009.repro.rqH4CT` также очищены.

В этой доработке изменён только `specs/TASK-009/implementation.md`; `change-request.md` содержит решение владельца, `review.md` дополнен Reviewer, `status.json` изменён workflow — Implementer их не изменял. Артефакты — в `/tmp/sba-task009.*` и игнорируемых `build/`, `.gradle/`.

## 6. Результаты по критериям приёмки

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | Подтверждено с исключением по решению владельца | TASK-008 `ACCEPTED`; кандидат `920200b…`; дерево `src/main/java` `119b871b…`; `sourceTreeSha256` `095a0a1b…` пересчитан по Git и совпал; 228 тестов (свежий прогон 57 с, JUnit XML); 253/735 в потоке 330 (свежий system-out); 36 итоговых запусков и область измерений — по опубликованному принятому ревью TASK-008. Сумма ZIP `edb70e49…` и состав сырых журналов не перепроверены: требование снято владельцем 16.12.2026, CR-1 закрыт. |
| AC-002 | Выполнено | `javac`/`jdeps` повторены дважды, граф совпал побайтно с ревью попыток 1 и 2; нормализованный граф и его хеш `d0b6cc35…`; контрольная связь `RoadUnit` → `DropOffUnit` найдена и подтверждена в исходнике ([RoadUnit.java:45–46](../../src/main/java/com/sba/routeengine/search/RoadUnit.java#L45)); циклы перепроверены (SCC > 1 нет); переходы между владельцами разобраны по классам (§2). |
| AC-003 | Подтверждено с исключением по решению владельца | Матрица по всем четырём областям спецификации (§3.1–3.4); для каждой находки F-01…F-32 указаны код, контракт, влияние, статус и способ перепроверки; F-17/C-07 уточнены для переопределяемого каталога, F-08/F-19/F-20 согласованы с §8; области без находок содержат перечень проверенных входов и связей. Сверка сырых журналов и диагностики с ZIP не выполняется по решению владельца (CR-1 закрыт). |
| AC-004 | Выполнено | Кандидаты C-01…C-10 с участком, причиной, контрактом, инвариантами, риском, минимальным регрессионным прогоном и критерием; C-07 ограничен подтверждённой фильтрацией, сохраняет переопределения `compatibleWith`/`matching`, сценарий TASK-010 и единицу учёта; C-08 приведён к F-19; C-09 отражает разошедшиеся диапазоны и неизмеренный вклад executor; для заявок на ускорение указан протокол TASK-008; исключённые/неподтверждённые гипотезы перечислены отдельно (§4). |
| AC-005 | Выполнено | Повторены `javac`/`jdeps`, офлайн-тесты, хеш графа; рабочая ревизия и фактическая поставка `git diff --name-status 30d9bce… 8af42f7…` (`A change-request.md`, `A implementation.md`, `A review.md`, `M status.json`) зафиксированы (§5); пути артефактов указаны. Архив TASK-008 не проверялся по решению владельца (CR-1 закрыт). |

## 7. Отклонения от плана

1. `rg` недоступен в окружении: `rg --files` заменён на `find … -name '*.java'`, `rg -F` — на `grep -F`. На результат не влияет.
2. Дополнительно к плану выполнен `./gradlew --offline test --rerun-tasks` для независимого подтверждения 228 тестов (AC-001) и создан нормализованный граф `project-edges-normalized.txt` (AC-002, AC-005). Артефакты сборки — в игнорируемых `build/` и `.gradle/`.
3. Дополнительно выполнен независимый пересчёт `sourceTreeSha256` по Git-объектам кандидата (привязка к ревизии).
4. Длительный benchmark TASK-008 не перезапускался: по плану сверка принятых измерений выполняется по архиву. Архив на момент попытки 2 отсутствует; владелец снял требование его проверки, CR-1 закрыт. Значения задержки/памяти не пересчитывались, сумма ZIP и сырые журналы не проверены.
5. Зафиксированы роли ревизий: поставка TASK-009 — `git diff --name-status 30d9bcef… 8af42f7…` (`A specs/TASK-009/change-request.md`, `A specs/TASK-009/implementation.md`, `A specs/TASK-009/review.md`, `M specs/TASK-009/status.json`); `3be349a… 8af42f7…` — доработка попытки 2; `30d9bcef… 920200b…` — обратное сравнение с принятым TASK-008, где TASK-009 ещё не существовал. Все роли зафиксированы в §5.
6. Артефакты первой попытки в `/tmp` очищены; граф, проба и тесты повторно выполнены в `/tmp/sba-task009.rework.vruEFY`, `/tmp/sba-task009.rework2.XjnS3r` и `build/test-results/test`; проба переопределённого каталога — в `/tmp/sba-task009.review2.hc5yQq`.

## 8. Известные ограничения

- Архив TASK-008 по записанному пути отсутствует; владелец 16.12.2026 снял требование его наличия и проверки, CR-1 закрыт: сумма ZIP, состав сырых запусков и журналы диагностики не перепроверены. 36 итоговых запусков и область измерений принимаются по опубликованному принятому ревью TASK-008; Git-хеш исходников и свежие тесты подтверждают код и результаты, но не заменяют архив.
- C-07 применим только при подтверждённой фильтрации базовым `compatibleWith`; для подклассов/переопределений `DropOffUnit` проверка `compatible` сохраняется. Условие `dropOff.getClass() == DropOffUnit.class` консервативно: при любом подклассе оптимизированный путь не используется.
- Аудит статический, офлайн, на одном кандидате; поведение под нагрузкой и рефлексия не проверялись. Внешний JVM Deslop не применялся (отсутствует в утверждённом `tools.lock.json`).
- Влияние находок F-07, F-08, F-09, F-17, F-19, F-20 на задержку или память отдельно не измерено; допустимы только утверждения о наблюдаемой работе кода и о том, что соответствующие структуры входят в измеренную фазу загрузки/запросы TASK-008. Для F-19 байткод подтверждает передачу `Supplier`, но фактические аллокации после JIT остаются гипотезой C-08 и требуют измерения. Для F-08 удаление неиспользуемых индексов относится к фазе загрузки; влияние на задержку запроса не проверено. Для F-20 разница `ACTIVE`/`ACTIVE_INLINE` охватывает весь переход между способами запуска ветвей, а вклад executor отдельно не измерен. Для любых заявок на ускорение нужен сопоставимый протокол TASK-008.
- `sourceTreeSha256` покрывает 39 файлов и не включает `Task004Csv`, `verification.JsonUtil`, `SearchFixture` и Jackson; полная идентификация в принятом ревью достигается связкой `gitHead` + `gitDiffSha256` + `workingTreeDirty` (единственный изменённый файл — `specs/TASK-008/status.json`). Воспроизвести `gitDiffSha256=bf18b667…` без сохранённого dirty-содержимого нельзя; на код это не влияет.
- `SearchDiagnostics` корректен только для одного диагностируемого запроса на процесс; для многопоточного runtime (TASK-011) это ограничение.
- Границы владения 259, 996, 519 и размещение 952 остаются открытыми по `ARCHITECTURE.md`; аудит их не решает.

## 9. Нерешённые вопросы и CR

- Противоречий между утверждёнными контрактами не выявлено. CR-1 (`change-request.md`) закрыт решением владельца от 16.12.2026: требование наличия и проверки архива TASK-008 снято; открытых CR нет.
- Передача на ревью (`submit TASK-009`) требует чистого рабочего дерева и фиксирует `candidate = HEAD`; человек коммитит `implementation.md` вместе с уже изменёнными `change-request.md`, `review.md`, `status.json` и выполняет `tk-submit TASK-009` (или `python3 "$HOME/.workflow/workflow.py" submit TASK-009`). До этого статус остаётся `REWORK_REQUIRED`.
- Открытые вопросы для владельца: выбор среза TASK-010 из C-01…C-10 (рекомендуемый первый набор — C-01, C-02, C-05, C-03 без изменения контрактов; C-06 — только при пересмотре контракта счётчиков; C-08/C-09/C-10 — при отдельном согласовании измерений); размещение каталога Drop Off и владельца 259/996/519/952 для TASK-011.

**Итог:** `COMPLETED` — замечания попытки 2 исправлены, CR-1 закрыт решением владельца; отчёт и доказательства подготовлены для повторного ревью.
