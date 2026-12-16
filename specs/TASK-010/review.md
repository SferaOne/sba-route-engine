# TASK-010 — независимое ревью, попытка 1

| Поле | Значение |
| --- | --- |
| Дата | 16 декабря 2026 г. |
| Вердикт Reviewer | **PASS** |
| Статус workflow | `READY_FOR_REVIEW` |
| Base | `b15bc3d0388ed5033e282342730188431b34dc49` |
| Кандидат | `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09` |
| Принятый исходный код TASK-008 | `920200b90863a3206ab1155377f3ab1fc71db90a` |

AC-001–005 подтверждены. C-01 сохраняет поиск по исходному бакету и правила M-01/ALT-01. C-05 убирает целевые утилитарные вызовы через владельцев и модели, сохраняя значения и ключи. Замечаний, требующих доработки, и противоречий между принятыми контрактами не обнаружено. CR не требуется. [Спецификация](spec.md) · [План](plan.md) · [Отчёт Implementer](implementation.md)

## Доказательства по критериям

| Критерий | Результат | Независимая проверка |
| --- | --- | --- |
| AC-001 | Подтверждён | `RateSupport.rootCandidates` определяет пять общих фильтров один раз. Просмотры считаются на входе из бакета места отправления, допуски — после всех фильтров, включая отдельный фильтр доставки 952/519. На обеих ревизиях отдельная проба проверила 16 комбинаций для типов 215, 995, 952 и 519. В неё входят отсутствующий внешний пункт, заданные 0 и 9, `null` в ставке, равные места, другая доставка или оборудование, отсутствующая или истёкшая дата конца и отсечка в 00:00 и 00:01 в зоне построения. ID и счётчики совпали. Например, для 952 при внешнем пункте 0 в полночь допущены `[95201, 95202]` (32/2), минутой позже — `[95202]` (32/1). На рабочем снимке счётчики просмотрено/допущено — 11915/122 для 215, 1914/28 для 995, 3980/10 для 952 и 3980/2 для 519. Целевой прогон корней прошёл. |
| AC-002 | Подтверждён | `javap` показывает исчезновение 17 внешних вызовов `SeaUnit.normalized` в пяти затронутых классах и трёх вызовов `Candidate.keyOf/keyFor` из `RouteCandidate` и `SocResult`. `Candidate.keyFor` делегирует в `RateSupport` и остаётся доступен существующему тесту. `RouteCandidate.seaRail(Candidate)` по-прежнему читает поля `Candidate`, поэтому типовая связь сохранена. Подтверждены `null → 0`, `0 → 0`, `7 → 7`. Независимый Python MD5 по UTF-8 дал `923067f2fbad43c4cb6631dbbfdae021` для `1838911` и `1642435f68033c3bf93ea7727e1f320c` для `1828033,1813157`. Значения совпали с тестом и результатами поиска. |
| AC-003 | Подтверждён | Одна и та же проба, собранная и запущенная отдельно на base и candidate, дала побайтно одинаковые 2 033 строки. Сверены все поля и кратность 139/330 кандидатов в штатных входах и трёх режимах, отдельный SOC (121), девять счётчиков по каждой применимой топологии и режиму. JUnit подтвердил 253 общих маршрута с 735 деталями, 77 кандидатов вне среза, проекцию `{59=17, 65=21, 72=215}` и 145 Drop Off / 96 Rent. Дополнительная проба с четырьмя запросами от общего барьера в каждом режиме совпала с одиночным запросом на каждой ревизии по результатам и счётчикам. Сверены имена и числа вызовов диагностических этапов, включая `parallel.wall` у ACTIVE. Проверки передачи ошибок и штатного режима прошли в принятых тестах TASK-007/008 и `SearchOrchestratorTest`. |
| AC-004 | Подтверждён | Пять повторных определений общих условий устранены. Всего выражений `filter` для корней стало 6 вместо 11. Удалены пять рёбер от Rail, Road, Drop Off, Rent и SingleRate к Sea и одно от `SocResult` к `Candidate`. После свёртки вложенных классов 91 → 99 рёбер (−6, +14), на уровне классов с вложенными 125 → 134 (−6, +15). Добавленные связи проходят через `RateSupport` и его входы. Изменены 10 файлов рабочего кода (73 вставки, 52 удаления), добавлен один тестовый файл. Принятые тесты, эталоны, манифест, сборка, зависимости, утверждённые SDD, архитектура и ADR совпадают с base. |
| AC-005 | Подтверждён | Два изолированных checkout на точных Git SHA, Corretto 21.0.5 и Gradle 8.12.1. По свежим XML все 228 тестов base сохранены по классам и именам. Кандидат выполнил 231 тест в 32 наборах, 0 отказов, ошибок и пропусков. Добавлены три проверки `Task010RootSelectionTest`. Целевые прогоны дали 12 и 68 тестов. `smoke` на чистом кандидате дал шесть JVM для двух сценариев и трёх режимов, все с exit 0. Все серии включены, 41–108 завершений, 0 ошибок, 0 исключений, 0 проблем. В каждом журнале прошли 76 проверок эквивалентности и подтверждены 139/330 кандидатов. Профиль проверял запуск и формат отчёта. |

