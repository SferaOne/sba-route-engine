# Implementation report — TASK-012

## Candidate changes / files

Base: `2ebf1a9b087653da9f8ffd66356d5aeed3b5b748` (`HEAD`, workflow status `APPROVED`).
Изменения находятся в рабочем дереве; коммит и `submit` выполняет человек. `status.json` изменён workflow при `approve` и Implementer не редактировался.

| Путь | Изменение |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/RouteEngineCli.java` | Новая точка входа: разбор CLI, загрузка и проверка properties-манифеста, сборка штатного `JointSearchOrchestrator`, UTF-8 TSV, коды выхода 0/1/2 |
| `build.gradle` | `Main-Class: com.sba.routeengine.search.RouteEngineCli` в обычном JAR; `test` зависит от `jar` и получает путь к JAR через `task012.jar` |
| `src/test/java/com/sba/routeengine/search/Task012TsvTest.java` | 6 проверок: заголовок/пустой результат, порядок полей, числовая сортировка операций, `null` и `0` внешнего пункта, разбор аргументов, код 2 |
| `src/test/java/com/sba/routeengine/search/Task012ManifestTest.java` | 2 проверки: независимые SHA-256 и логические строки восьми ролей, параметры снимка, целостность эталона |
| `src/test/java/com/sba/routeengine/search/Task012CliProcessTest.java` | 7 процессных проверок упакованного JAR: эталон TASK-010, пустая выдача, аргументы, испорченные SHA/строки, отсутствующая роль/манифест |
| `src/test/resources/task-012/snapshot.properties` | Манифест контрольного снимка TASK-004 (Java properties) |
| `src/test/resources/task-012/expected.tsv` | Эталон CLI: заголовок и 330 строк, получен отдельной пробой на `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09` |
| `src/test/resources/task-012/reference.properties` | Источник, запрос, число строк и SHA-256 эталона |
| `specs/TASK-012/implementation.md` | Этот отчёт |

Новые файлы не меняют существующие поисковые классы, принятые тесты, `reference/`, зависимости, `gradle/`, `settings.gradle` и `gradlew`. Проверки защищённых путей:

- `git diff --name-status HEAD -- src/main/java/com/sba/routeengine/search` → только новый untracked `RouteEngineCli.java` в `git status`; отслеживаемые файлы не изменены.
- `git diff --name-status HEAD -- src/test/java` → пусто (изменённых принятых тестов нет; новые тесты untracked).
- `git diff --name-status HEAD -- reference src/test/resources/task-004 src/test/resources/task-003 src/test/resources/task-002 src/test/resources/manifests gradle settings.gradle gradlew gradlew.bat` → пусто.
- `git diff --name-status HEAD -- specs/TASK-001 specs/TASK-002 specs/TASK-003 specs/TASK-004 specs/TASK-006 specs/TASK-007 specs/TASK-008 specs/TASK-009 specs/TASK-010` → пусто.
- `git diff --stat HEAD` → `build.gradle` (12 строк) и `specs/TASK-012/status.json` (изменён workflow, не Implementer).
- `git diff --check` → exit 0.

## Commands, exit codes, actual results

Окружение: `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`, `PATH="$JAVA_HOME/bin:$PATH"`.
Алиас `tk-check` в shell не использовался; выполнен предписанный `python3 "$HOME/.workflow/workflow.py"`.
Артефакты: baseline `/tmp/sba-task012.baseline`; candidate `/tmp/sba-task012.candidate`; эталонная проба `/tmp/task012-probe` и `/tmp/sba-task012-ref`.

| Команда | Exit | Фактический результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-012` | 0 | `APPROVED` |
| `python3 "$HOME/.workflow/workflow.py" check TASK-010` | 0 | `ACCEPTED` |
| `java -version` | 0 | OpenJDK Corretto 21.0.5.11.1 LTS |
| baseline `./gradlew --offline test --rerun-tasks` (до изменений) | 0 | 32 набора, 231 тест, 0 отказов/ошибок/пропусков |
| `./gradlew --offline clean build` | 0 | `BUILD SUCCESSFUL in 1m 4s`; 35 наборов, 246 тестов, 0 отказов/ошибок/пропусков |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task012*Test' --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 12s`; 3 набора, 15 тестов, 0 отказов/ошибок/пропусков |
| `./gradlew --offline test --rerun-tasks` | 0 | `BUILD SUCCESSFUL in 1m 10s`; 35 наборов, 246 тестов, 0 отказов/ошибок/пропусков |
| `sha256sum build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar` | 0 | `b0b6f1ffbc4cc63fd973bbcf92318a4ec45cd898ae4aeb3205ae3356d6959479` |
| `unzip -p ... META-INF/MANIFEST.MF` | 0 | `Manifest-Version: 1.0`, `Main-Class: com.sba.routeengine.search.RouteEngineCli` |
| `java -jar build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar --manifest src/test/resources/task-012/snapshot.properties --from 2 --to 72 --unit-type 8` | 0 | 331 строка (заголовок + 330), stderr 0 байт |
| та же команда из `/tmp` с абсолютными путями к JAR и манифесту | 0 | 331 строка, stderr 0 байт; вывод побайтно совпал с запуском из корня, SHA-256 `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8` |
| `javap -classpath build/classes/java/main -public com.sba.routeengine.search.RouteEngineCli` | 0 | `public final class ...`, `public static void main(java.lang.String[])` |
| `git diff --check` | 0 | пробельных ошибок нет |

