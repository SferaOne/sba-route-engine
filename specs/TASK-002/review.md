# Независимое ревью TASK-002

| Поле | Значение |
| --- | --- |
| Task ID | TASK-002 |
| Attempt | 1 |
| Base | `26d66142c8002c6474f6bf65f6526c9cf60cc496` |
| Candidate | `8c3b39bda5b179b73cdc8f16a6bf93dab870eeae` |
| Статус при проверке | READY_FOR_REVIEW |
| Verdict | **FAIL** |

Сборка, штатные тесты и эталонная сверка прошли. Независимые проверки выявили отклонение от утверждённого двунаправленного поиска, два расхождения с предикатами SQL и сбой диагностики загрузчика.

## Acceptance criteria

| ID | Результат | Доказательства |
| --- | --- | --- |
| AC-001 | **FAIL** | Независимо подтверждены четыре SHA-256 и количество строк Sea 191 270, Rail 16 779, Drop Off 22 784. Исходные материалы совпадают с base. Рабочие наборы отделены и возвращают неизменяемые коллекции. Вариант проекции без `condition_id`, с присутствующими `client_id` и `is_agent`, завершается `NullPointerException` вместо явного решения о недостающем контексте. См. дефект 4 |
| AC-002 | **FAIL** | На предоставленных данных последовательное перечисление и кандидат дают одинаковые пары и множества операций. Независимый положительный пример подтвердил пару с разными внешними пунктами Rail и Drop Off. В основном пути отсутствует обратная ветвь до Rail. При пустом каталоге операций результата нет, но Rail вызывается один раз на морскую ставку. См. дефект 1 |
| AC-003 | **FAIL** | Штатные проверки покрывают стык, интервалы, географию и коммерческие исключения. Независимые пробы выявили принятую морскую ставку с концом в полночь того же дня при построении после полуночи и ложный кандидат с совпавшими NULL сторон. См. дефекты 2–3 |
| AC-004 | **PASS** | Независимый Python-разбор ставок и дерева подтвердил 137 пар, из них 131 с единственным и 6 с двумя допустимыми Drop Off. Все сохранённые ID входят в соответствующие множества. Отдельно проверены три контрольные пары, интервалы, MD5 и внешние пункты 194/4581. Штатные JUnit-проверки кандидата на этих данных прошли |
| AC-005 | **PASS** | Офлайн-сборка и полный прогон на Corretto 21.0.5 успешны. JUnit XML показывает 64 baseline-теста TASK-001 и 29 тестов TASK-002, без падений, ошибок и пропусков. Baseline совпадает с base. В отчёте реализации отдельно описаны SQL-выгрузка, контролируемые параметры и расхождение 139/137 |

## Дефекты

