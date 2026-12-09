# Независимое ревью TASK-002

| Поле | Значение |
| --- | --- |
| Task ID | TASK-002 |
| Attempt | 3 |
| Base | `26d66142c8002c6474f6bf65f6526c9cf60cc496` |
| Candidate | `38ea82eb4aafef5cbbdf1f64e9306160ada5c8be` |
| Статус при проверке | READY_FOR_REVIEW |
| Verdict | **FAIL** |

Параллельный запуск Sea и Drop Off подтверждён. Блокер приёмки — потеря ошибки ветви при обработке `CompletionException` без причины.

## Acceptance criteria

| AC | Результат | Независимые доказательства |
| --- | --- | --- |
| AC-001 | PASS | Сверены четыре SHA-256 и количество строк Sea 191 270, Rail 16 779, Drop Off 22 784. Повторная независимая проба на проекции без `condition_id` получила диагностическое исключение с именем файла и поля. При явно заданном `condition_id = 99` загруженное значение равно 99. Раздельные неизменяемые рабочие наборы сохранены |
| AC-002 | **FAIL по плану и T-003** | Поиск на штатной выборке совпадает с последовательным перебором. Независимая проба подтвердила 0 обращений к Rail при пустом каталоге Drop Off, передачу только согласованных `place_across`, различие внешних пунктов Rail/Drop Off и старт Drop Off, пока Sea заблокирован на барьере. Обычная ошибка Sea доходит до вызывающего кода. `CompletionException` без причины теряется на обеих ветвях, а при пустом Sea ошибка Drop Off превращается в успешный пустой ответ. Это нарушает контракт передачи ошибок вызывающему коду |
| AC-003 | PASS | Независимая проба подтвердила допуск Sea ровно в полночь, отсечку Sea после полуночи, строгую отсечку Rail по дате, исключение места 58 и отказ при двух NULL сторон. Штатные тесты повторно покрыли географию и внешние пункты, оборудование, alarm, NAK, подстановку 8332, справочники, строгий интервал пары и включительные даты операции |
| AC-004 | PASS | Независимый CSV-разбор подтвердил три контрольные пары, интервалы, MD5, внешние пункты 194/4581 и 137 наблюдаемых пар. Из них 131 с единственным и 6 с двумя допустимыми Drop Off. Все сохранённые ID входят в соответствующие множества |
| AC-005 | PASS | На Corretto 21.0.5 успешно выполнены офлайн-сборка, отдельный прогон среза и полный набор. JUnit XML показывает 41 тест TASK-002 и 64 теста TASK-001, 0 падений, ошибок и пропусков. Baseline совпадает с base. Отчёт и манифест разграничивают сохранённый SQL, контролируемый контекст и ограничения реконструкции |

## Замечания

