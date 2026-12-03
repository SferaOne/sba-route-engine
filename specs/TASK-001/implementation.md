# Implementation report — TASK-001

Role: Implementer. Дата: 2026-12-03. Ветка: `master`, HEAD: `f4ba78ea539d256327084020b4dd9b658620aaf9`.
Git commit не выполнялся. `status.json`, утверждённая спецификация, `reference/`, `docs/`, `scripts/`, `.ai/`, `.koda/`, `.opencode/`, `AGENTS.md`, `ARCHITECTURE.md` не изменялись.

## 1. Вход в работу

| Проверка | Команда | Результат |
| --- | --- | --- |
| Статус и целостность SDD | `python3 scripts/workflow.py check TASK-001` | `APPROVED`, exit 0 (хеши `spec.md` / `plan.md` / `tasks.md` совпали) |
| Состояние рабочего дерева до начала | `git status --porcelain` | незакоммиченный `specs/TASK-001/status.json` (`DRAFT`→`APPROVED`, изменение владельца workflow) + untracked файлы сборки и `src/` |
| HEAD против `base` из `status.json` | `git rev-parse HEAD` | `f4ba78ea…20aaf9` — совпадает |

Блокирующих противоречий между `spec.md`, `plan.md`, `tasks.md` и исходными материалами не обнаружено. `change-request.md` не требуется (существовавший в каталоге файл — артефакт стадии проектирования, не изменён).

## 2. Candidate changes / files

Изменения лежат строго в разрешённых планом путях: `settings.gradle`, `build.gradle`, `gradlew*`, `gradle/wrapper/**`, `.gitignore`, `src/test/**`, `specs/TASK-001/implementation.md`.

### 2.1 Создано в ходе TASK-001

| Файл | Назначение |
| --- | --- |
| `src/test/java/…/verification/RequestContract.java` | Валидация формы сохранённого запроса: обязательные поля, ISO-дата `on_date`, целые `place_to` / `unit_code` / `client_id`, строковые `place_from` / `token`, отказ на `null` и на числовом значении, переданном как текст (и наоборот) |
| `src/test/java/…/verification/RequestContractTest.java` | 8 тестов контракта запроса |
| `src/test/java/…/verification/Harness.java` | Публичная точка входа сравнения: `compare(Path manifest, Path actual)`; эталонная сторона загружается через манифест (SHA-256 + счётчики), фактическая — независимым чтением JSON |
| `src/test/java/…/verification/SubmittedResultTest.java` | Точка входа Reviewer: подстановка внешнего файла результата без правки исходников и `reference/` |
| `src/test/resources/manifests/invalid-missing-inputs.json` | Негативный манифест: отсутствие записей происхождения SQL-входов |
| `specs/TASK-001/implementation.md` | Этот отчёт |

### 2.2 Изменено в ходе TASK-001

| Файл | Что изменено |
| --- | --- |
| `src/test/java/…/verification/ReferencePairLoader.java` | Добавлен публичный `readResult(Path)` для независимо переданного файла (без проверки хеша, но с валидацией формы); сообщения об ошибках содержат путь к файлу и JSON-путь; `readRequest` теперь вызывает `RequestContract.validate`; счётчики через `StreamSupport` |
| `src/test/java/…/verification/ReferencePair.java` | Поле `expected` — `ArrayNode` (тип нужен для строгого позиционного сравнения и путей) |
| `src/test/java/…/verification/JsonUtil.java` | Добавлены `stringify`, `createArrayNode`, `createObjectNode` (нужны для записи мутаций и эквивалентных представлений) |
| `src/test/java/…/verification/Manifest.java` | Добавлена секция `inputs` (путь, SHA-256, роль) |
| `src/test/java/…/verification/ManifestLoader.java` | Разбор и обязательность `inputs`; отказ при отсутствии записей происхождения |
| `src/test/java/…/verification/ManifestLoaderTest.java` | +2 теста (`recordsProvenanceOfEverySqlInput`, `rejectsManifestWithoutRecordedInputs`) |
| `src/test/java/…/verification/ReferenceScenarioTest.java` | Переписан под сценарии AC-003 / AC-004 / AC-005 на реальной паре целиком — 18 тестов |
| `src/test/resources/manifests/TASK-001-first-call.json` | Добавлены `inputs` (снимок дерева + SQL-определение), уточнены `origin` / `boundaries` / `openQuestions` |
| `src/test/resources/manifests/tampered-hash.json`, `missing-file.json` | Приведены к новой форме манифеста с `inputs` |

