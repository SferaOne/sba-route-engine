# CR — Обновление стека до утверждения TASK-001

Первоначальная архитектура и профиль проекта исключали Spring Boot. Владелец обновил стек до Java 21, Spring Boot, Caffeine, Gradle и JUnit. Вместо указания точных версий в SDD исполнитель выбирает актуальные совместимые стабильные версии и закрепляет их в конфигурации сборки.

Решение владельца учтено в архитектуре, профиле и черновике TASK-001. Охват проверки сохранённой SQL-выдачи и исключение Caffeine-индексов из TASK-001 зафиксированы в спецификации.

---

# CR-002 — Утверждение тестовой зависимости `jackson-databind`

| Поле | Значение |
| --- | --- |
| Task | TASK-001 |
| Spec revision | `spec.md` / `plan.md` / `tasks.md` без изменений (хеши совпадают с `status.json`) |
| Стадия | Rework после review attempt 1, замечание 4 |
| Дата | 2026-12-03 |
| Статус | **APPROVED — вариант A** (решение владельца, 2026-12-03) |
| Решение | `com.fasterxml.jackson.core:jackson-databind` 2.19.4 утверждена как тестовая зависимость. Версия остаётся под управлением Boot BOM 3.5.11 и вручную не задаётся. Дополнительных зависимостей не добавлялось |

## Зафиксированное решение

Владелец проекта утвердил вариант A. Изменение `build.gradle` не требуется: реализация уже соответствует утверждённому варианту — единственная добавленная зависимость объявлена как `testImplementation 'com.fasterxml.jackson.core:jackson-databind'`, версия разрешается из BOM Spring Boot 3.5.11 в `2.19.4`, продуктовая сборка отсутствует (`src/main` не создавался, `bootJar` отключён).

Границы утверждения:

- зависимость допустима **только** в test source set;
- версия не закрепляется вручную в `build.gradle` и следует BOM;
- при появлении `src/main` и продуктового JSON-кода подключение пересматривается отдельно.

Основание для выбора — раздел «Варианты» ниже. Варианты B и C отклонены.

## Наблюдаемое противоречие и доказательства

План, раздел «Стек и зависимости», предписывает: «Если для этого потребуется отдельная зависимость сверх согласованного стека, запросить её утверждение». Согласованный стек — Java 21, Spring Boot, Caffeine, Gradle, JUnit. Jackson в перечне отсутствует.

Реализация читает JSON через Jackson, потому что правила сравнения требуют двух свойств одновременно:

- отказ при повторном имени поля в одном объекте (AC-003);
- точные десятичные числа без binary floating point (AC-004).

Оба свойства обеспечены настройками `JsonParser.Feature.STRICT_DUPLICATE_DETECTION` и `DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS`. В `build.gradle` зависимость объявлена явно: `testImplementation 'com.fasterxml.jackson.core:jackson-databind'`.

Reviewer (attempt 1) отметил, что управление версией через Boot BOM не является согласованием отдельного подключения.

Проверки, выполненные в этой попытке:

| Проверка | Результат |
| --- | --- |
| `./gradlew --offline -q dependencies --configuration testRuntimeClasspath` с объявленной зависимостью | `\--- com.fasterxml.jackson.core:jackson-databind -> 2.19.4` — версия из BOM Spring Boot 3.5.11 |
| Тот же граф после временного удаления строки `testImplementation '...jackson-databind'` | Ни одного артефакта `jackson` в графе (grep пуст). **Транзитивно зависимость не приходит**, `spring-boot-starter-test` 3.5.11 её не поставляет |
| Наличие в офлайн-кэше | `~/.gradle/caches/modules-2/files-2.1/com.fasterxml.jackson.core/jackson-databind` содержит 2.18.3, 2.19.2, **2.19.4**, 2.20.1, 2.21.4 |

## Варианты, влияние, рекомендация

**A. Утвердить `com.fasterxml.jackson.core:jackson-databind` 2.19.4 как тестовую зависимость (рекомендуется).**
Влияние: один дополнительный артефакт в `testRuntimeClasspath`; версия управляется Boot BOM 3.5.11 и не задаётся вручную; `src/main` отсутствует, продуктовая сборка не затрагивается. Риск: минимальный, поверхность ограничена test source set. Реализация в текущем виде уже зелёная на этом варианте: 55 тестов, 0 падений.

**B. Отказать и заменить Jackson собственным строгим JSON-парсером в `src/test/java`.**
Влияние: ~300 строк нового кода в test source set; нужно самостоятельно обеспечить точный `BigDecimal`, обнаружение повторов имён, позиции ошибок и отказ на хвосте документа. Риск: выше, чем у проверенной библиотеки; дублирование стандартной функциональности против правила о минимальной достаточной реализации. Срок: требует полного переписывания `JsonUtil` и повторного прохождения всех 55 тестов.

**C. Отказать и использовать средства `spring-boot-starter-test` (json-path / jsonassert).**
Влияние: не покрывает требования. json-path не даёт строгого отказа при повторном имени поля в нужной форме, jsonassert сравнивает текстовые представления и не гарантирует точную десятичную арифметику без float. Приведёт к провалу AC-003 и AC-004. Не рекомендуется.

