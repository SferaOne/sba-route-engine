# Implementation report — TASK-001

Role: Implementer. Дата: 2026-12-03. Ветка: `master`.
Попытка: **3 (rework)** после review attempt 2 с вердиктом FAIL.
Git commit не выполнялся. `status.json`, утверждённая спецификация, `reference/`, `docs/`, `scripts/`, `.ai/`, `.koda/`, `.opencode/`, `AGENTS.md`, `ARCHITECTURE.md` не изменялись.

## 1. Вход в rework

### Попытка 3 (текущая)

| Проверка | Команда | Результат |
| --- | --- | --- |
| Статус | `python3 scripts/workflow.py check TASK-001` | `REWORK_REQUIRED`, exit 0 — соответствует команде `rework` |
| Замечания | чтение `specs/TASK-001/review.md` (попытка 2) | Вердикт FAIL, 3 замечания; AC-003 — FAIL, AC-001/002/004/005/006 — PASS |
| Целостность SDD | хеши в `status.json` | `spec.md` / `plan.md` / `tasks.md` совпадают |
| Точка отсчёта | `git log --oneline` | HEAD `83ed136`; ревьюируемый candidate `0957e16` |

Замечания Reviewer попытки 2 и их статус:

| # | Замечание | Владелец | Статус после rework |
| --- | --- | --- | --- |
| 1 | **Блокирующий.** `ReferencePairLoader` декодирует через `new String(bytes, UTF_8)` без строгой проверки: байт `0xFF` заменяется на U+FFFD, и повреждённый файл совпадает с эталоном, законно содержащим этот символ | Implementer | **Исправлено** |
| 2 | **Значимый.** Ошибка синтаксиса внешнего манифеста не содержит имени файла (`ManifestLoader:58`) | Implementer | **Исправлено** |
| 3 | **Блокирующий.** В `base..candidate` вошли изменения вне разрешённых путей | Владелец workflow | **Требует решения владельца** — вне полномочий Implementer |

### Попытка 2 (предыдущая)

| Проверка | Результат |
| --- | --- |
| Статус на входе | `REWORK_REQUIRED`, exit 0 |
| Замечания review attempt 1 | Вердикт FAIL, 4 замечания, AC-001 и AC-003 — FAIL |
| Точка отсчёта | HEAD `cb4842d`, candidate `94438eb` |

| # | Замечание | Статус после попытки 2 |
| --- | --- | --- |
| 1 | Ложный успех: Gradle пропускает сравнение после изменения внешнего JSON по прежнему пути (`:test UP-TO-DATE`) | **Исправлено**, подтверждено Reviewer в attempt 2 (AC-004 PASS) |
| 2 | Ложный успех: некорректный JSON с хвостом признаётся совпавшим; ошибки синтаксиса и повтора имени теряют путь файла | **Исправлено** для actual-файла; дефект с манифестом выявлен в attempt 2 и закрыт в попытке 3 |
| 3 | Диапазон candidate содержит изменения вне разрешённых путей | **Требует решения владельца workflow** |
| 4 | Совместимость Gradle × Spring Boot и согласование зависимости `jackson-databind` | **Закрыто**: Gradle 8.12.1, зависимость утверждена (CR-002, вариант A) |

## 2. Candidate changes / files

### Попытка 3 (текущая)

| Файл | Изменение |
| --- | --- |
| `src/test/java/…/JsonUtil.java` | Добавлен `parseStrict(byte[], Path)`: строгое декодирование UTF-8 (`CodingErrorAction.REPORT` для malformed и unmappable), любая ошибка получает префикс пути источника |
| `src/test/java/…/ReferencePairLoader.java` | `parse` делегирует в `JsonUtil.parseStrict` — нестрогое `new String(bytes, UTF_8)` удалено |
| `src/test/java/…/ManifestLoader.java` | `readTree` читает байты и разбирает через `parseStrict`, поэтому имя манифеста попадает в ошибки синтаксиса |
| `src/test/java/…/ReferencePairLoaderTest.java` | +3 теста: невалидный UTF-8 в actual, невалидный UTF-8 в request, манифест с синтаксической ошибкой называет файл |
| `specs/TASK-001/implementation.md` | Этот отчёт |