1. **Блокирующее, обработка ошибки ветви.** `CompletableFuture.join()` может пробросить исходный `CompletionException`. В обоих `catch` код записывает только `e.getCause()`. Для `new CompletionException("…", null)` значение `failure` остаётся null, а соответствующий список уже сброшен в null. Независимая проба получила `NullPointerException` при ошибке Sea и успешный `[]` при ошибке Drop Off и отсутствии корней Sea. Сбой становится неотличим от обычного результата без маршрутов. Владелец — Implementer. Сохранить исходную ошибку при отсутствии вложенной причины и покрыть оба случая, включая пустую противоположную ветвь. [Код](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L43) · [План](plan.md#архитектурный-срез)
2. **Замечания попытки 2 закрыты.** Обе задачи отправляются в исполнитель виртуальных потоков перед ожиданием результата. Независимая проба с барьером дала `Drop Off started while Sea was running: true`. Контрольный перебор снова вычисляет отсечку Sea собственным выражением. [Оркестратор](../../src/main/java/com/sba/routeengine/search/SearchOrchestrator.java#L34) · [Контрольный перебор](../../src/test/java/com/sba/routeengine/search/ReferenceDatasetTest.java#L158)

## Диапазон и ограничения

В `base..candidate` 24 пути. Исходные ставки, SQL, дерево, JSON-эталон, архитектура, профиль, ADR, утверждённые SDD, сборка и baseline TASK-001 совпадают с base. В диапазоне присутствуют `review.md` из предыдущего раунда и `status.json` workflow. Рабочая правка `status.json` присутствовала до ревью, контрольная сумма после ревью совпала. Реализация использует средства Java 21 без новых зависимостей. JVM Deslop и Ponytail Review отдельно не запускались: версии для ревью не утверждены.

SQL повторно не выполнялся. Сверка подтверждает поведение на сохранённом дереве с контролируемыми параметрами. Причина двух лишних пар при приближённом восстановлении и точный выбор между несколькими Drop Off остаются за пределами доказанного.

## Выполненные команды

В командах `base` и `candidate` обозначают указанные выше полные хэши. Использованы `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5` и `GRADLE_USER_HOME=/tmp/sba-task002-attempt3.ajT2kO/gradle`. Дистрибутив и зависимости скопированы через `cp -a`. Офлайн-команды повторены с разрешением на локальные сокеты Gradle.

| Команда | Exit и результат |
| --- | --- |
| `git status --short`, `git rev-parse HEAD`, `python3 scripts/workflow.py check TASK-002` | 0. HEAD равен кандидату, хэши SDD совпали, статус READY_FOR_REVIEW |
| `git diff --name-status 26d66142..38ea82eb`, `git diff --stat 4e3aad76..38ea82eb`, `git diff 4e3aad76..38ea82eb -- src` | 0. Проверены 24 пути полного диапазона и изменения повторной попытки |
| `git diff --exit-code 26d66142 38ea82eb -- reference/ ARCHITECTURE.md .ai/project.md .ai/adr/ docs/ specs/TASK-001/ src/test/java/com/sba/routeengine/verification src/test/resources/manifests build.gradle settings.gradle gradle/ gradlew gradlew.bat specs/TASK-002/{spec,plan,tasks}.md` | 0. Diff пуст |
| `git diff --exit-code 38ea82eb -- src/ reference/ build.gradle specs/TASK-002/{spec,plan,tasks}.md` | 0. Проверяемый код, данные и SDD соответствуют candidate |
| `java -version`, `./gradlew --version` | 0. Corretto 21.0.5, Gradle 8.12.1 |
| `./gradlew --offline clean build` | 1 в sandbox из-за FileLockContentionHandler. Повтор с доступом к локальным сокетам — 0 |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.*' --rerun-tasks` | 0 |
| `./gradlew --offline test --rerun-tasks --info`, Python-разбор `build/test-results/test/TEST-*.xml` | 0. 13 наборов, 105 тестов, 0 падений, ошибок и пропусков. Test Executor запускался на указанном Corretto |
| `python3 /tmp/sba-task002-review.vo3akD/reference_probe.py` | 0. Повторно сверены четыре источника, три контрольных примера и 137 пар |
| `javac -d <tmp>/probe src/main/java/com/sba/routeengine/search/*.java <tmp>/ReviewProbe.java`, `java -cp <tmp>/probe com.sba.routeengine.search.ReviewProbe <tmp>` | Компиляция 0. Правильный запуск подтвердил предикаты, параллельность и потерю двух ошибок без причины, код 1 на финальном утверждении. Промежуточный запуск с ошибочным именем пакета дал ClassNotFoundException и не использован как доказательство |
| `git diff --check 26d66142 38ea82eb`, `git diff --check`, `sha256sum specs/TASK-002/status.json` | 0. Контрольная сумма status.json совпала с исходной |

**Итог — FAIL.** Для приёмки требуется сохранить ошибки обеих крайних ветвей и подтвердить это независимой отрицательной проверкой.