**Рекомендация: вариант A.** Зависимость уже используется, изолирована в тестах, версия управляется BOM и подтверждена офлайн-кэшем.

## Влияние на реализацию

Код в текущем состоянии зависит от варианта A. При отказе владельца затрагивается только `JsonUtil` (и, косвенно, диагностика разбора); загрузчик, компаратор и сценарии остаются без изменений. Реализация остальных замечаний rework от этого решения не зависит и выполнена.

## Требуемое решение человека

**Закрыто.** Владелец утвердил вариант A. Изменений в реализацию вносить не требуется; статус зафиксирован выше. Варианты B и C отклонены.

Замечание 4 review attempt 1 закрыто полностью: совместимость Gradle × Spring Boot обеспечена переходом на 8.12.1, зависимость утверждена настоящим решением.

---

# CR-003 — Состав диапазона поставки `base..candidate`

| Поле | Значение |
| --- | --- |
| Task | TASK-001 |
| Spec revision | `spec.md` / `plan.md` / `tasks.md` без изменений (хеши совпадают с `status.json`) |
| Стадия | Rework после review attempt 3, замечание 2 |
| Дата | 2026-12-04 |
| Статус | **APPROVED — вариант A** (решение владельца, 2026-12-04) |
| Решение | Диапазон поставки формируется владельцем только из разрешённых путей. Инфраструктурные изменения остаются в истории отдельно и в поставку TASK-001 не входят |
| Владелец решения | Владелец workflow / Architect |
| Полномочия Implementer | Недостаточны: изменение состава коммита и утверждённого перечня путей вне роли. Implementer подготовил манифест поставки (ниже) и не выполнял Git-операций |

## Проблема