### Попытка 2 (вошла в candidate `0957e16`)

| Файл | Изменение |
| --- | --- |
| `gradle/wrapper/gradle-wrapper.properties` | Wrapper переведён на Gradle **8.12.1**; `distributionSha256Sum=8d97a97984f6cbd2b85fe4c60a743440a347544bf18818048e611f5288d46c94` |
| `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` | Перегенерированы `./gradlew wrapper --gradle-version 8.12.1` |
| `build.gradle` | Внешние пути `verification.manifest` / `verification.actual` зарегистрированы как входы задачи `test`; при заданном фактическом файле повторный запуск обязателен (`outputs.upToDateWhen { false }`) |
| `src/test/java/…/JsonUtil.java` | Читается ровно один JSON-документ: хвост после значения — ошибка, пустой документ — ошибка, позиция в сообщении |
| `src/test/java/…/ReferencePairLoader.java` | Ошибки разбора получают префикс пути к файлу-источнику (синтаксис и повтор имени поля) |
| `src/test/java/…/JsonUtilTest.java` | +3 теста: хвост, пустой документ, документ с окружающими пробелами |
| `src/test/java/…/ReferenceScenarioTest.java` | +3 теста: хвост во внешнем файле, синтаксическая ошибка с путём источника, перечитывание файла по тому же пути |
| `specs/TASK-001/change-request.md` | CR-002 на утверждение `jackson-databind` (утверждён владельцем) |
| `.gitignore` | Исключение `.idea/` |

Не изменялись: `reference/**`, `src/main/**` (не создавался), утверждённый SDD, защищённые пути.

## 3. Исправление замечания 1 (попытка 3) — строгое декодирование UTF-8

**Причина.** `new String(bytes, StandardCharsets.UTF_8)` — нестрогая операция: недопустимая последовательность заменяется на U+FFFD без ошибки. Если эталон законно содержит U+FFFD (например, в `title`), повреждённый файл с байтом `0xFF` в той же позиции декодируется в тот же символ и сравнение сообщает совпадение.

**Исправление.** В `JsonUtil` добавлен `parseStrict(byte[], Path)`:

```java
CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT);
```

`CharacterCodingException` превращается в `JsonException`, а `parseStrict` добавляет путь источника ко всем ошибкам — и декодирования, и разбора. `ReferencePairLoader.parse` и `ManifestLoader.readTree` переведены на этот метод; других мест с нестрогим чтением в `src/test/java` не осталось (проверено `grep` по `new String(` / `readString(` / `readAllBytes(`).

**TDD.** Сначала RED: тесты `rejectsActualFileWithInvalidUtf8` и `rejectsRequestFileWithInvalidUtf8` не компилировались (метода не было), затем после добавления метода падали на нестрогом поведении. После исправления — GREEN.

**Точный сценарий Reviewer воспроизведён** (синтетическая пара: `expected.title` содержит законно закодированный U+FFFD, `actual` — один байт `0xFF` в той же позиции):

```sh
./gradlew --offline test --tests '*SubmittedResultTest*' \
  -Dverification.manifest=/tmp/utf8-probe/manifest.json \
  -Dverification.actual=/tmp/utf8-probe/actual.json
# было: exit 0, ложное совпадение
# стало: exit 1,
#   JsonException: /tmp/utf8-probe/actual.json: Invalid UTF-8: java.nio.charset.MalformedInputException: Input length = 1
```

**Мутационная проверка.** `CodingErrorAction.REPORT` заменён на `REPLACE` — упали оба новых теста UTF-8. Правка откачена.

## 4. Исправление замечания 2 (попытка 3) — имя манифеста в ошибке

