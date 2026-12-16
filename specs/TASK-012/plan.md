# План TASK-012

1. Создать класс входа `com.sba.routeengine.search.RouteEngineCli` в существующем пакете. Использовать Java 21, `Properties`, `RateCsvLoader`, `RateSet`, `SearchRequest`, `SearchParameters` и штатный `JointSearchOrchestrator`. Собрать каталоги по схеме принятого контрольного теста. Проверить хеши и размеры входов, включая контролируемые настройки справочников. [Сборка контрольного поиска](../../src/test/java/com/sba/routeengine/search/Task007ReferenceComparisonTest.java#L119)
2. Оформить `Main-Class` в обычном JAR существующей задачи `jar`. Сохранить библиотечные точки входа, сборку и задачи benchmark. Параметры CLI и TSV обрабатываются средствами JDK. Новых зависимостей не требуется.
3. Подготовить манифест контрольного снимка с путями к исходным CSV. Получить ожидаемое мультимножество отдельной пробой на кандидате TASK-010, зафиксировать источник и SHA-256. Сквозная проверка должна запускать упакованный JAR как отдельный процесс. Сравнение допускает перестановку строк и проверяет кратность. Добавить отрицательные пробы на копиях входов. [Исходный манифест](../../src/test/resources/task-004/sources.json)

## Разрешённые пути

| Путь | Назначение |
| --- | --- |
| `src/main/java/com/sba/routeengine/search/` | Новая точка входа и её локальный разбор входа и вывода |
| `build.gradle` | Манифест JAR и подключение сквозного теста |
| `src/test/java/com/sba/routeengine/search/Task012*Test.java`, `src/test/resources/task-012/` | Сквозные тесты, манифест и структурный эталон |
| `specs/TASK-012/implementation.md`, `specs/TASK-012/review.md`, `specs/TASK-012/change-request.md` | Отчёт, независимое ревью и CR при необходимости |

Принятые тесты и эталоны, существующий поиск и конфигурация зависимостей защищены. Снимок используется по ссылкам на исходные CSV. [Архитектура](../../ARCHITECTURE.md) · [ADR](../../.ai/adr/README.md)

## Сборка и проверки

```bash
export JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5
export PATH="$JAVA_HOME/bin:$PATH"
python3 "$HOME/.workflow/workflow.py" check TASK-012
python3 "$HOME/.workflow/workflow.py" check TASK-010
./gradlew --offline clean build
./gradlew --offline test --tests 'com.sba.routeengine.search.Task012*Test' --rerun-tasks
./gradlew --offline test --rerun-tasks
java -jar build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar \
  --manifest src/test/resources/task-012/snapshot.properties --from 2 --to 72 --unit-type 8
git diff --check
```

В отчёте сохранить команды и exit codes, версию и SHA JAR, SHA манифеста и эталона, сравнение полей и кратности, отрицательные пробы и JUnit XML. Reviewer повторяет запуск и сравнение через отдельный процесс. Принятый baseline — [TASK-010](../TASK-010/review.md), структурные доказательства — [TASK-006](../TASK-006/spec.md). Решение о запуске распределённых сервисов остаётся в [TASK-011](../../.ai/backlog.md).