### 2.3 Без изменений (baseline, найден в рабочем дереве до начала задачи)

`Comparator.java`, `Difference.java`, `JsonException.java`, `ComparatorTest.java` (12 тестов), `JsonUtilTest.java` (3 теста), `ReferencePairLoaderTest.java` (3 теста), а также каркас сборки: `build.gradle`, `settings.gradle`, `gradlew`, `gradlew.bat`, `gradle/wrapper/**`, `.gitignore`, `src/test/resources/manifests/invalid-missing-field.json`. На старте задачи baseline-набор давал 25 зелёных тестов; логика сравнения в `Comparator` была сохранена как есть — правки потребовались только на границах загрузки и входа для Reviewer.

### 2.4 Не тронуто

`reference/**` (в `git status` отсутствует запись об изменении — эталонные файлы сохранены побайтно), `src/main/**` (не создавался: приложение не входит в TASK-001), спецификация и архитектурные документы.

Не изменены Implementer'ом, но присутствуют в рабочем дереве как правки владельца/Codex стадии workflow-инфраструктуры (зафиксировано при финальном контроле, относятся к процессу, а не к TASK-001): `M .ai/project.md` (этап Discovery → реализация, смена клиента Implementer на KodaCode Desktop), `M README.md` (порядок `$poc-next-task`, передача между клиентами), untracked `​.ai/backlog.md`, `docs/roadmap.md`, `.agents/skills/poc-next-task/`, `.koda/`, `.kodacli/`. Реализующаяся сторона в этой сессии — Koda CLI; записи в `.ai/**`, `README.md`, `docs/**`, `scripts/**`, `AGENTS.md`, `ARCHITECTURE.md` не выполнялись. `python3 scripts/workflow.py check TASK-001` после этих параллельных правок по-прежнему возвращает `APPROVED` (хеши `spec.md` / `plan.md` / `tasks.md` целы).

## 3. Commands, exit codes, actual results

Все команды выполнены в этой сессии. `export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` — обязательная преамбула (в `plan.md`).

| # | Команда | Exit | Фактический результат |
| --- | --- | --- | --- |
| 1 | `python3 scripts/workflow.py check TASK-001` | 0 | `APPROVED` |
| 2 | `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 2s`, 6 tasks executed; `bootJar SKIPPED`, артефакт — только `build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar` |
| 3 | `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL`; 7 классов / **49 тестов**, `failures=0`, `errors=0`, `skipped=0` (посчёт по `build/test-results/test/TEST-*.xml`) |
| 4 | `sha256sum reference/requests/request.json reference/expected-results/result.json reference/expected-results/prc_rate_tree_202612031324.csv reference/sql/fn_get_ratelist_json.sql` | 0 | `09ce85e0…b66db2f22a`, `96ed11ce…f06b4319`, `4b301e2b…e4e240d6a`, `8743a159…4e3951f54` — все четыре совпадают с `TASK-001-first-call.json` |
| 5 | `python3 -c "import json …"` (независимый парсер) | 0 | `objects=254 unique_key_orig=254 detail_rows=738 all_detail_array=True` |
| 6 | `./gradlew --offline test --tests '*SubmittedResultTest*' -Dverification.actual=/tmp/reviewer-equivalent.json` | 0 | `BUILD SUCCESSFUL` — внешний эквивалентный вход принят |
| 7 | `./gradlew --offline test --tests '*SubmittedResultTest*' -Dverification.actual=/tmp/reviewer-mutant.json` | ≠0 | `BUILD FAILED — There were failing tests`; 11648 различий, первые пути в сообщении теста |
| 8 | `./gradlew --offline test --tests '*JsonUtilTest*' --info` | 0 | `Starting process 'Gradle Test Executor 29' … Command: /home/maxim/.jdks/corretto-21.0.5/bin/java …` — фактическая JVM для JUnit подтверждена |
| 9 | `git diff --check` | 0 | пусто (ошибок пробелов нет) |
| 10 | `git status --porcelain` | 0 | `M specs/TASK-001/status.json` (правка владельца) + untracked `.gitignore`, `build.gradle`, `settings.gradle`, `gradlew`, `gradlew.bat`, `gradle/`, `src/`, `specs/TASK-001/implementation.md`; `reference/` — отсутствует (не изменён). При финальном контроле дополнительно видны параллельные правки workflow-инфраструктуры (`M .ai/project.md`, `M README.md`) — см. раздел 2.4 |
| 11 | `curl/fetch https://services.gradle.org/distributions/gradle-9.3.1-bin.zip.sha256` | 0 | `b266d5ff6b90eada6dc3b20cb090e3731302e553a27c5d3e4df1f0d76beaff06` — совпадает с `distributionSha256Sum` в `gradle-wrapper.properties` |

