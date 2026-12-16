# План TASK-010

## Подход

Работа выполняется в изолированном Git worktree утверждённой задачи, в существующем Gradle-модуле и пакете `com.sba.routeengine.search`. Владение ставками и состав текущих типов результата сохраняются. Нового архитектурного решения в этом срезе нет. [Архитектура](../../ARCHITECTURE.md) · [Профиль проекта](../../.ai/project.md) · [ADR](../../.ai/adr/README.md)

1. До изменений получить JUnit XML принятого baseline и сохранить контрольный вывод для сравнения. Проверить совпадение `src/`, `reference/` и сборки на утверждённой базе TASK-010 и кандидате TASK-008. Для подтверждения ссылок проверить потребителей `SeaUnit.normalized`, `Candidate.keyOf/keyFor`, включая вызов теста, и возможные строковые ссылки. Сохранить исходный граф и байткод этих вызовов по методу TASK-009.
2. Реализовать переиспользование общего предиката начальной ставки в существующем пакете. Оставить проверку доставки в пути 952/519, прежний поиск по бакету и границы инкрементов счётчиков. Существующие методы Sea/SOC остаются точками входа. Прямые проверки M-01 и ALT-01 закрепляют различия между ними и одиночными ставками.
3. Перенести тела нормализации и вычисления ключей в минимальный общий код без зависимости от `SeaUnit` и `Candidate`. Переиспользовать один способ вычисления MD5. В `Candidate.keyFor` сохранить делегирование для текущего теста. Проверить реальные вызовы валидаторов и фабрик на той же ревизии. `RouteCandidate` продолжает принимать `Candidate` в преобразовании Sea → Rail. Такой типовой переход остаётся виден в графе классов, поэтому доказательство сокращения включает просмотр вызовов методов.
4. Сравнить контрольные выходы base и candidate, пройти целевые тесты, `smoke` и полный baseline. При расхождении остановить принятие соответствующего изменения и записать воспроизводимый случай. Оформить CR при конфликте с принятым контрактом. Отдельный замер по TASK-008 требуется для любого заявления об изменении задержки или памяти. В рамках TASK-010 оцениваются структурное сокращение, эквивалентность и наблюдаемость.

## Стек и разрешённые пути

Corretto 21.0.5, установленный `jdeps` и `javap`, действующие Gradle Wrapper, JUnit и Jackson в test scope. Используются офлайн-команды и ручная проверка вызовов. Shrink Anything требует отдельного утверждения версии и режима. [Политика инструментов](../../.ai/tools.md) · [Реестр версий](../../.ai/tools.lock.json)

| Путь | Назначение |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/**` | Общий предикат, нормализация, ключи и непосредственно затронутые вызовы C-01 и C-05 |
| `src/test/java/com/sba/routeengine/search/Task010*Test.java` | Новая точечная проверка при обнаружении пробела в действующем покрытии |
| `specs/TASK-010/implementation.md`, `specs/TASK-010/change-request.md` | Отчёт и CR при наличии |
| `specs/TASK-010/review.md` | Независимое ревью после регистрации кандидата |
| `/tmp/sba-task010.*` | Временные пробы, граф, байткод, JUnit XML и вывод `smoke` |

Файлы принятых тестов и ресурсов, эталоны, манифест, сборка, зависимости, утверждённые SDD, архитектурные документы, ADR и workflow защищены. `status.json` управляется workflow.

## Сборка и проверки

Из корня изолированного checkout с локальным кэшем Gradle. Для оболочки без алиасов использовать пользовательский скрипт. Implementer начинает работу со статусом `APPROVED`. Reviewer воспроизводит проверки зарегистрированного кандидата со статусом `READY_FOR_REVIEW`.

```bash
set -euo pipefail
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
export PATH="$JAVA_HOME/bin:$PATH"
python3 "$HOME/.workflow/workflow.py" check TASK-010
python3 "$HOME/.workflow/workflow.py" check TASK-009
java -version
./gradlew --version
./gradlew --offline clean build
./gradlew --offline test --tests 'com.sba.routeengine.search.SeaUnitTest' \
  --tests 'com.sba.routeengine.search.SingleRateUnitTest' --rerun-tasks
./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' \
  --tests 'com.sba.routeengine.search.Task007*Test' \
  --tests 'com.sba.routeengine.search.Task008*Test' --rerun-tasks
./gradlew --offline test --rerun-tasks
reduction_dir=$(mktemp -d /tmp/sba-task010.XXXXXX)
./gradlew --offline task008Benchmark -Ptask008Profile=smoke -Ptask008Output="$reduction_dir/smoke"
jdeps -verbose:class -filter:none build/classes/java/main > "$reduction_dir/jdeps.txt"
javap -c -p -classpath build/classes/java/main \
  com.sba.routeengine.search.SeaUnit com.sba.routeengine.search.SingleRateUnit \
  com.sba.routeengine.search.RailUnit com.sba.routeengine.search.RoadUnit \
  com.sba.routeengine.search.DropOffUnit com.sba.routeengine.search.RentUnit \
  com.sba.routeengine.search.Candidate com.sba.routeengine.search.RouteCandidate \
  com.sba.routeengine.search.SocResult > "$reduction_dir/call-sites.txt"
git diff --check
```

Повторить `jdeps` и `javap` на собранном base и сопоставить результаты с candidate. Для нормализации графа использовать команды TASK-009. Проверить сводку эталонного запроса и передать Reviewer одинаковую пробу для независимой сверки двух ревизий. В `implementation.md` указать фактические команды, exit codes, имена тестов, количество общих предикатов и связей до и после, расхождения и ограничения. Reviewer сверяет `git diff --name-status <base> <candidate>` по данным workflow и повторяет проверки. [Команды аудита](../TASK-009/plan.md#команды-проверки)

## Подтверждённая зависимость

**TASK-009 принят.** Workflow подтвердил хеши SDD. Ревью подтвердило C-01 и C-05 как проверяемые предложения, 228 тестов baseline и принятую матрицу поиска. Проверка архива TASK-008 была исключена из приёмки TASK-009 решением владельца. TASK-010 использует принимаемый Git-baseline и выполняет собственную регрессию. [Результаты ревью](../TASK-009/review.md#результаты-по-критериям) · [Решение владельца](../TASK-009/change-request.md#решение-владельца-от-16-декабря-2026-г)