**Причина.** `ManifestLoader.readTree` пробрасывал `JsonException` от разбора без изменений, поэтому сообщение содержало только позицию парсера.

**Исправление.** `readTree` читает байты и вызывает `JsonUtil.parseStrict(bytes, path)`; ошибка чтения файла по-прежнему оборачивается отдельно.

**Проверка** (манифест с содержимым `{`):

```
JsonException: /tmp/utf8-probe/broken-manifest.json: Invalid JSON: Unexpected end-of-input:
  expected close marker for Object ... at line 1, column 2
```

**Мутационная проверка.** Возврат к `JsonUtil.parse(new String(...))` без префикса — упал тест `rejectsMalformedManifestAndNamesTheFile`. Правка откачена.

## 5. Исправление замечания 2 попытки 1 — читается ровно один JSON-документ

**Причина.** `ObjectMapper.readTree(String)` читает первое значение и не сообщает об оставшемся хвосте. Валидный массив с дописанным ` {}` проходил как совпадение.

**Исправление.** `JsonUtil.parse` работает через `createParser` и после чтения значения проверяет `parser.nextToken() != null`; пустой документ отвергается отдельно. Диагностика использует `getOriginalMessage()` и `JsonLocation`.

`ReferencePairLoader.parse(byte[], Path)` оборачивает разбор и добавляет префикс пути к файлу, поэтому синтаксические ошибки и повторы имён теперь несут тот же источник, что и ошибки формы.

**TDD.** Сначала RED:

- `JsonUtilTest.rejectsTrailingContentAfterTheDocument` — FAILED, `rejectsEmptyDocument` — FAILED;
- `ReferenceScenarioTest.rejectsActualFileWithTrailingContent`, `rejectsMalformedActualFileAndNamesTheSource`, `rejectsActualFileWithDuplicateFieldName` — FAILED (3 падения).

После исправления — GREEN.

## 6. Исправление замечания 1 попытки 1 — ложный UP-TO-DATE

**Причина.** Путь передавался через system property; содержимое внешнего файла не входило в snapshot входов задачи, поэтому Gradle считал `:test` актуальным.

**Исправление в `build.gradle`:**

```groovy
['verification.manifest', 'verification.actual'].each { name ->
    String value = System.getProperty(name)
    if (value) {
        systemProperty name, value
        inputs.file(value).withPropertyName(name).optional()
    }
}
if (System.getProperty('verification.actual')) {
    outputs.upToDateWhen { false }
}
```

Сделаны оба действия, которые допускал Reviewer: содержимое зарегистрировано как вход, и повторный запуск при подставленном файле обязателен.

**Регрессионный сценарий с тем же путём (воспроизводимый):**

```sh
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
cp reference/expected-results/result.json /tmp/rework-check.json
./gradlew --offline test --tests '*SubmittedResultTest*' -Dverification.actual=/tmp/rework-check.json
# → exit 0, BUILD SUCCESSFUL

# числовая мутация того же файла: первый "total": 445000 → 445000.01
./gradlew --offline test --tests '*SubmittedResultTest*' -Dverification.actual=/tmp/rework-check.json
# → exit 1, :test FAILED, диагностика $[0].total : number differs: expected 445000 but was 445000.01
```

Второй вызов выполнен **без** `--rerun-tasks` и дал `:test FAILED`, а не `UP-TO-DATE`. До исправления тот же вызов возвращал exit 0.

Дополнительно закреплено на уровне кода: `ReferenceScenarioTest.rereadsFileRewrittenAtTheSamePath` — файл читается дважды по одному пути, второе чтение обязано увидеть мутацию.

Инкрементальность без внешнего файла сохранена: повторный `./gradlew --offline test` без свойств даёт `:test UP-TO-DATE` (входы не менялись) — это корректно и не является ослаблением проверки.

## 7. Исправление замечания 4 попытки 1 — совместимость Gradle × Spring Boot

**Проблема.** Spring Boot 3.5 документирует поддержку Gradle 7.6.4+ / 8.4+; Gradle 9.3.1 был вне декларации.

