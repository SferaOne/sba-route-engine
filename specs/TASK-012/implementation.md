# Implementation report — TASK-012 (rework after review attempt 1)

## Candidate changes / files

Base: `2ebf1a9b087653da9f8ffd66356d5aeed3b5b748`. Кандидат попытки 1: `3219f69a6909826f2ce49cdc9137cc33fdfddb66`; ревью попытки 1 — `REWORK_REQUIRED`. Доработка находится в рабочем дереве поверх `6bb8077` (коммит `TASK-012 Rework` содержит только `review.md` и `status.json`). Коммит и `submit` выполняет человек.

| Путь | Изменение |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/RouteEngineCli.java` | Новая точка входа: разбор CLI, загрузка и проверка properties-манифеста, сборка штатного `JointSearchOrchestrator`, UTF-8 TSV, коды выхода 0/1/2. В доработке: проверка ошибки записи stdout, контекст манифеста при ошибке разбора properties, запрет абсолютного `<role>.path` |
| `build.gradle` | `Main-Class: com.sba.routeengine.search.RouteEngineCli` в обычном JAR; `test` зависит от `jar` и получает путь к JAR через `task012.jar` |
| `src/test/java/com/sba/routeengine/search/Task012TsvTest.java` | 6 проверок: заголовок/пустой результат, порядок полей, числовая сортировка операций, `null` и `0` внешнего пункта, разбор аргументов, код 2 |
| `src/test/java/com/sba/routeengine/search/Task012ManifestTest.java` | 2 проверки: независимые SHA-256 и логические строки восьми ролей, параметры снимка, целостность эталона |
| `src/test/java/com/sba/routeengine/search/Task012CliProcessTest.java` | 10 процессных проверок упакованного JAR: эталон TASK-010, пустая выдача, аргументы, испорченные SHA/строки, отсутствующая роль/манифест, ошибка записи stdout, ошибка разбора properties, абсолютный `<role>.path` |
| `src/test/resources/task-012/snapshot.properties` | Манифест контрольного снимка TASK-004 (Java properties) |
| `src/test/resources/task-012/expected.tsv` | Эталон CLI: заголовок и 330 строк, получен отдельной пробой на `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09` |
| `src/test/resources/task-012/reference.properties` | Источник, запрос, число строк и SHA-256 эталона |
| `specs/TASK-012/implementation.md` | Этот отчёт |

### Доработка по замечаниям ревью

1. **P1 · запись TSV.** После `print` и `flush` `RouteEngineCli.run` проверяет `out.checkError()`; при отказе приёмника пишет `stdout: cannot write the TSV result` в stderr и возвращает `1`. Добавлен сквозной тест `stdoutWriteFailureReturnsOneAndReportsStdout` с перенаправлением stdout в `/dev/full`.
2. **P2 · разбор properties.** `Properties.load` обёрнут в `catch (IllegalArgumentException)`: диагностика теперь `manifest <путь>: cannot parse: <причина>`. Добавлен тест `malformedPropertiesReturnsOneWithManifestContext` (строка `bad=\uZZZZ` в копии манифеста).
3. **P2 · относительный путь роли.** `<role>.path` разбирается через `Path.of`; абсолютный путь отклоняется с сообщением `manifest <путь>: property <role>.path: expected a path relative to the manifest directory, got '<путь>'`. Тест `absoluteRolePathReturnsOneWithPropertyName`; копии манифеста в процессных тестах теперь ссылаются на CSV относительными путями из временного каталога.

Новые файлы не меняют существующие поисковые классы, принятые тесты, `reference/`, зависимости, `gradle/`, `settings.gradle` и `gradlew`. Защищённые пути:

- `git diff --name-status HEAD -- src/main/java/com/sba/routeengine/search` → изменён только `RouteEngineCli.java` (разрешённый путь задачи); остальные классы поиска не изменены.
- `git diff --name-status HEAD -- src/test/java` → изменён только `Task012CliProcessTest.java`; принятые тесты не изменены.
- `git diff --name-status HEAD -- reference src/test/resources/task-004 src/test/resources/task-003 src/test/resources/task-002 src/test/resources/manifests gradle settings.gradle gradlew gradlew.bat gradle.properties` → пусто.
- `git diff --name-status HEAD -- specs/TASK-001 specs/TASK-002 specs/TASK-003 specs/TASK-004 specs/TASK-006 specs/TASK-007 specs/TASK-008 specs/TASK-009 specs/TASK-010` → пусто.
- `git status --porcelain` → `RouteEngineCli.java`, `Task012CliProcessTest.java`, `specs/TASK-012/implementation.md` (этот отчёт) и `specs/TASK-012/status.json`; последний переключён `workflow.py check` (`READY_FOR_REVIEW` → `REWORK_REQUIRED`), Implementer его не редактировал.
- `git diff --check` → exit 0.

## Commands, exit codes, actual results

Окружение: `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`, `PATH="$JAVA_HOME/bin:$PATH"`. Алиас `tk-check` в shell не используется; выполнен `python3 "$HOME/.workflow/workflow.py"`. Артефакты: `/tmp/sba-task012.rework`, baseline-клон `/tmp/sba-task012.base-clone`.

| Команда | Exit | Фактический результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-012` | 0 | `REWORK_REQUIRED` |
| `python3 "$HOME/.workflow/workflow.py" check TASK-010` | 0 | `ACCEPTED` |
| `java -version` | 0 | OpenJDK Corretto 21.0.5.11.1 LTS |
| baseline: `git clone` + `git checkout 2ebf1a9`, затем `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 54s`; 32 набора, 231 тест, 0 отказов/ошибок/пропусков |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 1m 3s`; 35 наборов, 249 тестов, 0 отказов/ошибок/пропусков |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task012*Test' --rerun-tasks` | 0 | `BUILD SUCCESSFUL`; 3 набора, 18 тестов, 0 отказов/ошибок/пропусков |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 1m 39s`; 35 наборов, 249 тестов, 0 отказов/ошибок/пропусков |
| `sha256sum build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar` (финальная сборка) | 0 | `f73584c43defd570268d64d915af37f8d59d041a4897a6f0f5a978201214c2fb` |
| `unzip -p ... META-INF/MANIFEST.MF` | 0 | `Manifest-Version: 1.0`, `Main-Class: com.sba.routeengine.search.RouteEngineCli` |
| `java -jar <abs-jar> --manifest <abs-manifest> --from 2 --to 72 --unit-type 8` из `/tmp` | 0 | 30 788 байт, stderr пуст; SHA-256 `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`; побайтно равен `expected.tsv` |
| `git diff --check` | 0 | пробельных ошибок нет |

JUnit XML: baseline 32 набора / 231 тест; candidate 35 наборов / 249 тестов, 0 отказов/ошибок/пропусков. Все 231 имя baseline присутствуют в candidate (`missing_baseline_names=[]`); добавлены 18 тестов `Task012*Test` (15 прежних и 3 новых). `system-out` всех 32 принятых наборов побайтно совпал (`system_out_diffs=[]`). Сводка: `/tmp/sba-task012.rework/junit-summary.json`. Проверено, что `src/main`, `reference` и `build.gradle` базы `2ebf1a9` совпадают с принятым TASK-010 `ed76e66` (`git diff --stat 2ebf1a9 ed76e66 -- src/main reference build.gradle` пуст).

Примечания к методике:

- Baseline воспроизведён в локальном клоне на `2ebf1a9`, потому что `git archive` без `.git` не проходит принятый `Task008EnvironmentTest` (тест читает Git-ревизию); в клоне все 231 тест проходят.
- SHA-256 JAR зависит от временных меток записей ZIP и меняется между сборками; в отчёте зафиксирован SHA артефакта финальной команды `clean build`, на котором выполнены пробы.

### Манифест и параметры снимка

Точные имена полей (Java properties, пути относительно каталога манифеста): `buildMoment`, `dropOffDeliveryType`, `agentChartererId`, `fullNakCharterers` (список через запятую, пустое значение допустимо), `missingColumns.clientId`, `missingColumns.isAgent`, `missingColumns.conditionId`, `referenceDirectories.complete`, для каждой роли из `direct`, `endtoend`, `car`, `sea`, `rail`, `dropoff`, `socsea`, `rent` — `<role>.path`, `<role>.sha256`, `<role>.rows`.

SHA-256 `snapshot.properties`: `807c0f4deba33c1825a619bdb51efb463de63b0ba576b44f2a2d1b5c55142327`.

| Параметр | Значение |
| --- | --- |
| `buildMoment` | `2024-04-05T00:00:00+03:00` |
| `dropOffDeliveryType` | `259` |
| `agentChartererId` | `8332` |
| `fullNakCharterers` | пустой список |
| `missingColumns.clientId` / `isAgent` / `conditionId` | `0` / `false` / `0` |
| `referenceDirectories.complete` | `true` (контролируемое допущение; `false` отклоняется как неподдерживаемое для снимка без справочников) |

| Роль | Логических строк | SHA-256 |
| --- | ---: | --- |
| `direct` | 43623 | `a97bbcb43cb42e14ba635852e02ccaec29dc9e53f5fa714c93172edcee932078` |
| `endtoend` | 39900 | `fa166a7223a8e1d879e9ac1b9b45f3c4a52a5e731f23a24911d910df33d158fe` |
| `car` | 4206 | `8827e4d648af9aef5a39864ce327d59379311e63c68f746ea664f3f76cd11565` |
| `sea` | 191270 | `97165415d626faa2ca21899c670e08ab1fd6bc892301f7fc1011e80baab81115` |
| `rail` | 16779 | `6db18bb359447819d5b51e2fedffbfc272afdd0d030a6986c81061f55c6fc11d` |
| `dropoff` | 22784 | `eafba17ea412b0619372e24f4dd4c390f65629ab4112c6e35a46591407971a27` |
| `socsea` | 60327 | `b43fdfdd0fd2887266c8afa694a7703fd54ef23bc0cf94471d47f1a6a68e7012` |
| `rent` | 110716 | `2ea7338fb7793c270af4dab1062db41d5d629be9f3990da19cff99b03244e88e` |

### Эталон TASK-010

- Источник: `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09`; отдельная проба на его классах, не использующая `RouteEngineCli`, печатает TSV штатным `JointSearchOrchestrator.search`.
- `expected.tsv`: 331 строка, SHA-256 `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`; разбиение топологий 58/139/121/10/2.
- `reference.properties` SHA-256: `e8569db78709aa20a4615fdde2ef3af35b072d8b6624ffcffac15198e1321304`.
- Команды воспроизведения для TASK-011:

```bash
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew --offline clean build
java -jar build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar \
  --manifest src/test/resources/task-012/snapshot.properties \
  --from 2 --to 72 --unit-type 8 > /tmp/task012.tsv
