# Implementation report — TASK-001

Role: Implementer. Дата: 2026-12-04. Ветка: `master`.
Попытка: **4 (rework)** после review attempt 3 с вердиктом FAIL.
Git commit не выполнялся. `status.json`, утверждённая спецификация, `reference/`, `docs/`, `scripts/`, `.ai/`, `.koda/`, `.opencode/`, `AGENTS.md`, `ARCHITECTURE.md` не изменялись.

## 1. Вход в rework

| Проверка | Команда | Результат |
| --- | --- | --- |
| Статус | `python3 scripts/workflow.py check TASK-001` | `REWORK_REQUIRED`, exit 0 — соответствует команде `rework` |
| Замечания | чтение `specs/TASK-001/review.md` (attempt 3) | Вердикт **FAIL**; AC-003 — FAIL, остальные AC — PASS |
| Целостность SDD | хеши в `status.json` | `spec.md` / `plan.md` / `tasks.md` совпадают |
| Точка отсчёта | `git log --oneline` | HEAD `db7b798` (review attempt 3), ревьюируемый candidate `05bda5b` |
| Рабочее дерево | `git status` | только `specs/TASK-001/status.json` (изменён переходом workflow, не Implementer'ом) |

### Замечания review attempt 3 и их статус

| # | Замечание | Владелец | Статус после rework |
| --- | --- | --- | --- |
| 1 | **Блокирующий, AC-003.** Обязательное `vLang` читается через `asInt()` без проверки типа: манифест с `"vLang": {"invalid": true}` принимается с exit 0, значение тихо становится `0`. Такой же подход нужен для обязательных счётчиков | Implementer | **Исправлено** — разделы 2 и 5 |
| 2 | **Блокирующий, состав поставки.** В диапазоне `base..candidate` есть изменения вне разрешённых путей | Владелец workflow | **Закрыто решением владельца** — вариант A, CR-003, раздел 3 |

### История предыдущих попыток

| Попытка | Вердикт | Замечания Implementer'у | Итог |
| --- | --- | --- | --- |
| 2 | FAIL | ложный `UP-TO-DATE` при подстановке внешнего файла; хвост JSON и потеря пути источника | исправлено, подтверждено в attempt 2 |
| 3 | FAIL | нестрогая UTF-8-декодировка (байт `0xFF` → U+FFFD, ложное совпадение); ошибка манифеста без имени файла | исправлено, подтверждено в attempt 3 (эти AC — PASS) |
| 4 (текущая) | — | тип `vLang` и счётчиков; состав диапазона | тип исправлен; состав закрыт решением владельца (вариант A, CR-003) |

## 2. Исправление замечания 1 — типы обязательных полей манифеста

### Причина

`ManifestLoader.load` читал обязательные значения лояльными аксессорами Jackson: `asInt()` и `asText()`. Для неверного типа они не бросают исключение, а возвращают значение по умолчанию: `asInt()` → `0`, `asText()` → `""`. Поэтому манифест с `"vLang": {"invalid": true}` давал `vLang = 0`, контракт сценария оказывался нарушен, но проверка проходила успешно. Тот же класс дефекта был у счётчиков `expectedCounts.objects` / `uniqueKeyOrig` / `detailRows` и у всех обязательных строковых полей.

### Реализация

`src/test/java/com/sba/routeengine/verification/ManifestLoader.java` переведён на типизированные аксессоры. Тип проверяется **до** конверсии, диагностика содержит JSON-путь поля:

```java
private static int requireInt(JsonNode node, String field, String path) {
    JsonNode value = require(node, field, path);
    if (!value.isIntegralNumber() || !value.canConvertToInt()) {
        throw new JsonException(path + "." + field + ": expected INTEGER, was " + value.getNodeType());
    }
    return value.intValue();
}
```

Добавлены также `requireText`, `requireObject` и проверка корня. Покрытие полей:

| Поле | Проверка типа |
| --- | --- |
| корень манифеста | `isObject()`, иначе `$: manifest must be a JSON object, was …` |
| `scenario`, `sqlCall` | `requireText` |
| `vLang` | `requireInt` (целое, в диапазоне `int`) |
| `request.path`, `request.sha256`, `expected.path`, `expected.sha256` | `requireText` + `requireObject` на родителе |
| `source.origin`, `source.boundaries`, `source.openQuestions` | `requireText` + `requireObject` на родителе |
| `expectedCounts.objects`, `uniqueKeyOrig`, `detailRows` | `requireInt` + `requireObject` на родителе |
| `inputs` | обязательный массив; каждый элемент — объект, поля `path` / `sha256` / `role` через `requireText` |

Диагностика ошибок формы дополнительно получает префикс `Invalid manifest <путь>: ` (существующая обёртка `load`), поэтому сообщение всегда содержит и файл, и поле.

### TDD

**RED.** Сначала написаны 6 тестов в `ManifestLoaderTest`; прогон до реализации:

```
./gradlew --offline test --tests '*ManifestLoaderTest*'
→ BUILD FAILED, 10 tests completed, 6 failed
  rejectsManifestWithObjectInsteadOfIntegerVLang  FAILED
  rejectsManifestWithTextualVLang                 FAILED
  rejectsManifestWithNonIntegerExpectedCount      FAILED
  rejectsManifestWithNonTextualScenario           FAILED
  rejectsManifestWithNonObjectInputEntry          FAILED
  rejectsManifestWithNonObjectRoot                FAILED
```

**GREEN.** После реализации: `BUILD SUCCESSFUL`, 10 тестов в классе, 0 падений.

### Точный сценарий Reviewer воспроизведён

Манифест скопирован в `/tmp`, единственное смысловое изменение — `"vLang": 0` → `"vLang": {"invalid": true}`; фактический ответ — побайтовая копия эталона:

```sh
cp src/test/resources/manifests/TASK-001-first-call.json /tmp/rework4-probe/manifest.json
cp reference/expected-results/result.json            /tmp/rework4-probe/actual.json
sed -i 's/"vLang": 0/"vLang": {"invalid": true}/' /tmp/rework4-probe/manifest.json
./gradlew --offline test --tests '*SubmittedResultTest*' \
  -Dverification.manifest=/tmp/rework4-probe/manifest.json \
  -Dverification.actual=/tmp/rework4-probe/actual.json
# было (attempt 3): exit 0, ложный успех
# стало:            exit 1, :test FAILED
```

Сообщение из JUnit XML:

```
com.sba.routeengine.verification.JsonException: Invalid manifest /tmp/rework4-probe/manifest.json:
  $.vLang: expected INTEGER, was OBJECT
```

Контрольный прогон с валидным манифестом и эквивалентным ответом — `exit 0`.

### Мутационные проверки

| Мутация | Результат |
| --- | --- |
| `requireInt` заменён на `require(node, field, path).asInt()` | `BUILD FAILED`, упали `rejectsManifestWithObjectInsteadOfIntegerVLang`, `rejectsManifestWithTextualVLang`, `rejectsManifestWithNonIntegerExpectedCount` — 3 падения. Правка откачена |
| `requireText` заменён на `require(node, field, path).asText()` | `BUILD FAILED`, упал `rejectsManifestWithNonTextualScenario`. Правка откачена |

После откатов файл восстановлен из резервной копии; финальная сборка и полный прогон повторены (раздел 5).

## 3. Замечание 2 (состав поставки) — закрыто решением владельца

Reviewer перечислил в диапазоне `base..candidate` пути вне разрешённых планом: `.ai/project.md`, `.ai/backlog.md`, `README.md`, `docs/roadmap.md`, `.agents/skills/poc-next-task/`, `.koda/**`, `.kodacli/**`, `.idea/.gitignore`, а также `specs/TASK-001/status.json` и `specs/TASK-001/review.md` из переходов workflow. Состав воспроизведён командой `git diff --name-status f4ba78e HEAD` — 61 файл.

Это правки инфраструктуры workflow и профиля проекта, внесённые не Implementer'ом и лежащие в защищённых для роли путях. Implementer не выполняет `git commit`/`reset`/`rebase`/`checkout`, поэтому был оформлен [CR-003](change-request.md#cr-003--состав-диапазона-поставки-basecandidate) с тремя вариантами.

**Владелец выбрал вариант A (2026-12-04):** диапазон поставки формируется только из разрешённых путей, инфраструктурные изменения остаются в истории отдельно. Перечень разрешённых путей в `plan.md` не расширяется, хеши утверждённого SDD не меняются, код не менялся.

Implementer подготовил **манифест поставки** — точный перечень 31 пути, полученный командой:

```sh
git diff --name-only f4ba78ea539d256327084020b4dd9b658620aaf9 HEAD -- \
  settings.gradle build.gradle gradlew gradlew.bat gradle/wrapper .gitignore \
  src/test specs/TASK-001/implementation.md specs/TASK-001/change-request.md
```

| Группа | Файлов |
| --- | --- |
| Сборка и Wrapper: `.gitignore`, `build.gradle`, `settings.gradle`, `gradlew`, `gradlew.bat`, `gradle/wrapper/**` | 7 |
| Код и тесты harness: `src/test/java/com/sba/routeengine/verification/*.java` | 17 |
| Манифесты и негативные фикстуры: `src/test/resources/manifests/*.json` | 5 |
| Отчёты задачи: `specs/TASK-001/{implementation,change-request}.md` | 2 |
| **Итого** | **31** |

Вне поставки остаются 29 путей: `.ai/project.md`, `.ai/backlog.md`, `README.md`, `docs/roadmap.md`, `.agents/skills/poc-next-task/SKILL.md`, `.koda/**` (24), `.kodacli/commands/**` (2), `.idea/.gitignore`, `specs/TASK-001/status.json`, `specs/TASK-001/review.md`. Полный перечень и команды самопроверки приведены в [CR-003](change-request.md#манифест-поставки-task-001).

Состав коммита формирует владелец: `git commit` и подобные операции роли Implementer запрещены. Изменений в защищённых путях Implementer не вносил; реализация от решения не зависела и правок не потребовала.

## 4. Созданные и изменённые файлы (попытка 4)

| Файл | Изменение |
| --- | --- |
| `src/test/java/…/ManifestLoader.java` | Типизированные аксессоры `requireObject` / `requireText` / `requireInt`, проверка корня и элементов `inputs`, JSON-путь поля в диагностике |
| `src/test/java/…/ManifestLoaderTest.java` | +6 тестов на типы обязательных полей; `@TempDir` и помощник `mutated(...)` для копий манифеста |
| `specs/TASK-001/change-request.md` | CR-003 о составе диапазона поставки и фиксация решения владельца (вариант A) с манифестом поставки |
| `specs/TASK-001/implementation.md` | Этот отчёт |

Не изменялись: `reference/**`, `build.gradle`, `gradlew*`, `gradle/wrapper/**`, `.gitignore`, остальные `src/test/**`, утверждённый SDD, защищённые пути.

## 5. Команды, exit codes, фактический результат

Все команды выполнены из корня с `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` и `PATH=$JAVA_HOME/bin:$PATH`. Для команд с конвейером приведён exit код Gradle (`PIPESTATUS[0]`), а не `tail`.

| # | Команда | Exit | Результат |
| --- | --- | --- | --- |
| 1 | `python3 scripts/workflow.py check TASK-001` | 0 | `REWORK_REQUIRED` |
| 2 | `git log --oneline -8`, `git rev-parse HEAD` | 0 | HEAD `db7b798`, candidate `05bda5b` |
| 3 | `./gradlew --offline test --tests '*ManifestLoaderTest*'` до реализации | 1 | RED: `10 tests completed, 6 failed` |
| 4 | `./gradlew --offline test --tests '*ManifestLoaderTest*'` после реализации | 0 | `BUILD SUCCESSFUL`, 10 тестов, 0 падений |
| 5 | Сценарий Reviewer: `vLang` как объект, внешний манифест + эталонный ответ | 1 | `JsonException: Invalid manifest /tmp/rework4-probe/manifest.json: $.vLang: expected INTEGER, was OBJECT` |
| 6 | Контроль: валидный манифест + побайтовая копия эталона | 0 | `BUILD SUCCESSFUL` |
| 7 | `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL`, 6 tasks executed |
| 8 | `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL` |
| 9 | Подсчёт по `build/test-results/test/*.xml` (Python) | 0 | 7 наборов, **64 теста**, 0 failures, 0 errors, 0 skipped |
| 10 | Мутация `requireInt` → `asInt()` | 1 | 3 падения; правка откачена |
| 11 | Мутация `requireText` → `asText()` | 1 | 1 падение; правка откачена |
| 12 | `./gradlew --offline clean build` после откатов | 0 | `BUILD SUCCESSFUL`, 6 tasks executed |
| 13 | `./gradlew --offline test --rerun-tasks` после откатов | 0 | `BUILD SUCCESSFUL`, 64 теста, 0 падений |
| 14 | `sha256sum` четырёх файлов `reference/` | 0 | все четыре хэша совпали с манифестом |
| 15 | `git status --porcelain -- reference/` | 0 | пусто — эталоны не изменены |
| 16 | `git diff --check` | 0 | чисто |
| 17 | `git diff --name-status f4ba78e 05bda5b` | 0 | 61 файл; состав вне плана — раздел 3 и CR-003 |
| 18 | `git diff --name-only f4ba78e HEAD -- settings.gradle build.gradle gradlew gradlew.bat gradle/wrapper .gitignore src/test specs/TASK-001/implementation.md specs/TASK-001/change-request.md` | 0 | ровно **31** файл — манифест поставки совпал с перечнем CR-003 |
| 19 | `git diff --name-only f4ba78e HEAD \| grep -vxF -f /tmp/ship-committed.txt` | 0 | 29 путей вне поставки — только инфраструктура и переходы workflow |

### Распределение тестов (попытка 4)

```
12  ComparatorTest
 6  JsonUtilTest
10  ManifestLoaderTest        (4 baseline + 6 новых в попытке 4)
 6  ReferencePairLoaderTest
21  ReferenceScenarioTest
 8  RequestContractTest
 1  SubmittedResultTest
64  итого, 0 failures / 0 errors / 0 skipped
```

## 6. Результаты по acceptance criteria

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | **PASS** | Офлайн-сборка exit 0 и полный прогон 64 теста, 0 падений (команды 7–9, 12–13). Конфигурация сборки, Wrapper 8.12.1 и состав зависимостей не менялись в этой попытке |
| AC-002 | **PASS** | Хэши четырёх файлов `reference/` совпали (команда 14); `reference/` не изменён (команда 15); 254 объекта / 254 ключа / 738 деталей проверяются штатными тестами |
| AC-003 | **PASS** | Эквивалентный внешний JSON принимается (команда 6). Отвергаются: отсутствующий файл, невалидный UTF-8, хвост документа, пустой документ, неверный корневой тип, повтор имени поля, неверный тип `detail`, **неверный тип обязательных полей манифеста** — `vLang` объектом или строкой, счётчик строкой, текстовое поле числом, элемент `inputs` не объектом, корень не объектом (команды 3, 5; тесты `ManifestLoaderTest`). Все диагностики содержат путь файла и поле |
| AC-004 | **PASS** | Тесты мутаций денег, срока, даты и отсутствующих значений без изменений; `ComparatorTest` и пробы точной десятичной арифметики зелёные |
| AC-005 | **PASS** | Тесты состава, кратности и порядка без изменений; пути к различиям проверяются |
| AC-006 | **PASS** | Манифест и отчёт разделяют покрытие сохранённой выдачи и воспроизводимость SQL; синтетические примеры помечены (раздел 7) |

Изменение этой попытки касается только загрузчика манифеста, поэтому AC-002, AC-004, AC-005 и AC-006 подтверждаются повторным прогоном, а AC-003 — новыми тестами и сценарием Reviewer.

## 7. Пометка синтетических примеров

- **Реальные данные:** `referenceMatchesItself`, `reformattedReferenceStillMatches`, `rereadsFileRewrittenAtTheSamePath` (первая половина), `SubmittedResultTest` без свойств, `ManifestLoaderTest.loadsManifestWithSqlCallAndSourceBoundaries`, `recordsProvenanceOfEverySqlInput`.
- **Синтетические мутации сохранённого манифеста (в `@TempDir`, попытка 4):** `rejectsManifestWithObjectInsteadOfIntegerVLang`, `rejectsManifestWithTextualVLang`, `rejectsManifestWithNonIntegerExpectedCount`, `rejectsManifestWithNonTextualScenario`, `rejectsManifestWithNonObjectInputEntry`, `rejectsManifestWithNonObjectRoot`. Исходный манифест копируется и меняется одной текстовой подстановкой; файл в `src/test/resources/` не изменяется.
- **Синтетические мутации сохранённой выдачи** (в `build/reference-mutations/` и `@TempDir`): тесты денег, сроков, дат, состава, кратности, порядка, хвоста, пустого документа, ошибок формы, невалидного UTF-8, повреждённого манифеста.
- **Синтетические малые примеры:** весь `ComparatorTest`, `JsonUtilTest`.
- **Негативные манифесты в ресурсах:** `invalid-missing-field.json`, `invalid-missing-inputs.json`, `tampered-hash.json`, `missing-file.json`.

## 8. Отклонения от плана

| # | Отклонение | Обоснование | Влияние |
| --- | --- | --- | --- |
| 1 | Gradle 8.12.1 вместо 9.3.1 (попытка 2) | Документированно поддерживаемое сочетание с Spring Boot 3.5 | Wrapper перегенерирован, SHA-256 закреплена |
| 2 | Явное объявление `jackson-databind` | Транзитивно не приходит; нужно для AC-003 / AC-004 | Утверждено владельцем (CR-002, вариант A) |
| 3 | `outputs.upToDateWhen { false }` при заданном `verification.actual` | Устраняет ложный `UP-TO-DATE` при подстановке | Только режим подстановки |
| 4 | Строгое UTF-8-декодирование вместо `Files.readString` (попытка 3) | Единый путь для ошибок декодирования и разбора с путём файла | Все загрузчики через `JsonUtil.parseStrict` |
| 5 | Строгая проверка типов всех обязательных полей манифеста, а не только `vLang` и счётчиков (попытка 4) | Reviewer указал тот же класс дефекта у счётчиков; лояльные аксессоры давали молчаливое `""`/`0` и в остальных обязательных полях | Только `ManifestLoader`; валидные манифесты читаются как прежде |

## 9. Известные ограничения

1. `git diff --check` на полном диапазоне `base..candidate` даёт предупреждения из-за CRLF в `gradlew.bat` (обязательно для Windows-скрипта); в рабочем дереве проверка чистая, с `core.whitespace=cr-at-eol` — тоже.
2. Инкрементальность `:test` намеренно отключена при подстановке внешнего файла — плата за отсутствие ложных успехов.
3. Дистрибутив Gradle 8.12.1 должен быть подготовлен локально для офлайн-сборки.
4. Порядок элементов сравнивается строго по требованию спецификации; гарантия SQL-порядка не доказана.
5. `jackson-databind` утверждена только для test source set.
6. Harness проверяет SHA-256 только `request` и `expected`; хэши `inputs` фиксируются манифестом и сверяются вручную. Расширение не делалось, чтобы не выходить за scope.
7. Проверка типов покрывает обязательные поля манифеста; необязательное поле `description` не валидируется.
8. Сборка проверена на Linux с локально подготовленными кэшами; запуск Windows Wrapper не выполнялся.

## 10. Нерешённые вопросы

| Вопрос | Кому | Что нужно |
| --- | --- | --- |
| Формирование коммита поставки по манифесту CR-003 | Владелец workflow | Сформировать диапазон из 31 пути (см. [CR-003](change-request.md#манифест-поставки-task-001)); Git-операции вне роли Implementer |
| Происхождение снимка `prc_rate_tree` | Владелец | Метаданные создания CSV |
| Дата и часовой пояс SQL-прогона | Владелец | Фактические значения |
| Пустая выдача, другие режимы клиента, равные ранги, отсутствующие операции | Владелец | Дополнительные пары «запрос + результат» |
| Гарантия SQL-порядка между запусками | Владелец / Architect | Подтверждение или правило |

## 11. Outcome

**Реализация завершена; оба блокирующих замечания review attempt 3 закрыты.**

1. **Замечание 1 review attempt 3 (блокирующий, AC-003)** — исправлено Implementer'ом. Обязательные поля манифеста проверяются по типу до конверсии; диагностика содержит путь файла и JSON-путь поля. Точный сценарий Reviewer (`vLang` объектом) воспроизведён: было exit 0, стало exit 1 с `$.vLang: expected INTEGER, was OBJECT`. Покрыто 6 новыми тестами, RED → GREEN, две мутационные проверки ловят дефект. Всего 64 теста, 0 падений, офлайн-сборка exit 0.
2. **Замечание 2 review attempt 3 (блокирующий, состав поставки)** — закрыто решением владельца: выбран вариант A, CR-003 переведён в APPROVED. Implementer подготовил манифест поставки из 31 разрешённого пути и проверил его командами Git; состав коммита формирует владелец. Изменений в защищённых путях Implementer не вносил, реализация правок не потребовала.

Отчёт готов к независимому ревью. Повторную приёмку, независимое ревью и утверждение задачи Implementer не выполняет.