**Решение.** Wrapper переведён на **Gradle 8.12.1** — последняя версия поддерживаемой ветки 8.x. Дистрибутив подготовлен для офлайн-режима (это разрешено планом: «Офлайн-прогон выполняется после подготовки локального дистрибутива Gradle»).

| Шаг | Результат |
| --- | --- |
| `curl https://services.gradle.org/distributions/gradle-8.12.1-bin.zip.sha256` | `8d97a97984f6cbd2b85fe4c60a743440a347544bf18818048e611f5288d46c94` |
| `sha256sum gradle-8.12.1-bin.zip` после загрузки | совпала с официальной |
| `./gradlew --version` | `Gradle 8.12.1`, Launcher JVM 21.0.5 Corretto |
| `./gradlew --offline clean build` | exit 0 |

Версии после rework: Spring Boot `3.5.11`, `io.spring.dependency-management` `1.1.7`, Gradle `8.12.1` (SHA-256 закреплён), JUnit Jupiter `5.12.2`, Jackson `2.19.4` (BOM).

**Остаток замечания 4** — согласование отдельного объявления `jackson-databind`. Проверено, что транзитивно зависимость **не приходит**: после временного удаления строки из `build.gradle` в графе `testRuntimeClasspath` нет ни одного артефакта `jackson`. По плану («Если для этого потребуется отдельная зависимость сверх согласованного стека, запросить её утверждение») оформлен **CR-002** в `specs/TASK-001/change-request.md` с тремя вариантами и рекомендацией утвердить зависимость.

**Решение получено.** Владелец утвердил вариант A (2026-12-03): `jackson-databind` 2.19.4 допущена как тестовая зависимость с версией из Boot BOM. Изменения в сборку не потребовались — текущее объявление уже соответствует утверждённому варианту. Границы: только test source set, версия не закрепляется вручную, при появлении `src/main` подключение пересматривается. Замечание 4 закрыто полностью.

## 8. Замечание 3 (границы candidate) — вне полномочий Implementer

Reviewer (попытки 1 и 2) обнаружил в диапазоне `base..candidate` изменения вне разрешённых планом путей: `.ai/project.md`, `.ai/backlog.md`, `README.md`, `docs/roadmap.md`, `.agents/skills/poc-next-task/`, `.koda/`, `.kodacli/`, `.idea/.gitignore`.

Это правки workflow-инфраструктуры, сделанные не Implementer'ом. Implementer не выполняет `git commit`, `reset`, `checkout` или `rebase` и не может изменить состав коммита; удаление чужих файлов также выходит за границы роли. Требуется решение владельца workflow: согласовать отдельный диапазон либо явно разрешить такой состав candidate. Реализация TASK-001 от этого решения не зависит и в перечисленные пути не вносила изменений. В попытке 3 в диапазон добавлены только `src/test/java/…/{JsonUtil,ManifestLoader,ReferencePairLoader,ReferencePairLoaderTest}.java` — все в разрешённых путях.

## 9. Commands, exit codes, actual results