JUnit XML: baseline 32 набора / 231 тест; candidate 35 наборов / 246 тестов, 0 отказов/ошибок/пропусков. Все 231 имя baseline присутствуют в candidate (`missing_baseline_names=[]`); добавлены 15 тестов `Task012*Test`. `system-out` всех 32 принятых наборов побайтно совпал с baseline (`system_out_diffs=[]`). Сводка: `/tmp/sba-task012.candidate/junit-summary.json`.

### Манифест и параметры снимка

Точные имена полей (Java properties, пути относительно каталога манифеста):
`buildMoment`, `dropOffDeliveryType`, `agentChartererId`, `fullNakCharterers` (список через запятую, пустое значение допустимо), `missingColumns.clientId`, `missingColumns.isAgent`, `missingColumns.conditionId`, `referenceDirectories.complete`, для каждой роли из `direct`, `endtoend`, `car`, `sea`, `rail`, `dropoff`, `socsea`, `rent` — `<role>.path`, `<role>.sha256`, `<role>.rows`. Пример — `src/test/resources/task-012/snapshot.properties`.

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

### Эталон TASK-011

- Источник: `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09`, классы получены через `git archive ed76e662... | tar -x -C /tmp/sba-task012-ref` и `./gradlew --offline classes` (exit 0).
- Отдельная проба `/tmp/task012-probe/src/com/sba/routeengine/search/Task012ReferenceProbe.java` не использует `RouteEngineCli`: разбирает манифест, вызывает штатный `JointSearchOrchestrator.search` на классах TASK-010 и сама печатает TSV. Команда: `javac --release 21 -cp /tmp/sba-task012-ref/build/classes/java/main -d /tmp/task012-probe/classes .../Task012ReferenceProbe.java`; `java -cp /tmp/task012-probe/classes:/tmp/sba-task012-ref/build/classes/java/main com.sba.routeengine.search.Task012ReferenceProbe "$MANIFEST_ABS" 2 72 8 > expected.tsv`. Получено 331 строка, SHA-256 `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`, разбиение топологий 58/139/121/10/2.
- `expected.tsv` SHA-256: `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`.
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

### Отрицательные пробы

Пробы выполнены тестами `Task012CliProcessTest` и отдельно на копиях манифеста в `/tmp`:

| Проба | Exit | stdout | stderr (сейчас) |
| --- | ---: | --- | --- |
| `--from abc` | 2 | пусто | `argument error: argument --from: expected an integer, got 'abc'` |
| `direct.sha256` изменён на 64 нуля | 1 | пусто | `manifest <copy>: role direct: <csv>: SHA-256 mismatch, expected 0000..., got a97bbc...` |
| `direct.rows=1` | 1 | пусто | `manifest <copy>: role direct: rows expected 1, got 43623` |
| удалены `car.path/sha256/rows` | 1 | пусто | `manifest <copy>: missing required property car.path` |
| несуществующий манифест | 1 | пусто | `manifest <path>: cannot read: ...` (JUnit) |
| запрос без кандидатов `--from 2147483647 --to 72 --unit-type 8` | 0 | только заголовок (88 байт с `\n`) | пусто |
| `--from-ext-id 0` вместо отсутствующего | 0 | 0 строк данных (отличается от 330 для `null`) | пусто |
| копия с `buildMoment=2024-05-15T00:00:00+03:00` | 0 | 0 строк данных (отличается от 330) | пусто |