Распределение тестов по классам (из JUnit XML, финальный прогон):

```
12  ComparatorTest            (baseline)
 3  JsonUtilTest              (baseline)
 4  ManifestLoaderTest        (2 baseline + 2 новых)
 3  ReferencePairLoaderTest   (baseline)
18  ReferenceScenarioTest     (переписан)
 8  RequestContractTest       (новый)
 1  SubmittedResultTest       (новый)
49  итого, 0 failures / 0 errors / 0 skipped
```

### 3.1 Мутационные проверки самого механизма (TDD)

Каждый цикл начинался с падения (RED), после чего следовала минимальная реализация (GREEN). Дополнительно выполнены четыре «проверки проверки» — временное отключение правила с обязательным последующим восстановлением:

| Отключённое правило | Ожидаемое поведение | Факт |
| --- | --- | --- |
| `detail.isArray()` в `ReferencePairLoader.readResult` | падение теста неверного типа `detail` | 1 падение |
| `USE_BIG_DECIMAL_FOR_FLOATS` в `JsonUtil` | падение точных десятичных сравнений | 2 падения |
| `Math.max` → `Math.min` при обходе длины массивов | падение тестов кратности/порядка | 5 падений |
| `STRICT_DUPLICATE_DETECTION` в `JsonUtil` | падение теста повторного имени поля | 4 падения |

Все четыре правки откачены; финальный прогон (команда 3) — зелёный.

## 4. AC evidence

### AC-001 — Gradle-проект собирается и запускает JUnit на Java 21, офлайн — **PASSED**

- Команды 2 и 3: `clean build` и `test --rerun-tasks` exit 0 с флагом `--offline`.
- Команда 8: JUnit реально исполняется на `/home/maxim/.jdks/corretto-21.0.5/bin/java`; toolchain в `build.gradle` — `JavaLanguageVersion.of(21)`.
- Команда 3: 49 выполненных тестов видны в `build/test-results/test/TEST-*.xml`.
- Закреплённые версии: Spring Boot `3.5.11`, `io.spring.dependency-management` `1.1.7`, Gradle Wrapper `9.3.1` (с закреплённым `distributionSha256Sum`), JUnit Jupiter `5.12.2` и Jackson `2.19.4` — версии управляются BOM и подтверждены наличием в офлайн-кэше (`~/.gradle/caches/modules-2/…/spring-boot-starter-test` содержит только `3.5.7` и `3.5.11`; `jackson-databind` — `2.19.4`; `junit-jupiter` — `5.12.2`).
- Граф зависимостей: только `spring-boot-starter-test` и `jackson-databind` в `testImplementation` — в пределах утверждённого перечня.