| # | Команда | Exit | Результат |
| --- | --- | --- | --- |
| 1 | `python3 scripts/workflow.py check TASK-001` | 0 | `REWORK_REQUIRED` |
| 2 | `curl -sSL …/gradle-8.12.1-bin.zip.sha256` | 0 | официальная SHA-256 получена |
| 3 | `sha256sum gradle-8.12.1-bin.zip` | 0 | совпала с официальной |
| 4 | `./gradlew --version` | 0 | `Gradle 8.12.1` |
| 5 | `./gradlew wrapper --gradle-version 8.12.1 --distribution-type bin --gradle-distribution-sha256-sum …` | 0 | `BUILD SUCCESSFUL`, jar и скрипты обновлены |
| 6 | `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL`, 6 tasks executed |
| 7 | `./gradlew --offline test --rerun-tasks` | 0 | **55 тестов** (на момент попытки 2), 0 failures, 0 errors, 0 skipped (7 классов) |
| 8 | `./gradlew --offline -q dependencies --configuration testRuntimeClasspath` | 0 | `jackson-databind -> 2.19.4` (BOM) |
| 9 | тот же граф без строки jackson в `build.gradle` | 0 | ни одного артефакта `jackson` — транзитивно не приходит |
| 10 | Сценарий Reviewer: run 1 (копия эталона) | 0 | `BUILD SUCCESSFUL` |
| 11 | Сценарий Reviewer: run 2 (мутация по тому же пути, без `--rerun-tasks`) | 1 | `:test FAILED`, `$[0].total : number differs: expected 445000 but was 445000.01` |
| 12 | `./gradlew --offline test` повторно без свойств | 0 | `:test UP-TO-DATE` (корректно: входы не менялись) |
| 13 | `./gradlew --offline test --tests '*JsonUtilTest*' --rerun-tasks --info` | 0 | `Command: /home/maxim/.jdks/corretto-21.0.5/bin/java` |
| 14 | `sha256sum` четырёх файлов `reference/` | 0 | все совпали с манифестом |
| 15 | `git diff --check` | 2 | 2 предупреждения trailing whitespace в `gradlew.bat` (строки 73, 77) — CRLF обязателен для Windows-скрипта |
| 16 | `git -c core.whitespace=cr-at-eol diff --check` | 0 | чисто |
| 17 | `git status --porcelain -- reference/` | 0 | пусто — эталоны не изменены |
| 18 | `git status --porcelain` | 0 | Только разрешённые пути: `.gitignore`, `build.gradle`, `gradle/wrapper/gradle-wrapper.{jar,properties}`, `gradlew`, `gradlew.bat`, `src/test/java/…/{JsonUtil,JsonUtilTest,ReferencePairLoader,ReferenceScenarioTest}`, `specs/TASK-001/{change-request,implementation}.md`. `reference/` отсутствует — эталоны не изменены. `.idea/` исключён через `.gitignore` |
| 19 | `./gradlew --offline clean build` после фиксации решения по CR-002 | 0 | `BUILD SUCCESSFUL`; 55 тестов (на момент попытки 2), 0 failures. Изменение затронуло только `specs/TASK-001/*.md`, код не менялся |

### Попытка 3 (текущая)

| # | Команда | Exit | Результат |
| --- | --- | --- | --- |
| 20 | `python3 scripts/workflow.py check TASK-001` | 0 | `REWORK_REQUIRED` |
| 21 | `./gradlew --offline test --tests '*ReferencePairLoaderTest*'` до реализации | ≠0 | RED: `cannot find symbol: parseStrict` |
| 22 | `./gradlew --offline test` после реализации | 0 | `BUILD SUCCESSFUL` — GREEN |
| 23 | Подстановка: invalid UTF-8 в actual (сценарий Reviewer) | 1 | `JsonException: /tmp/utf8-probe/actual.json: Invalid UTF-8: java.nio.charset.MalformedInputException: Input length = 1`. До исправления было exit 0 |
| 24 | Подстановка: манифест с содержимым `{` | 1 | `JsonException: /tmp/utf8-probe/broken-manifest.json: Invalid JSON: Unexpected end-of-input … at line 1, column 2` — имя файла присутствует |
| 25 | Мутация `CodingErrorAction.REPORT` → `REPLACE` | ≠0 | Упали `rejectsActualFileWithInvalidUtf8` и `rejectsRequestFileWithInvalidUtf8`; правка откачена |
| 26 | Мутация: `ManifestLoader` без `parseStrict` | ≠0 | Упал `rejectsMalformedManifestAndNamesTheFile`; правка откачена |
| 27 | `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL`, 6 tasks executed |
| 28 | `./gradlew --offline test --rerun-tasks` | 0 | **58 тестов**, 0 failures, 0 errors, 0 skipped (7 классов) |
| 29 | Регрессия подстановок Reviewer (7 сценариев) | — | эквивалент — PASS(0); сумма +0.01, хвост, повтор имени, неверный `detail`, отсутствующий файл, invalid UTF-8 — все FAIL(1), как ожидалось |
| 30 | `sha256sum` четырёх файлов `reference/` | 0 | все совпали с манифестом |
| 31 | `git status --porcelain -- reference/` | 0 | пусто — эталоны не изменены |
| 32 | `git diff --check` | 0 | чисто (CRLF `gradlew.bat` уже в коммите) |
| 33 | `git -c core.whitespace=cr-at-eol diff --check` | 0 | чисто |
| 34 | `grep -rn "new String(\|readString(\|readAllBytes(" src/test/java/` | 0 | нестрогих чтений в загрузчиках не осталось: `readAllBytes` → `parseStrict`; `readString` только в тестовых fixtures |
| 35 | Независимые пробы `Comparator` (35 случаев, клиент вне JUnit) | 0 | `ALL PROBES PASSED` — см. раздел 9.1 |

