# TASK-006 — независимое ревью, попытка 2

| Поле | Значение |
| --- | --- |
| Дата | 11 декабря 2026 г. |
| Base | `30e11da0e220034c3a160f4aae60c04937b643cc` |
| Candidate | `67b464512a8ff1987d35155eaaba54e297625536` |
| Статус workflow | `READY_FOR_REVIEW` |
| Вердикт Reviewer | **PASS** |

Подтверждены AC-001–005. Все три замечания [первой попытки](#task-006--независимое-ревью) закрыты повторными пробами. На сохранённом снимке совпали 253 маршрута, 735 деталей и все места доставки. Противоречий с утверждёнными контрактами и архитектурой не выявлено. CR не требуется. [Спецификация](spec.md) · [План](plan.md) · [Отчёт Implementer](implementation.md)

## AC-001. Источники и общий срез

Независимый Python-разбор JSON и CSV подтвердил 11 SHA-256 по манифесту и число строк каждой из восьми входных выгрузок. Запрос от 2024-04-03 сохраняет направление 2 → 72, оборудование 8 и `client_id=112`. Момент построения по манифесту — 2024-04-05T00:00:00+03:00. Из 254 объектов и 738 деталей числовой фильтр оставляет 253 уникальных ключа и 735 деталей. Исключён один объект с `client_id=112` и ключом `4ba60002d85ccb7d3c63a3ad7ad51ac2`. В дереве 176 856 строк. На каждый ключ среза приходится одна строка, базовая доставка 72 и совпадающая с JSON дата `date_to`.

Повторная проба предиката подтвердила приём `0` и `0.0` и исключение `0.5`, `4294967296`, строки `"0"`, `112` и `-99`. Замечание по усечению `client_id` закрыто. [Предикат](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L483) · [Манифест](../../src/test/resources/task-004/sources.json)

## AC-002. Фактические кандидаты и кратность

Отдельная Java-проба вызвала `JointSearchOrchestrator` из полного набора входов манифеста. Из 330 кандидатов каждый из 253 общих ключей представлен ровно один раз. Упорядоченные ID, типы плеч, базовые места и допустимость выбранных операций совпали с таблицей, независимо прочитанной из дерева. У 952 и 519 наборы операций пусты. На сохранённом снимке отсутствующие, повторные и несовпадающие ключи — `[]`.

Вне общего среза 77 ключей, включая индивидуальный. Из них 32 Sea → Rail, 25 SOC Sea → Rail и 20 Sea → Road. Список из независимой пробы совпал со всеми тремя прогонами JUnit. Он приведён в `outside-keys.txt` архива и совпадает со [списком первой попытки](#ac-002-фактические-кандидаты).

При удалении и повторном добавлении кандидата `923067f2fbad43c4cb6631dbbfdae021` на отдельных копиях интеграционный тест вернул конкретный ключ, `field=key` и `actual=missing` либо `actual=repeated x2` до проверок общих счётчиков. Замечание по диагностике закрыто. [Интеграционная проверка](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L270)

## AC-003. Проекция доставки и детали

Кандидат строит проекцию места доставки из Java `operationPlace` для Sea → Road и `placeTo` для остальных топологий. Типы деталей берутся из Java-плеч и фактического типа выбранной операции. В независимой сверке по ключам разница по местам и мультимножествам 735 пар `(id, type_id)` пуста. У 38 Sea → Road место 65 встречается 21 раз, место 59 — 17 раз. У остальных 215 маршрутов место доставки 72. В порядке матрицы подтверждены 107, 96, 38, 10 и 2 маршрута, 145 привязок Drop Off и 96 привязок Rent. Замечание по источнику проекции закрыто повторением мутаций Java-полей. [Проекция и детализация](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L662) · [Матрица](../../docs/verification-strategy.md#матрица-task-006--общие-ставки)

## AC-004. Мутации на копиях

Перестановки объектов и деталей приняты. Повторные локальные пробы на копиях подтвердили отказ с ключом, полем, ожидаемым и фактическим значением.

| Мутация | Ключ | Поле |
| --- | --- | --- |
| Пропуск ключа | `route-direct` | `key` |
| Повтор ключа | `route-direct` | `key` |
| Подмена ID операции | `route-road` | `operationIds` |
| Подмена места в JSON | `route-road` | `jsonBasePlaceTo` |
| Подмена типа детали и лишний повтор детали | `route-road` | `details` |
| Java `operationPlace` 59 → 65 | `route-road` | `jsonBasePlaceTo` |
| Java-тип плеча 1222 → 214 | `route-road` | `details`, `jsonBasePlaceTo` |

## AC-005. Сборка, baseline и область поставки

На Corretto 21.0.5 офлайн-сборка и полный прогон выполнили одни и те же 168 тестов в 22 наборах. Целевой прогон выполнил 8 тестов из 8. По JUnit XML во всех прогонах 0 отказов, ошибок и пропусков. Baseline содержит 160 тестов. Его исходники и ресурсы совпадают с base.

В `base..candidate` четыре пути. Поставка Implementer состоит из `Task006PublicRatesTest.java` и `implementation.md`. Исторические изменения включают отчёт первой попытки в коммите `3b65186` и шаги workflow, записанные в `status.json`. Отчёт первой попытки совпадает с версией из `3b65186`. В коммите кандидата статус `REWORK_REQUIRED`, в рабочем workflow `READY_FOR_REVIEW` для попытки 2 и SHA кандидата. SHA-256 рабочего статуса — `1a3483fdd8b6848d1c88a4b3905d89b504062c742107549f5fdc997b70c3b500`. Замороженные spec/plan/tasks, исходные данные, production-код, сборка и зависимости совпали с base. [Процесс проекта](../../README.md#запуск)

## Команды и коды завершения

Gradle использовал JDK `/home/maxim/.jdks/corretto-21.0.5` и локальную копию кэша первой попытки. Для сокета блокировок прогоны выполнены с разрешением на запуск вне песочницы и с `--offline`.

| Команда | Exit | Результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-006` | 0 | `READY_FOR_REVIEW`, хеши SDD совпали |
| `java -version`, `./gradlew --version` | 0 / 0 | Corretto 21.0.5, Gradle 8.12.1 |
| `./gradlew --offline clean build` | 0 | 22 набора, 168 тестов |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' --rerun-tasks` | 0 | 1 набор, 8 тестов |
| `./gradlew --offline test --rerun-tasks` | 0 | 22 набора, 168 тестов |
| `git diff --name-status <base> <candidate>` | 0 | Тест, отчёт Implementer, предыдущий отчёт Reviewer, статус workflow |
| `git diff --exit-code <base> <candidate> -- . <исключения четырёх путей>` | 0 | Прочие пути совпали |
| `git diff --exit-code <base> <candidate> -- specs/TASK-006/status.json` | 1 | Зафиксированы переходы workflow |
| `git diff --exit-code 3b65186 <candidate> -- specs/TASK-006/review.md` | 0 | Предыдущий отчёт совпал |
| `git diff --diff-filter=MDRT --exit-code <base> <candidate> -- src/test/` | 0 | Тесты baseline и их ресурсы совпали |
| `git diff --exit-code <candidate> -- . ':!specs/TASK-006/status.json' ':!specs/TASK-006/review.md'` | 0 | Проверенные рабочие файлы совпали с кандидатом |
| `git diff --check <base> <candidate>`, `git diff --check` | 0 / 0 | Ошибок пробелов нет |
| `javac -cp <classpath тестов Gradle> -d <tmp> ReviewJoint.java ReviewMutations.java ReviewKeyDiagnostics.java` | 0 | Три независимые Java-пробы |
| `java -Xmx1g -cp <tmp и classpath тестов Gradle> com.sba.routeengine.search.ReviewJoint > candidates.tsv` | 0 | 330 строк фактического поиска |
| `python3 reference_check.py candidates.tsv` | 0 | Источники, ключи, география, детали и операции сверены |
| `java -cp <tmp и classpath тестов Gradle> com.sba.routeengine.search.ReviewMutations` | 0 | Перестановка, мутации и фильтр проверены |
| `java -Xmx1g -cp <tmp и classpath тестов Gradle> com.sba.routeengine.search.ReviewKeyDiagnostics` | 0 | Пропуск и повтор в интеграционной проверке локализованы |
| `python3 check_junit.py` | 0 | XML и список 77 ключей сверены |
| `python3 -m zipfile -t <архив>` | 0 | Архив читается |

## Доказательства и границы

В архиве находятся журналы сборки, JUnit XML, исходники и вывод независимых проб, дифф статуса и список 77 ключей. SHA-256 — `2c5ec8f08b94bf4aacc1d08b6ffb9af48db3539e808619c7f0f6171e875240d9`. [TASK-006-attempt2-evidence.zip](/tmp/sba-task006-attempt2.ujrlG5/TASK-006-attempt2-evidence.zip)

Проверен утверждённый сохранённый срез. Исторический SQL, его финальный отбор, цены, валюты, длительность и ранги находятся за пределами сверки. Применены закреплённые `verification-before-completion` и `ponytail`. В lock-файле JVM-аудит не утверждён. Поставка ограничена тестом и документацией. [Инструменты проекта](../../.ai/tools.lock.json)

---

# TASK-006 — независимое ревью

| Поле | Значение |
| --- | --- |
| Дата | 11 декабря 2026 г. |
| Попытка | 1 |
| Base | `30e11da0e220034c3a160f4aae60c04937b643cc` |
| Candidate | `fa42bbf0f93d5b985f722594b3d8b13005f52536` |
| Статус workflow | `READY_FOR_REVIEW` |
| Вердикт Reviewer | **REWORK REQUIRED** |

На сохранённом снимке независимая сверка подтвердила 253 маршрута, 735 деталей и все места доставки. Сборка и 166 тестов прошли. Для приёмки Implementer должен проверить JSON-проекцию непосредственно по Java-кандидату и исправить диагностику расхождений и фильтр числового нуля. Расхождений данных с утверждёнными контрактами поиска и архитектуры не обнаружено. CR не требуется. [Спецификация](spec.md) · [План](plan.md) · [Отчёт Implementer](implementation.md)

## Замечания для Implementer

1. **P1 · AC-003. Проекция доставки и детали строятся из SQL-дерева.** `expectedRoute` формирует пары из `tree.services()` и типа операции ветки, а `comparePresentation` получает оба места из `ExpectedRoute`. Java-кандидат участвует в этой проверке через ключ. На копии `route-road` изменение Java `operationPlace` с 59 на 65 и отдельная замена Java-типа плеча 1222 на 214 дают пустую разницу в `comparePresentation`. `compareStructure` выявляет оба изменения. По правилам 3–4 спецификации проекцию JSON следует вычислять из `RouteCandidate`. Для Sea → Road использовать `operationPlace`, для остальных топологий — `placeTo`. Пары деталей формировать из `deliveryTypes` и фактического типа подтверждённого ID операции. Строка дерева даёт префикс ID деталей и выбранный ID операции. [Формирование деталей](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L445) · [Проверка представления](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L615)
2. **P2 · AC-002. Общие проверки количества скрывают ключ пропуска и повтора.** В копии списка фактических кандидатов удаление `923067f2fbad43c4cb6631dbbfdae021` останавливает интеграционный тест на сообщении `full controlled candidate set` (330 против 329). Добавление второй копии того же кандидата останавливает его на сообщении `joint candidate keys must be unique` (331 против 330). До списков пропусков и повторов выполнение не доходит. Вывести расхождения с ключом, полем и кратностью до проверок общих счётчиков. [Проверка фактических кандидатов](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L258)
3. **P2 · AC-001. Фильтр принимает числовые значения, отличные от нуля.** `asInt()` усекает число и теряет старшие биты. Локальная проба вернула `true` для `0.5` и `4294967296`. Для `0` и `0.0` результат также `true`, для строки `"0"` — `false`. Сравнивать числовое значение с нулём без преобразования к `int`. На утверждённом снимке дефект не меняет срез. [Фильтр](../../src/test/java/com/sba/routeengine/search/Task006PublicRatesTest.java#L430)

## AC-001. Источники и общий срез

Python `hashlib`, `csv` и `json` подтвердили все 11 SHA-256 по манифесту и число логических строк восьми выгрузок. В сохранённом запросе `client_id=112`, направление 2 → 72, оборудование 8, дата 2024-04-03. Момент построения по манифесту — 2024-04-05T00:00:00+03:00. До фильтра 254 объекта и 738 деталей, после фильтра 253 уникальных ключа и 735 деталей. Исключён ключ `4ba60002d85ccb7d3c63a3ad7ad51ac2` с `client_id=112`. В дереве 176 856 строк. На каждый общий ключ пришлась одна строка, базовая доставка 72 и совпадающая с JSON дата `date_to`. Отдельная проба выявила дефект предиката из замечания 3. [Манифест](../../src/test/resources/task-004/sources.json)

## AC-002. Фактические кандидаты

Отдельная Java-проба вызвала `JointSearchOrchestrator` с восемью входами из манифеста. Python сопоставил её вывод с деревом по ключу. Получено 330 кандидатов и 330 уникальных ключей. Для 253 общих ключей совпали упорядоченные ID и типы плеч, базовые места и допустимость выбранных операций. Для 952 и 519 наборы операций пусты. На снимке списки пропущенных, повторных и несовпадающих ключей пусты. Проба со снятием и добавлением кандидата выявила пробел в диагностике из замечания 2.

До отбора осталось 77 ключей вне среза, включая индивидуальный. Разбивка составляет 32 Sea → Rail, 25 SOC Sea → Rail и 20 Sea → Road. Все 77 ключей из независимой пробы совпали со списком в выводе JUnit. Полный список записан в `outside-keys.txt` в архиве доказательств.

<details>
<summary>77 ключей вне общего среза</summary>

```text
019be1909c7fb8398e1d8de5ac4db85e 046570c722a621a9730e579e295f30d3 05773ce705bc3b59dfffc840a81c6edd
057755132140d48a6e3f8946b2fa0936 0ad50a02ca3f837d8a6f62537de74ce5 0efa3a60e82f8e34b2e8bec10307a60f
0f4e26da7e2c0b7eab2532fdb8cb2654 18cb0c6ab869a5724541bfa2c619e9f0 1d1b55c17a5cd321d314858fc20efddf
26b7e5d05d9eceb25aba0b7c7769a087 26fb40bedffdb752e2ffb9ccc65649d1 27c6ce30663f75a532f1d77b2ebf760f
29136d7c83626c35eb9c1d29411352cd 2c23fb0ff8592677253f797df576fdbe 2c409ef61db649d9e026a0cb63a8347e
2dcd0ad84be39f50ee78033414efb82f 3456344b31ec9840fee75e9617cf2709 34bd2c46a18e5b9240499cda3abaa4a3
3504b1318d3506556ce1166b29e65d40 39cb10ca60fa03efd9faef6942f1e0ce 3ec2fd09e657943339cb4caaeaaf5992
402be68ef4c94d3d459522f95cac2513 416d31dd717cb1de02c2ddde8c1e0b81 45d32e1e68c16674283b924a2d3e7c36
4ba60002d85ccb7d3c63a3ad7ad51ac2 5400c7b596df82c2979b8716e1c8eff6 57109355e0803f5e49c3ed7b3840203f
58352d1ae62f90130f78627f1876c323 58f6a4ce8fcdf661bbb9350b2a729309 624cf2a362186befc9f6a05f16a96496
65a69351eb5443c0f66d903a9d6b58a8 6a5fe7ca67f5aa4d18518aa9984e1252 733e37e25a66b27e052a358a082d50e6
78972114da5550611a0051bd4e16f398 7e5eccd87063853b7f11cdadb11297fa 817fab702a2136286b1f04c4e1a03184
83fc7956ac23ac50f455c03ce00d174a 8430b607564834ea29c9732976601303 874985421edbd28a00226ee700c79671
8db607fd6ab6bc269a1fe483491d6d34 9328300662ab694cadeb4b125ec24ec2 95a75e0b3dce6bda1b517b8dc05d200a
97b48872f5e06f3f5cff840e3e459a23 99bdf6bdd0941d7619781acc5c55f533 9aed16d91acd359dfdadb568032fb665
9eece025acd4cc3d35bfdee127c31df4 9f03b55ed74e76bfddb0f90cccb798d8 9f630059044807126806fee405d1f1a5
a2b719fdf00d267c8016e8bd6d6f8691 a7326625bf533af117a9b115192e08af aaa222de42373df3fbc2e4be0a76b5be
ab12d7422619f8767e3afd7a07caa56d accad0df99073e0f887194e382a69d92 b0f9a2384a1418c3e3d782d08a6982ac
b1836a26eb165cff5556a95b8f03a98f b3a1dbe5389dd422c8c757234629a3ee b615c95d718b7b02a157f8942b5a844f
bd11d90ae1a6a4adf92e4ab827cc13c7 c66eb4f1bebdd87253ca0b9abb1a6e04 ca5eecef2127763b23849345ad4208a0
cf53a0d5ee412b994d760562d49a7ff2 d3318fc108e568044fcd2149621115bc d4f05ae87ae3ff9fe7bbe544b537ca9c
d73feddcad28fc3c7a3dcf097074be29 d827cb7e44a80b0faf460b5dbbe22d78 d9fb1dfc056709f0e72b318af75cdb35
da74623e458c068b417eab3778e4e73c dab35f53ac31dd0c9d701e45cbfb2297 de6e5f30fdd001b4f2c79906637b50c4
e8cf5be98d2c1f5f0ea0b5d2db1cf360 ea20761e2f3824e25df859294b2784a5 ef2b938d77c8e37a0b472b1fb4180607
f360a075d5ea7829761d6a7c7e574df7 f7a9ff7ad78e4f7ad24115c83fe57532 f853b5e87712d1e0a71e66a9c99514ac
fa72bb22c88ee17fb981d040899ef707 fbcb27a05a67d3a38b4bba1c03b8ce16
```

</details>

## AC-003. Места доставки и детализация

В независимой пробе детали построены из Java-плеч и подтверждённого ID операции. Тип операции прочитан из соответствующей CSV-строки. По всем 253 ключам разницы по местам и мультимножествам 735 пар `(id, type_id)` нет. У 38 Sea → Road проекция `operationPlace` даёт 65 для 21 и 59 для 17 маршрутов. У остальных 215 `placeTo` даёт 72. В порядке матрицы получены 107, 96, 38, 10 и 2 маршрута. Сверены 145 привязок Drop Off и 96 привязок Rent. Текущий тест кандидата использует дерево для этой проекции, см. замечание 1. [Матрица](../../docs/verification-strategy.md#матрица-task-006--общие-ставки)

## AC-004. Мутации на копиях

Перестановка маршрутов и строк деталей принята. Локальные пробы сравнителя вернули следующие ошибки.

| Мутация | Ключ | Поле |
| --- | --- | --- |
| Пропуск ключа | `route-direct` | `key` |
| Повтор ключа | `route-direct` | `key` |
| Подмена ID операции | `route-road` | `operationIds` |
| Подмена места в JSON | `route-road` | `jsonBasePlaceTo` |
| Подмена типа детали | `route-road` | `details` |
| Лишний повтор детали | `route-road` | `details` |

Дополнительные пробы Java-полей и интеграционной диагностики приведены в замечаниях 1–2. Все мутации выполнены в памяти.

## AC-005. Сборка, baseline и область поставки

Счётчики JUnit XML проверены для трёх раздельных прогонов. Пропусков, ошибок и отказов не было. Целевой набор содержит 6 тестов. Сборка и полный прогон содержат одни и те же 22 набора и 166 тестов, из них 160 baseline.

В диапазоне `base..candidate` добавлены `Task006PublicRatesTest.java` и `implementation.md`. Единственный другой путь — `status.json` с переходом `DRAFT → APPROVED` и хешами SDD. Этот переход учтён как шаг владельца по README, который предписывает коммитить статус сразу после approve. Рабочий переход в `READY_FOR_REVIEW` существовал до начала ревью и хранит SHA кандидата. Сравнение baseline-тестов и всех прочих защищённых путей дало пустой diff. SHA-256 рабочего статуса до и после ревью — `9c64027d3f3da9f67e32efdf3da7a3d3c2f2087606b1fab36b85b1ff097908ff`. [Процесс проекта](../../README.md#запуск) · [Аналогичная проверка TASK-004](../TASK-004/review.md#контракт-область-изменений-и-инструменты)

## Команды и коды завершения

Gradle запущен с `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`. Первый запуск с обычным кэшем завершился кодом 1 из-за файловой блокировки wrapper в доступном только для чтения каталоге. Версия Gradle успешно проверена с копией локального кэша в `/tmp`. Сборка в песочнице с этим кэшем завершилась кодом 1 при создании сокета блокировок. Итоговые прогоны выполнены с тем же кэшем после разрешения локального сокета и с флагом `--offline`.

| Команда | Exit | Результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-006` | 0 | `READY_FOR_REVIEW`, хеши SDD совпали |
| `java -version` | 0 | Corretto 21.0.5 |
| `./gradlew --version` | 0 | Gradle 8.12.1, JVM 21.0.5 |
| `./gradlew --offline clean build` | 0 | 22 набора, 166 тестов, 59 с |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task006PublicRatesTest' --rerun-tasks` | 0 | 1 набор, 6 тестов, 9 с |
| `./gradlew --offline test --rerun-tasks` | 0 | 22 набора, 166 тестов, 41 с |
| `git diff --name-status <base> <candidate>` | 0 | Два новых файла и переход approve в статусе |
| `git diff --exit-code <base> <candidate> -- . <исключения>` | 1 / 0 | При исключении двух добавленных путей остаётся `status.json`. При исключении также статуса diff пуст |
| `git diff --diff-filter=MDRT --exit-code <base> <candidate> -- src/test/` | 0 | Ранее существовавшие тесты и ресурсы совпадают с base |
| `git diff --exit-code <candidate> -- . ':!specs/TASK-006/status.json' ':!specs/TASK-006/review.md'` | 0 | Проверенные рабочие файлы совпадают с кандидатом |
| `git diff --check <base> <candidate>`, `git diff --check` | 0 / 0 | Ошибок пробелов нет |
| `javac -cp <Gradle test worker classpath> -d <tmp> ReviewJoint.java ReviewMutations.java ReviewKeyDiagnostics.java` | 0 | Пробы скомпилированы с classpath JUnit из Gradle |
| `java -Xmx1g -cp <tmp и Gradle test worker classpath> com.sba.routeengine.search.ReviewJoint > candidates.tsv` | 0 | 330 строк фактического поиска |
| `python3 reference_check.py candidates.tsv` | 0 | Хеши, строки, операции, ключи, география и детали сверены |
| `java -cp <tmp и Gradle test worker classpath> com.sba.routeengine.search.ReviewMutations` | 0 | Воспроизведены результаты мутаций и дефект фильтра |
| `java -Xmx1g -cp <tmp и Gradle test worker classpath> com.sba.routeengine.search.ReviewKeyDiagnostics` | 0 | Воспроизведены преждевременные ошибки двух проверок |
| `python3 -m zipfile -t <архив>` | 0 | Архив читается |

Первая диагностическая попытка запуска Java-проб с вручную собранным classpath из кэша завершилась кодом 1 из-за несовместимых версий Jackson. Повтор выполнен с classpath тестового процесса самого Gradle.

## Доказательства и границы

В архиве находятся исходники независимых проб, JUnit XML, журналы проекции и мутаций, а также список 77 ключей. SHA-256 архива — `29ec7e1683d3964b904e3520f2f1d1bcc6fe549a96bd69450add4010848c3036`. [TASK-006-review-evidence.zip](/tmp/sba-task006-review.rqgBQm/TASK-006-review-evidence.zip)

Проверен сохранённый общий срез. Исторический SQL, его финальный отбор, цены, валюты, длительность и ранги находятся за пределами этой сверки. Применены закреплённые `verification-before-completion` и режим ревью локального `ponytail`. Автоматизированный JVM-аудит отсутствует в утверждённых инструментах по lock-файлу, а изменения ограничены тестом и документацией. [Инструменты проекта](../../.ai/tools.lock.json)