1. **Блокирующий, AC-002. Обратная ветвь Drop Off отсутствует.** `search` последовательно обходит Sea, вызывает `rail.connections` только с Sea и параметрами, затем проверяет место назначения и вызывает Drop Off. Совместимые кортежи Drop Off по месту назначения и `place_across` не ограничивают поиск Rail. Независимая проба с одним Sea и пустым каталогом Drop Off дала один вызов Rail. План требует независимо выполнить Sea от Origin и Drop Off от Destination, связать их через Rail, а даты операции проверить после построения пары. Владелец исправления — Implementer. Проверка исправления должна наблюдать порядок и ограничения ветвей, поскольку сравнение только итоговых множеств может пройти и при полном прямом переборе. [SearchOrchestrator.java](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L28) · [План](plan.md#архитектурный-срез)
2. **Блокирующий, AC-003, M-01. Потеря времени построения в корневой отсечке.** Контракт использует момент построения, а `SearchParameters` принимает `LocalDate`. `SeaUnit` сравнивает `date_to` с датой. При `date_to = 2024-04-05` и построении в `2024-04-05 16:54:56` Java принимает Sea. SQL `date_to >= NOW()` сравнивает DATE после приведения к полуночи и отклоняет её. Нужен момент построения в согласованном контексте времени для Sea. Для Rail сохраняется отдельная строгая отсечка по `now()::date`. Владелец — Implementer. [SearchParameters.java](../../src/main/java/com/sba/routeengine/search/SearchParameters.java#L14) · [SeaUnit.java](../../src/main/java/com/sba/routeengine/search/SeaUnit.java#L28) · [SQL корней](../../reference/sql/schema.export.sql#L5376) · [Триггер продолжения](../../reference/sql/fillfn_prc_rate_tree_tr.sql#L62)
3. **Блокирующий, AC-003, M-05. Сравнение двух NULL возвращает совпадение.** `Objects.equals` считает две отсутствующие стороны равными. На стыке в месте 58 исключение M-04 пропускает сравнение фрахтователя Sea с Rail. Подстановка NULL в исходных сторонах Sea и Drop Off при валидном Rail дала 1 кандидат. В SQL два равенства по сторонам без COALESCE не дают TRUE, ожидается 0. Владелец — Implementer. [DropOffUnit.java](../../src/main/java/com/sba/routeengine/search/DropOffUnit.java#L37) · [Предикат SQL](../../reference/sql/schema.export.sql#L5547)
4. **AC-001. Отсутствующий `condition_id` приводит к NPE.** Для отсутствующих `client_id` и `is_agent` загрузчик проверяет политику до разбора. С CSV, где эти две колонки есть, а `condition_id` отсутствует, вызов с `missingColumns = null` разыменовывает null. Ошибка не указывает путь, строку или поле. Нужно явно применить согласованную политику для отсутствующей колонки либо дать диагностический отказ. Владелец — Implementer. [RateCsvLoader.java](../../src/main/java/com/sba/routeengine/search/RateCsvLoader.java#L253)

## Диапазон, стек и ограничения

В `base..candidate` 23 пути. Разрешённые пути реализации содержат основной код, тесты, манифест и implementation.md. Изменение status.json относится к workflow. Архитектурные документы, frozen SDD, исходные ставки, дерево, SQL и проверки TASK-001 совпадают с base. HEAD равен candidate. В рабочем дереве до ревью присутствовало изменение status.json от workflow. Зависимости и конфигурация сборки совпадают с base. Новые runtime-компоненты и инфраструктурные зависимости отсутствуют. Отдельный JVM Deslop и Ponytail Review для этой проверки не утверждены, анализ структуры выполнен вручную. Раздельные рабочие наборы оправданы срезом. В качестве неблокирующего замечания оба индекса строятся для каждого RateSet независимо от того, какие направления читает владелец. [RateSet.java](../../src/main/java/com/sba/routeengine/search/RateSet.java#L24)

SQL не выполнялся. Отдельные отсутствующие поля выгрузок, справочники и параметры построения дерева остаются контролируемыми условиями. Проверка подтверждает сопоставление материала из файла и предикатов среза. Полнота реконструкции дерева, причина двух лишних пар и точный выбор между несколькими Drop Off остаются за установленными границами.

## Выполненные команды

В таблице `base` и `candidate` обозначают указанные выше полные хэши. Для Gradle использованы `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` и `GRADLE_USER_HOME=/tmp/sba-task002-review.vo3akD/gradle`. Дистрибутив и кэш модулей скопированы через `cp -a`. Офлайн-команды повторены с разрешением на локальные сокеты Gradle.

| Команда | Exit и результат |
| --- | --- |
| `git status --short`, `git rev-parse HEAD`, `python3 scripts/workflow.py check TASK-002` | 0. HEAD равен candidate, статус READY_FOR_REVIEW и хэши SDD подтверждены |
| `git diff --name-status 26d66142..8c3b39bd`, `git diff --stat 26d66142..8c3b39bd` | 0. 23 пути |
| `git diff --exit-code 26d66142 8c3b39bd -- reference/ ARCHITECTURE.md .ai/project.md .ai/adr/ docs/ specs/TASK-001/ src/test/java/com/sba/routeengine/verification src/test/resources/manifests build.gradle gradle/ gradlew* specs/TASK-002/{spec,plan,tasks}.md` | 0. Diff пуст |
| `git diff --exit-code 8c3b39bd -- src/ reference/ build.gradle gradle/ gradlew* specs/TASK-002/{spec,plan,tasks}.md` | 0. Проверяемый код и данные совпадают с candidate |
| `java -version`, `./gradlew --version` | 0. Corretto 21.0.5 и Gradle 8.12.1 |
| `./gradlew --offline clean build` | 1 в sandbox из-за FileLockContentionHandler. Повтор с доступом к локальным сокетам — 0 |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.*' --rerun-tasks` | 0. Штатные тесты среза прошли |
| `./gradlew --offline test --rerun-tasks --info`, Python-разбор `build/test-results/test/TEST-*.xml` | 0. 13 наборов, 93 теста, 0 падений, ошибок и пропусков. Test Executor использовал указанный JDK 21 |
| `python3 /tmp/sba-task002-review.vo3akD/reference_probe.py` | 0. Сверены четыре SHA-256, три примера и 137 наблюдаемых пар |
| `javac -d <tmp>/probe src/main/java/com/sba/routeengine/search/*.java <tmp>/ReviewProbe.java`, `java -cp <tmp>/probe com.sba.routeengine.search.ReviewProbe <tmp>` | 0. Положительный контроль успешно завершён. Проба воспроизвела четыре приведённых дефекта, код 0 означает совпадение с проверяемыми наблюдениями |
| `git diff --check 26d66142 8c3b39bd`, `git diff --check` | 0 |

**Итог — FAIL.** Для повторного ревью нужны исправления AC-001–003 и независимые проверки обратной ветви и указанных граничных случаев.