### AC-002 — пара загружается целиком, манифест связывает её с вызовом и SHA-256, `reference/` сохранён — **PASSED**

- Манифест `TASK-001-first-call.json` содержит `request`, `expected`, две записи `inputs`, `sqlCall`, `vLang`, `expectedCounts`, `source.origin/boundaries/openQuestions`.
- Команда 4: четыре контрольные суммы совпали с манифестом; `ManifestLoaderTest.loadsManifestWithSqlCallAndSourceBoundaries` и `ReferencePairLoaderTest.loadsPairAndVerifiesHashesAndCounts` проходят на полном файле (1 376 506 байт).
- Команда 5: независимый парсер подтверждает 254 / 254 / 738 — те же числа, что зафиксированы в манифесте.
- Команда 10: `reference/` не входит в диапазон изменений Git.
- Происхождение каждого добавленного SQL-входа записано в `inputs[].role` и покрыто тестом `recordsProvenanceOfEverySqlInput`.

### AC-003 — принимается эквивалентный вход; ошибка различима и содержит путь — **PASSED**

- Эквивалентность: `reformattedReferenceStillMatches` (обратный порядок полей, компактный текст) и команда 6 (внешний файл 2 107 389 байта против 1 376 506, `indent=7`, обратный порядок полей) — сравнение проходит.
- Неверный корневой тип: `rejectsActualFileWithWrongRootType`. Неверный тип `detail`: `rejectsActualFileWithNonArrayDetail`. Повтор имени поля: `rejectsActualFileWithDuplicateFieldName` и `JsonUtilTest.rejectsDuplicateFieldNamesInOneObject`. Испорченный JSON: `JsonUtilTest.rejectsMalformedJson`. Отсутствующий файл: `rejectsMissingActualFile` и `ReferencePairLoaderTest.rejectsMissingFile`.
- Ошибки загрузки и ошибки сравнения различимы: первые — `JsonException` с путём к файлу и JSON-путём, вторая — список `Difference` с путями вида `$[3].total`.
- Пустой массив: `emptyArrayMatchesEmptyArray` (пусто против пустого) и `emptyArrayDiffersFromReference` (пусто против непустого).

### AC-004 — обнаруживаются различия денег, дат, сроков и значений отсутствия — **PASSED**

- `detectsMoneyMutationByOneCent` (+0.01 в `total`), `detectsTermMutationByOne` (`all_time ± 1`), `detectsDateBoundaryMutation` (сдвиг `date_to`), `detectsDetailOperationTypeMutation` (`detail[0].type_id`).
- Точная десятичная арифметика: `JsonUtilTest.readsFloatingPointNumbersAsExactBigDecimal`; `Comparator` сравнивает числа через `BigDecimal.compareTo`, поэтому `1.0` и `1.00` равны, а `441000` и `441000.01` различны; числовые строки остаются строками (`value differs`, а не `number differs`).
- Различия «отсутствует / null / 0 / строка / -1» покрыты в `ComparatorTest` (малый синтетический пример).
- Команда 7 показывает реальные пути: `$[3].total : number differs: expected 441000 but was 441000.01`, `$[10].all_time : number differs: expected 42 but was 38`.

### AC-005 — обнаруживаются различия состава, кратности и порядка — **PASSED**

- `detectsRemovedDetailRow`, `detectsDuplicatedRoute` (путь `$[254]`), `detectsReplacedKeyOrig`, `detectsReorderedRoutes`, `detectsReorderedDetailRows`, `identicalRepetitionsOnBothSidesMatch`.
- Порядок массивов и кратность значимы; отсутствие правила подтверждено мутационной проверкой `Math.max` → `Math.min` (5 падений).
- Команда 7 дополнительно демонстрирует кириллические значения в диагностике: `$[10].across_place_name : value differs: expected Забайкальск but was Эрлянь`.

### AC-006 — отчёт разделяет покрытие выдачи и воспроизводимость SQL + пробелы — **PASSED (в части кода и отчёта)**