sha256sum /tmp/task012.tsv
# 53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8
```

Из другого текущего каталога передать абсолютные пути к JAR и к `snapshot.properties`.

### Отрицательные и граничные пробы (финальный JAR)

Копии манифеста лежат во временном каталоге и ссылаются на CSV относительными путями.

| Проба | Exit | stdout | stderr |
| --- | ---: | --- | --- |
| штатный запрос 2 → 72, оборудование 8 | 0 | 331 строка, SHA `53921a55...` | пусто |
| stdout перенаправлен в `/dev/full` | 1 | — (приёмник отверг) | `stdout: cannot write the TSV result` |
| в копию добавлено `bad=\uZZZZ` | 1 | пусто | `manifest <copy>: cannot parse: Malformed \uxxxx encoding.` |
| `direct.path` заменён на абсолютный | 1 | пусто | `manifest <copy>: property direct.path: expected a path relative to the manifest directory, got '<abs>'` |
| `direct.sha256` изменён на 64 нуля | 1 | пусто | `manifest <copy>: role direct: <csv>: SHA-256 mismatch, expected 0000..., got a97bbc...` |
| `direct.rows=1` | 1 | пусто | `manifest <copy>: role direct: rows expected 1, got 43623` |
| удалены `car.path/sha256/rows` | 1 | пусто | `manifest <copy>: missing required property car.path` |
| `--from abc` | 2 | пусто | `argument error: argument --from: expected an integer, got 'abc'` |
| запрос без кандидатов `--from 2147483647` | 0 | только заголовок (88 байт с `\n`) | пусто |

## AC evidence (passed / failed / not verified)

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | PASSED | Офлайн `./gradlew --offline clean build` собрал `build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar` (SHA-256 `f73584c4...`). JAR запущен отдельным процессом Java 21 из `/tmp` с абсолютными путями: exit 0, 30 788 байт UTF-8 TSV, stderr пуст; `META-INF/MANIFEST.MF` содержит `Main-Class`, `javap` подтверждает `public static void main(String[])`. **Замечание P1 закрыто:** при stdout в `/dev/full` процесс вернул exit 1 и `stdout: cannot write the TSV result` в stderr; сквозной тест `stdoutWriteFailureReturnsOneAndReportsStdout` проходит. |
| AC-002 | PASSED | `Task012ManifestTest` независимо пересчитал SHA-256 и логические строки всех восьми ролей и сверил с `task-004/sources.json` и манифестом; параметры снимка и `MissingColumns` сверены, `--from-ext-id` даёт `null` при отсутствии и `0` при явном значении. **Замечание P2 (разбор properties) закрыто:** ошибка разбора теперь содержит путь манифеста и причину, тест и ручная проба подтверждают. **Замечание P2 (абсолютный путь) закрыто:** абсолютный `<role>.path` отклоняется с именем свойства и словом `relative`, тест и ручная проба подтверждают; копии манифеста в тестах используют относительные ссылки. Испорченные SHA/строки, отсутствующая роль/манифест и ошибочный аргумент дают коды 1/2, stderr и пустой stdout. |
| AC-003 | PASSED | `Task012CliProcessTest.jarMatchesTask010ReferenceFromAnotherDirectory` сравнивает мультимножество TSV с `expected.tsv`: 330 строк, 330 уникальных ключей, 9 колонок, `placeTo=72`, разбиение топологий 952=10, 519=2, 215→214=139, 995→214=121, 215→1222=58. Независимый Python-разбор подтвердил SHA-256 `53921a55...`; структурный срез TASK-006/007: 253 ключа `client_id=0`, 735 деталей, все 253 ключа в выдаче, 77 ключей вне среза включая `4ba60002d85ccb7d3c63a3ad7ad51ac2`. Пустой запрос — код 0 и только заголовок. |
| AC-004 | PASSED | Baseline на `2ebf1a9`: 32 набора, 231 тест, 0 отказов. Candidate: 35 наборов, 249 тестов, 0 отказов/ошибок/пропусков; все 231 принятых имени сохранены, `system-out` 32 наборов совпал. Защищённые пути не изменены (см. выше), `git diff --check` exit 0. Зафиксированы версия Java, SHA JAR, SHA манифеста/эталона, параметры и восемь SHA снимка, команды воспроизведения. |

## Deviations / CR / blockers

- Тест отказа stdout использует JUnit `assumeTrue(Files.exists(/dev/full))`; в этом Linux-окружении `/dev/full` есть, проба выполнена и тестом, и вручную.
- `RouteEngineCli` отклоняет `referenceDirectories.complete=false`: в контролируемом снимке нет справочных таблиц; поле задаётся явно в манифесте.
- SHA-256 JAR не воспроизводим побайтно между сборками из-за временных меток ZIP; фиксируется SHA конкретной финальной сборки.
- Baseline для сравнения имён воспроизведён в локальном клоне `2ebf1a9`, так как `git archive` без `.git` не проходит `Task008EnvironmentTest`.
- Алиас `tk-check` в shell отсутствует; использован `python3 "$HOME/.workflow/workflow.py"` по `AGENTS.md`.
- Противоречий между утверждёнными документами и контрактами не обнаружено; `change-request.md` не создавался.
- Коммит, `submit`, `approve` и изменение `status.json` Implementer не выполнял.

Outcome: COMPLETED