Reviewer (attempts 1, 2 и 3) фиксирует в диапазоне `f4ba78ea539d256327084020b4dd9b658620aaf9..05bda5b56252ef82c306e563af2f8a1f8a688907` изменения за пределами перечня разрешённых путей из [плана](plan.md#разрешённые-пути). Проверка по `git diff --name-status` воспроизводится и содержит 61 файл, из них вне разрешённых путей:

| Путь | Тип | Содержание |
| --- | --- | --- |
| `.ai/project.md` | M | профиль проекта |
| `.ai/backlog.md` | A | очередь задач |
| `README.md` | M | описание проекта |
| `docs/roadmap.md` | A | дорожная карта |
| `.agents/skills/poc-next-task/SKILL.md` | A | skill роли Architect |
| `.koda/**` | A | команды и skills клиента Koda (24 файла) |
| `.kodacli/commands/**` | A | команды клиента Kodacli (2 файла) |
| `.idea/.gitignore` | A | файл IDE |
| `specs/TASK-001/status.json`, `specs/TASK-001/review.md` | A/M | переходы workflow и отчёт Reviewer |

## Источник

Это правки инфраструктуры workflow и профиля проекта. Они не являются работой по TASK-001: Implementer не изменял `.ai/**`, `docs/**`, `README.md`, `.koda/**`, `.kodacli/**`, `.agents/**`, `.idea/**`, `status.json` и `review.md` (эти пути защищены правилами роли). Правки внесены в коммиты, которые сформированы вне сессии Implementer, поэтому отделить их внутри диапазона Implementer не может: `git commit`, `git reset`, `git rebase` и `git checkout` запрещены ролью.

## Зафиксированное решение

Владелец выбрал **вариант A** (2026-12-04): поставка TASK-001 формируется отдельным диапазоном, содержащим только пути, разрешённые [планом](plan.md#разрешённые-пути). Инфраструктурные изменения (`.ai/**`, `docs/roadmap.md`, `README.md`, `.agents/**`, `.koda/**`, `.kodacli/**`, `.idea/**`) в поставку не входят и остаются в истории отдельными коммитами.

Границы решения:

- перечень разрешённых путей в `plan.md` **не расширяется**, хеши утверждённого SDD не меняются;
- `specs/TASK-001/status.json` и `specs/TASK-001/review.md` относятся к переходам workflow и в манифест поставки не включены — их изменяет workflow, не Implementer;
- состав коммита формирует владелец; Implementer не выполняет `git commit`, `reset`, `rebase`, `checkout`;
- код реализации от решения не зависит: изменений не потребовалось.

## Манифест поставки TASK-001

Точный перечень путей, которые составляют поставку. Список получен командой:

```sh
git diff --name-only f4ba78ea539d256327084020b4dd9b658620aaf9 HEAD -- \
  settings.gradle build.gradle gradlew gradlew.bat gradle/wrapper .gitignore \
  src/test specs/TASK-001/implementation.md specs/TASK-001/change-request.md
```

**Сборка и Wrapper (7 файлов)**

```
.gitignore
build.gradle
settings.gradle
gradlew
gradlew.bat
gradle/wrapper/gradle-wrapper.jar
gradle/wrapper/gradle-wrapper.properties
```

**Код и тесты harness (17 файлов)**

```
src/test/java/com/sba/routeengine/verification/Comparator.java
src/test/java/com/sba/routeengine/verification/ComparatorTest.java
src/test/java/com/sba/routeengine/verification/Difference.java
src/test/java/com/sba/routeengine/verification/Harness.java
src/test/java/com/sba/routeengine/verification/JsonException.java
src/test/java/com/sba/routeengine/verification/JsonUtil.java
src/test/java/com/sba/routeengine/verification/JsonUtilTest.java
src/test/java/com/sba/routeengine/verification/Manifest.java
src/test/java/com/sba/routeengine/verification/ManifestLoader.java
src/test/java/com/sba/routeengine/verification/ManifestLoaderTest.java
src/test/java/com/sba/routeengine/verification/ReferencePair.java
src/test/java/com/sba/routeengine/verification/ReferencePairLoader.java
src/test/java/com/sba/routeengine/verification/ReferencePairLoaderTest.java
src/test/java/com/sba/routeengine/verification/ReferenceScenarioTest.java
src/test/java/com/sba/routeengine/verification/RequestContract.java
src/test/java/com/sba/routeengine/verification/RequestContractTest.java
src/test/java/com/sba/routeengine/verification/SubmittedResultTest.java
```

**Манифесты сценария и негативные фикстуры (5 файлов)**

```
src/test/resources/manifests/TASK-001-first-call.json
src/test/resources/manifests/invalid-missing-field.json
src/test/resources/manifests/invalid-missing-inputs.json
src/test/resources/manifests/missing-file.json
src/test/resources/manifests/tampered-hash.json
```

**Отчёты задачи (2 файла)**

```
specs/TASK-001/implementation.md
specs/TASK-001/change-request.md
```

Итого **31 файл**. `reference/**` входит в поставку только на чтение и не изменялся.

**Не входят в поставку** (29 путей, инфраструктура и переходы workflow):

```
.agents/skills/poc-next-task/SKILL.md
.ai/backlog.md
.ai/project.md
.idea/.gitignore
.koda/**                       (24 файла: commands и skills клиента)
.kodacli/commands/**           (2 файла)
README.md
docs/roadmap.md
specs/TASK-001/review.md
specs/TASK-001/status.json
```

## Влияние

1. Проверка неизменности архитектурного контекста проходит только для части документов: `ARCHITECTURE.md`, ADR, `docs/domain/**`, `docs/business-rules/**`, `docs/open-questions.md`, `docs/verification-strategy.md`, `reference/**` и утверждённые `spec/plan/tasks` совпадают с `base`.
2. Формально AC-001…AC-006 от этого не зависят: реализация TASK-001 сосредоточена в `build.gradle`, `gradlew*`, `gradle/wrapper/**`, `.gitignore`, `src/test/**`, `specs/TASK-001/{implementation,change-request}.md`.
3. Пока состав диапазона не согласован, Reviewer не может подтвердить границы поставки независимо от качества кода, и вердикт остаётся FAIL по процедурной причине. **После решения владельца это препятствие снято.**

## Варианты

**A. Владелец формирует диапазон поставки из разрешённых путей — ВЫБРАН.**
Отдельный коммит либо отдельная ветка с файлами TASK-001 (`build.gradle`, `gradlew`, `gradlew.bat`, `gradle/wrapper/**`, `.gitignore`, `src/test/**`, `specs/TASK-001/implementation.md`, `specs/TASK-001/change-request.md`), а инфраструктурные изменения остаются в истории отдельно. Влияние: чистое процедурное соответствие плану, код не меняется. Риск: минимальный, требует ручной работы владельца с Git.

**B. Владелец расширяет перечень разрешённых путей в `plan.md`.** Отклонён: размывает границу поставки и требует нового цикла утверждения SDD.

**C. Владелец явно постановляет, что диапазон ревью ограничен файлами поставки.** Отклонён: правило пришлось бы применять вручную в каждом раунде вместо однозначного диапазона.

## Требуемое действие владельца

Состав коммита формирует владелец. Проверить манифест можно командами:

```sh
# 1. Состав поставки: должен совпасть с перечнем выше (31 файл)
git diff --name-only <base> <candidate> -- \
  settings.gradle build.gradle gradlew gradlew.bat gradle/wrapper .gitignore \
  src/test specs/TASK-001/implementation.md specs/TASK-001/change-request.md

# 2. Остаток вне поставки: инфраструктура, не относящаяся к TASK-001
git diff --name-only <base> <candidate> | grep -vxF -f <манифест-поставки>

# 3. Отсутствие изменений эталона и архитектурного контекста
git diff --exit-code <base> <candidate> -- \
  reference/ ARCHITECTURE.md .ai/adr/ docs/domain/ docs/business-rules/ \
  docs/open-questions.md docs/verification-strategy.md \
  specs/TASK-001/spec.md specs/TASK-001/plan.md specs/TASK-001/tasks.md
```

Для повторного ревью владелец указывает Reviewer диапазон, ограниченный путями поставки. Замечание 2 review attempt 3 закрыто этим решением; замечание 1 закрыто исправлением в [implementation.md](implementation.md) (раздел 2).