### 9.1 Дополнительный аудит компаратора

Reviewer дважды обнаружил ложные совпадения, поэтому остальные компоненты проверены на дефекты того же класса независимо от JUnit. Проба — отдельный Java-клиент, скомпилированный против тестового classpath и вызывающий `JsonUtil.parse` + `Comparator.compare` напрямую; 35 случаев с заранее известным ожиданием.

| Группа | Проверено | Результат |
| --- | --- | --- |
| Точные числа | `1.0` = `1.00`, `1e2` = `100`, `0` = `0.0`; `441000` ≠ `441000.01`; `12345678901234567890.0000001` ≠ `…0000002` и = `…00000010` | все ожидаемые |
| Числовые строки | `"441000"` ≠ `441000` (type differs) | ожидаемо |
| Значения отсутствия | null ≠ отсутствие, null ≠ `0`, null ≠ `""`, `""` ≠ `0`, `0` ≠ `-1`, отсутствие ≠ `0`, null = null | все ожидаемые |
| Логические | `true` ≠ `1`, `true` ≠ `"true"`, `false` ≠ `0` | все ожидаемые |
| Объекты | порядок полей незначим, лишнее поле в любой стороне различается, вложенный порядок незначим | все ожидаемые |
| Массивы | порядок значим, кратность значима, усечение различается, пустые совпадают, пустой ≠ непустой | все ожидаемые |
| Строки | регистр значим, кириллица сравнивается точно, U+FFFD ≠ `?` | все ожидаемые |
| Корень | array ≠ object, number ≠ string | все ожидаемые |

Ложных совпадений не выявлено: `Comparator` сравнивает числа через `BigDecimal.compareTo`, различает типы до сравнения значений и обходит массивы по индексам до `Math.max` длин. Пробы — временный артефакт в `build/probe/`, в репозиторий не входят и удаляются при `clean`.

Известный пробел, не являющийся дефектом: `Harness` проверяет SHA-256 только `request` и `expected`. Хеши `inputs` (снимок дерева, SQL-определение) фиксируются манифестом и сверяются Reviewer'ом вручную (`sha256sum`), но самим harness не проверяются — план требует проверки «хэшей эталонных файлов» пары, и это выполнено. Расширение на `inputs` не делалось, чтобы не выходить за scope задачи.

Распределение тестов (попытка 3):

```
12  ComparatorTest            (baseline)
 6  JsonUtilTest              (3 baseline + 3 из попытки 2)
 4  ManifestLoaderTest        (2 baseline + 2 из попытки 1)
 6  ReferencePairLoaderTest   (3 baseline + 3 новых в попытке 3)
21  ReferenceScenarioTest     (18 из попытки 1 + 3 из попытки 2)
 8  RequestContractTest       (из попытки 1)
 1  SubmittedResultTest       (из попытки 1)
58  итого, 0 failures / 0 errors / 0 skipped
```