## Команды и журналы

`review_dir=/tmp/sba-task010.review.dCba1w`.

| Команда | Exit | Результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-010` и `check TASK-009` | 0 / 0 | `READY_FOR_REVIEW` и `ACCEPTED`, проверены замороженные SDD |
| `git diff --stat b15bc3d ed76e66`, `git diff --name-status b15bc3d ed76e66`, `git diff --check b15bc3d ed76e66`, `git diff --check` | 0 для каждого вызова | 13 файлов поставки, 254 вставки и 54 удаления, включая отчёт и состояние workflow |
| `git diff --diff-filter=MDRT --exit-code b15bc3d ed76e66 -- src/test`, `git diff --exit-code 920200b b15bc3d -- src reference gradle build.gradle settings.gradle gradlew gradlew.bat` и сверка защищённых путей base..candidate | 0 для каждого вызова | Пустые diff, baseline совпадает с принятым исходным кодом |
| `java -version`, `./gradlew --offline --version` | 0 / 0 | Corretto 21.0.5, Gradle 8.12.1 |
| `./gradlew --offline clean build` на base и candidate | 0 / 0 | 228 и 231 тест, 1 мин 6 с и 59 с |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.SeaUnitTest' --tests 'com.sba.routeengine.search.SingleRateUnitTest' --tests 'com.sba.routeengine.search.Task010*Test' --rerun-tasks` | 0 | 12 тестов корней и ключей |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' --tests 'com.sba.routeengine.search.Task007*Test' --tests 'com.sba.routeengine.search.Task008*Test' --rerun-tasks` | 0 | 68 тестов, включая SQL-срез, счётчики, ошибки, одновременные запросы и диагностику |
| `./gradlew --offline test --rerun-tasks`, Python-сверка JUnit XML | 0 / 0 | 231 тест. Совпали все 228 принятых имён и `system-out` всех 31 принятых наборов |
| `./gradlew --offline task008Benchmark -Ptask008Profile=smoke -Ptask008Output="$review_dir/smoke"`, Python-сверка `environment.json`, `summary.json` и шести `run.json` | 0 / 0 | 1 мин 1 с, SHA кандидата во всех журналах, 6 включённых запусков |
| `javac --release 21`, `jdeps -verbose:class -filter:none`, `javap -c -p`, нормализация графа по TASK-009 | 0 на каждом этапе | Обе ревизии, отдельно снят байткод `RateSupport` |
| `javac --release 21` и `java -ea` для `Task010ControlProbe`, `RootReviewProbe` и `Task010ModesReviewProbe` на обеих ревизиях, `diff -u` вывода, Python MD5 | 0 для каждого вызова | Полные контрольные выходы, границы отбора, счётчики, конкурентность, диагностические этапы и два ключа сверены независимо |

SHA-256 полных контрольных выходов base и candidate — `ca55a1df50ea44e1db9e26e7d65e80f69e92507e06b3e6ef7406d1d63a372bca`. SHA-256 нормализованных графов — `d0b6cc35ac4ff67204fcfd83684a306cbfc2938487e890b83dc84b8dc5ec4a7a` и `b69f5967e9a3ee61f931d9dab3647b20c5f4abf57cb47c15021be2effb8e875c`. [Diff stat](/tmp/sba-task010.review.dCba1w/diff-stat.txt) · [Изменённые рёбра с вложенными классами](/tmp/sba-task010.review.dCba1w/project-edges.delta.txt) · [Изменённые рёбра после свёртки](/tmp/sba-task010.review.dCba1w/project-edges-normalized.delta.txt) · [Байткод base](/tmp/sba-task010.review.dCba1w/static-base/call-sites.txt) · [Байткод candidate](/tmp/sba-task010.review.dCba1w/static-candidate/call-sites.txt) · [Байткод RateSupport](/tmp/sba-task010.review.dCba1w/rate-support-javap.txt)

[Результаты корней](/tmp/sba-task010.review.dCba1w/static-candidate/root-review.txt) · [Полный контрольный вывод](/tmp/sba-task010.review.dCba1w/static-candidate/control.txt) · [Конкурентность и диагностика](/tmp/sba-task010.review.dCba1w/static-candidate/modes-review.txt) · [JUnit XML](/tmp/sba-task010.review.dCba1w/junit-full) · [Сводка XML](/tmp/sba-task010.review.dCba1w/junit-review.txt) · [Проверка smoke](/tmp/sba-task010.review.dCba1w/smoke-review.txt) · [Сводка smoke](/tmp/sba-task010.review.dCba1w/smoke/summary.json)

При ревью применены закреплённые `verification-before-completion` и `ponytail`. JVM-аудит выполнен по плану локальными JDK-инструментами и ручной сверкой вызовов.