## AC evidence (passed / failed / not verified)

| AC | Результат | Доказательство |
| --- | --- | --- |
| AC-001 | PASSED | Офлайн `./gradlew --offline clean build` собрал `build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar` (SHA-256 `b0b6f1ffbc4cc63fd973bbcf92318a4ec45cd898ae4aeb3205ae3356d6959479`). JAR запущен отдельным процессом Java 21 (Corretto 21.0.5.11.1) из `/tmp` с абсолютными путями к JAR и манифесту: exit 0, 331 строка UTF-8 TSV, stderr пуст. `META-INF/MANIFEST.MF` содержит `Main-Class: com.sba.routeengine.search.RouteEngineCli`; `javap` подтверждает публичный `main(String[])`, поэтому класс доступен как Application в IDEA. Запуск из корня проекта по команде плана дал тот же вывод. |
| AC-002 | PASSED | `Task012ManifestTest` независимо пересчитал SHA-256 (`Task004Csv.sha256`) и логические строки (`Task004Csv.count`) всех восьми ролей и сверил с `task-004/sources.json` и манифестом; параметры `buildMoment`, `dropOffDeliveryType`, `agentChartererId`, `fullNakCharterers`, `MissingColumns` и `referenceDirectories.complete` сверены с манифестом. `Task012TsvTest` подтверждает `SearchRequest` с `placeFromExtId=null` при отсутствии аргумента и `0` при `--from-ext-id 0`. Отрицательные пробы на копиях (SHA, строки, отсутствующая роль, отсутствующий манифест, ошибочный аргумент) дали ожидаемые коды 1/2, диагностику в stderr и пустой stdout; см. таблицу выше. Замена `buildMoment` и `--from-ext-id 0` изменили выдачу относительно эталона, подтверждая перенос параметров. |
| AC-003 | PASSED | `Task012CliProcessTest.jarMatchesTask010ReferenceFromAnotherDirectory` запускает JAR из другой директории и сравнивает мультимножество строк TSV с `expected.tsv` (эталон отдельной пробы TASK-010): 330 строк, 330 уникальных ключей, все 9 колонок присутствуют, `placeTo=72`. Независимый Python-разбор подтвердил равенство мультимножества и SHA-256 вывода `53921a55...`; разбиение топологий 952=10, 519=2, 215→214=139, 995→214=121, 215→1222=58. Структурный срез TASK-006/007 повторён: 253 общих ключа `client_id=0` и 735 деталей в `result.json`, все 253 ключа присутствуют в выдаче CLI, 77 ключей вне среза включая `4ba60002d85ccb7d3c63a3ad7ad51ac2`. `Task006PublicRatesTest` (253/735) проходит в полном baseline. Запрос без кандидатов вернул код 0 и только заголовок. |
| AC-004 | PASSED | Baseline до изменений: 32 набора, 231 тест. Candidate: 35 наборов, 246 тестов, 0 отказов/ошибок/пропусков; все 231 принятых имён сохранены (`missing_baseline_names=[]`), `system-out` 32 принятых наборов совпал. Защищённые пути (`src/main/.../search` существующие файлы, принятые тесты, `reference/`, ресурсы TASK-002/003/004, `gradle/`, `settings.gradle`, принятые SDD) не изменены; `git diff --check` exit 0. Версия Java, JAR SHA, параметры и восемь SHA снимка, SHA манифеста и эталона, команды независимого воспроизведения зафиксированы выше. |

## Deviations / CR / blockers

- `RouteEngineCli` отклоняет `referenceDirectories.complete=false`: в контролируемом снимке нет справочных таблиц, а неполный набор справочников не входит в срез. Поле задаётся явно в манифесте.
- Алиас `tk-check` в shell отсутствует; использован `python3 "$HOME/.workflow/workflow.py"` по `AGENTS.md`.
- Эталонная проба и её исходник находятся вне поставки (`/tmp/task012-probe`), так как разрешённые пути задачи не включают отдельный файл пробы; её команда и результат зафиксированы выше и в `reference.properties`.
- Противоречий между утверждёнными документами и контрактами не обнаружено; `change-request.md` не создавался.
- Коммит, `submit`, `approve` и изменение `status.json` не выполнялись Implementer.

Outcome: COMPLETED