## 10. AC evidence

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | **PASS** | Офлайн-сборка и тесты на Corretto 21.0.5 (команды 27, 28). Gradle 8.12.1 — документированно поддерживаемая ветка для Spring Boot 3.5, SHA-256 дистрибутива закреплена и сверена. Состав зависимостей: `spring-boot-starter-test` + утверждённая `jackson-databind` (CR-002, вариант A) |
| AC-002 | **PASS** | Хеши четырёх файлов совпали (команда 30); `reference/` не изменён (команда 31); 254 / 254 / 738 подтверждены независимым парсером |
| AC-003 | **PASS** | Эквивалентный внешний файл принят (команда 29). Отвергаются: хвост после документа, пустой документ, неверный корневой тип, неверный `detail`, повтор имени поля, отсутствующий файл, **невалидный UTF-8** (команда 23). Все ошибки содержат путь источника — включая синтаксические ошибки actual-файла и **манифеста** (команда 24). Изменённый файл по прежнему пути обнаруживается без `--rerun-tasks` |
| AC-004 | **PASS** | Мутации денег, срока и даты обнаруживаются; `$[0].total` в диагностике. Точная десятичная арифметика и различение null / отсутствия / 0 / строки / -1 покрыты тестами |
| AC-005 | **PASS** | Мутации состава, кратности и порядка обнаруживаются; совпадающие повторы проходят |
| AC-006 | **PASS** | Манифест и отчёт разделяют покрытие сохранённой выдачи и воспроизводимость SQL; синтетические примеры помечены (раздел 12) |

## 11. Отклонения от плана

| # | Отклонение | Обоснование | Влияние |
| --- | --- | --- | --- |
| 1 | Gradle понижен с 9.3.1 до 8.12.1 | Требование Reviewer: документированно поддерживаемое сочетание. План разрешает подготовку локального дистрибутива для офлайн-прогона | `gradlew`, `gradlew.bat`, `gradle/wrapper/**` перегенерированы; все команды в плане остались применимы |
| 2 | Дистрибутив Gradle 8.12.1 загружен в локальный кэш Wrapper | Офлайн-кэш содержал только `.part` (незавершённая загрузка); без дистрибутива офлайн-сборка невозможна | Локальная среда подготовки; в репозиторий попадает только `distributionUrl` + SHA-256 |
| 3 | Зависимость `jackson-databind` объявлена явно | Транзитивно не приходит; требуется для AC-003 / AC-004 | Утверждена владельцем по CR-002 (вариант A) |
| 4 | `outputs.upToDateWhen { false }` при заданном `verification.actual` | Отключает инкрементальность только для режима подстановки внешнего файла | Обычный прогон остаётся инкрементальным |
| 5 | Чтение файлов переведено на `Files.readAllBytes` + строгое декодирование вместо `Files.readString` / `new String(bytes, UTF_8)` | `Files.readString` бросает `MalformedInputException`, но `new String` — нет; единый путь нужен, чтобы и ошибка декодирования, и ошибка разбора содержали путь файла | Все загрузчики используют `JsonUtil.parseStrict`; поведение на валидном UTF-8 не изменилось |

## 12. Пометка синтетических примеров

- **Реальные данные:** `referenceMatchesItself`, `reformattedReferenceStillMatches`, `rereadsFileRewrittenAtTheSamePath` (первая половина), `SubmittedResultTest` без свойств.
- **Синтетические мутации от сохранённой выдачи** (пишутся в `build/reference-mutations/` и `@TempDir`): тесты мутаций денег, сроков, дат, состава, кратности, порядка, хвоста, пустого документа, ошибок формы, невалидного UTF-8, повреждённого манифеста.
- **Синтетические малые примеры:** весь `ComparatorTest`, `JsonUtilTest`.
- **Негативные манифесты:** `invalid-missing-field.json`, `invalid-missing-inputs.json`, `tampered-hash.json`, `missing-file.json`, а также создаваемый в `@TempDir` `broken-manifest.json`.