- Разделение зафиксировано в манифесте (`source.boundaries`: «Hashes bind the scenario to these exact files; they do not establish how the `prc_rate_tree` snapshot was produced») и в разделах 7–9 этого отчёта.
- Синтетические примеры помечены явно — см. раздел 5.1.
- Покрытие сопоставлено со входными файлами: один SQL-эталон (`fn_get_ratelist_json.sql`) + один снимок (`prc_rate_tree_202612031324.csv`) + одна пара запрос/ответ; расширенное покрытие отсутствует из-за нехватки материалов (раздел 8).

## 5. Способ подстановки результата Reviewer (T-005)

Точка входа — JUnit-тест `SubmittedResultTest`. Правка исходников и файлов `reference/` не требуется; достаточно system property, который `build.gradle` прокидывает в JVM теста (`tasks.withType(Test)`):

```bash
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
# свой результат против эталона:
./gradlew --offline test --tests '*SubmittedResultTest*' -Dverification.actual=/path/to/actual.json
# другой манифест сценария:
./gradlew --offline test --tests '*SubmittedResultTest*' \
  -Dverification.manifest=src/test/resources/manifests/TASK-001-first-call.json \
  -Dverification.actual=/path/to/actual.json
```

Без аргументов тест использует эталонный файл как фактический и проходит. При различиях сообщение содержит общее число и первые 20 путей с причинами (команда 7: 11648 различий). Мутации для пунктов 6–7 создавались вне репозитория в `/tmp`; эталонные файлы не изменялись.

### 5.1 Пометка синтетических примеров

- **Реальные данные (не синтетика):** `ReferenceScenarioTest.referenceMatchesItself`, `reformattedReferenceStillMatches`, `SubmittedResultTest` — работают с полным `reference/expected-results/result.json`.
- **Синтетические мутации, производные от сохранённой выдачи** (пишутся во временный каталог `build/reference-mutations/`, в Git не попадает): `detectsMoneyMutationByOneCent`, `detectsTermMutationByOne`, `detectsDateBoundaryMutation`, `detectsDetailOperationTypeMutation`, `detectsRemovedDetailRow`, `detectsDuplicatedRoute`, `detectsReplacedKeyOrig`, `detectsReorderedRoutes`, `detectsReorderedDetailRows`, `identicalRepetitionsOnBothSidesMatch`, `emptyArrayMatchesEmptyArray`, `emptyArrayDiffersFromReference`, `rejectsActualFileWith*`. Эти примеры доказывают чувствительность механизма, но **не** являются эталонными SQL-результатами.
- **Синтетические малые примеры свойств сравнения:** весь `ComparatorTest`, `JsonUtilTest`.
- **Негативные манифесты (синтетика):** `invalid-missing-field.json`, `invalid-missing-inputs.json`, `tampered-hash.json`, `missing-file.json`.
- Эталонные числа (254 / 254 / 738) взяты из предоставленных материалов и подтверждены независимым парсером, не из реализации движка.

## 6. Отклонения от плана

| # | Отклонение | Обоснование | Влияние |
| --- | --- | --- | --- |
| 1 | Отдельная зависимость JSON-парсера не введена — использован Jackson (`jackson-databind`) | План требовал проверить документацию до ввода новой зависимости. `STRICT_DUPLICATE_DETECTION` покрывает запрет повтора имени поля, `USE_BIG_DECIMAL_FOR_FLOATS` — точную десятичную арифметику без binary floating point. Новая зависимость не потребовалась | Минус одна зависимость вне утверждённого перечня; поведение подтверждено тестами и мутационной проверкой |
| 2 | Версии закреплены не «актуальными стабильными из сети», а доступными офлайн: Spring Boot `3.5.11` (не 4.2.0), JUnit `5.12.2`, Jackson `2.19.4` | Офлайн-кэш содержит `spring-boot-starter-test` только в 3.5.7 и 3.5.11; сборка обязана работать в `--offline` (AC-001). 3.5.11 — максимальная доступная стабильная | Соответствие требованию офлайн-среды; см. ограничение 7.1 |
| 3 | `src/main/java` не создан, `bootJar` отключён | TASK-001 — только verification harness; приложение и стартовая точка вне охвата спецификации | Артефакт сборки — plain jar; тесты работают |
| 4 | Реализация полностью в `src/test/**` | Разрешённые планом пути включают только `src/test/**`; harness не является продуктовым кодом | Нет нарушения границ |