## 13. Известные ограничения

1. `git diff --check` без опций возвращал 2 из-за CRLF в `gradlew.bat`; после коммита попытки 2 проверка в рабочем дереве чистая, но на полном диапазоне `base..candidate` предупреждения сохранятся — с `core.whitespace=cr-at-eol` проверка чистая.
2. Инкрементальность `:test` намеренно отключена при подстановке внешнего файла; это осознанная плата за отсутствие ложных успехов.
3. Дистрибутив Gradle 8.12.1 теперь обязателен для офлайн-сборки; на другой машине его нужно подготовить тем же способом.
4. Порядок элементов массива сравнивается строго по требованию спецификации; гарантия SQL-порядка не доказана (см. раздел 14).
5. `jackson-databind` утверждена только для test source set; при появлении `src/main` подключение пересматривается.
6. Строгая UTF-8-проверка применяется к файлам, читаемым harness (request, expected, actual, манифест). Тестовые fixtures внутри JUnit по-прежнему пишутся через `Files.writeString`, что для них достаточно.
7. `CharsetDecoder` создаётся на каждый вызов; для объёмов TASK-001 (файл 1.4 МБ) это не является узким местом и не оптимизировалось.

## 14. Нерешённые вопросы

| Вопрос | Кому | Что нужно |
| --- | --- | --- |
| Состав candidate вне разрешённых путей (`.ai/project.md`, `.ai/backlog.md`, `README.md`, `docs/roadmap.md`, `.agents/skills/poc-next-task/`, `.koda/`, `.kodacli/`, `.idea/.gitignore`) | Владелец workflow | Согласовать отдельный диапазон либо разрешить состав |
| Происхождение снимка `prc_rate_tree` | Владелец | Метаданные создания CSV |
| Дата и часовой пояс SQL-прогона | Владелец | Фактические значения |
| Пустая выдача, другие режимы клиента, равные ранги, отсутствующие операции | Владелец | Дополнительные пары «запрос + результат» |
| Гарантия SQL-порядка между запусками | Владелец / Architect | Подтверждение или правило |

## 15. Outcome

**COMPLETED** — все замечания, назначенные Implementer'у в обоих раундах ревью, закрыты.

Попытка 3 (review attempt 2):

1. **Замечание 1, блокирующий** (нестрогая UTF-8-декодировка, ложное совпадение при байте `0xFF`) — исправлено строгим `CharsetDecoder` с `CodingErrorAction.REPORT`; точный сценарий Reviewer воспроизведён (exit 0 → exit 1 с именем файла), покрыт двумя тестами и мутационной проверкой.
2. **Замечание 2, значимый** (ошибка манифеста без имени файла) — исправлено переводом `ManifestLoader.readTree` на `parseStrict`; покрыто тестом и мутационной проверкой.

Попытка 2 (review attempt 1):

3. **Замечание 1** (ложный UP-TO-DATE) — исправлено регистрацией входов задачи и обязательным повтором при подставленном файле; подтверждено Reviewer'ом (AC-004 PASS).
4. **Замечание 2** (хвост JSON, потеря пути источника для actual) — исправлено.
5. **Замечание 4** (совместимость и зависимость) — закрыто: Gradle 8.12.1, `jackson-databind` утверждена (CR-002, вариант A).

AC-001…AC-006 подтверждены: **58 тестов**, 0 падений, офлайн-сборка exit 0, регрессия всех 7 подстановок Reviewer даёт ожидаемые коды.

Единственный незакрытый пункт — **замечание 3** (границы candidate), и он не является дефектом реализации: изменения `.ai/project.md`, `README.md`, `docs/roadmap.md`, skills и `.idea/` внесены не Implementer'ом и попадают в коммит, который формирует человек. Implementer не выполняет `git commit` и не может изменить состав диапазона; согласование требуется от владельца workflow.

Отчёт готов к независимому ревью. Повторную приёмку, независимое ревью и утверждение задачи Implementer не выполняет.