Архитектурных отклонений нет. `change-request.md` не создавался.

## 7. Известные ограничения

1. **Gradle 9.3.1 vs Spring Boot 3.5.** Официальная таблица системных требований Spring Boot 3.5 в этой сессии по сети недоступна (запросы к `docs.spring.io/spring-boot/docs/3.5.11/…` и `…/3.5.x/…` вернули 404); по документации линейка 3.5 заявляет поддержку Gradle 7.6.4+ / 8.4+, а Gradle 9.x формально не задекларирован. Совместимость подтверждена **эмпирически**: `--offline clean build` и `test --rerun-tasks` проходят с exit 0, дистрибутив Wrapper верифицирован по SHA-256 (команда 11). Требуется подтверждение Architect/Reviewer, если регламент допускает только декларированные комбинации.
2. **Выбор версий ограничен офлайн-кэшем.** Обновление до более новых Spring Boot / Jackson / JUnit в этой среде невозможно без подключения к репозиторию.
3. **Порядок элементов массива сравнивается строго** (по требованию спецификации). Это измеряет отличие от файла, а не нарушение SQL-порядка: агрегаты JSON не задают внутренний `ORDER BY`, поэтому законность перестановок при равных рангах не доказана.
4. **Сравнение не запускает SQL и не требует реализации движка** — это ограничение сценария, а не дефект.

## 8. Нерешённые вопросы (для Reviewer / владельца)

Пробелы воспроизводимости SQL, закрытие которых требует материалов владельца (по открытым вопросам `spec.md`):

| Пробел | Что нужно |
| --- | --- |
| Происхождение полного снимка | Метаданные создания `prc_rate_tree_202612031324.csv`; совпадение ключей подтверждает связность файлов, но не способ получения снимка |
| Дата и часовой пояс выполнения | Фактические дата и TZ прогона исходного SQL |
| Пустая выдача | Отдельная пара «запрос + пустой массив» из исходного SQL |
| Другие режимы клиента | Пары для иных значений клиентских параметров |
| Равные ранги | Пары, где порядок не детерминирован значениями |
| Гарантия порядка SQL | Подтверждение, что порядок в выдаче детерминирован и допустимо ли его требовать между запусками |
| Отсутствующие операции | Пары с записями без операций детализации |
| Подтверждение Gradle 9 × Spring Boot 3.5 | Решение Architect о допустимости эмпирически подтверждённой (но не декларированной) комбинации |

Механизм сравнения готов принять новые пары владельца без изменения кода: достаточно манифеста с новыми путями и SHA-256. Отсутствие перечисленных материалов блокирует расширенную проверку эквивалентности, но не блокирует приёмку harness в заявленных границах.

## 9. Outcome

**COMPLETED** — T-001…T-006 выполнены; AC-001…AC-006 подтверждены фактическими командами (разделы 3–4). Ограничения и нерешённые вопросы вынесены в разделы 7–8 и не являются отклонениями от утверждённой архитектуры.

Незакрытая техническая деталь для Reviewer: `specs/TASK-001/status.json` остаётся незакоммиченным, а `build.gradle`, `settings.gradle`, `gradlew*`, `gradle/`, `src/` — untracked. Git-операции (в том числе `commit`) Implementer'ом не выполняются; до фиксации диапазона изменений человеком команда приёмки Reviewer по Git (пункт AC-002 «Проверить диапазон изменений по Git») опирается на вывод `git status --porcelain` из раздела 3, строка 10.
