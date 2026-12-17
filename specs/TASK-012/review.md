# TASK-012 — независимое ревью, попытка 2

**Вердикт Reviewer — REWORK_REQUIRED.** Контрольный запрос воспроизводит принятый поиск. Два замечания по контракту манифеста и диагностике оставляют AC-002 открытым.

| Поле | Значение |
| --- | --- |
| Статус workflow | `READY_FOR_REVIEW` |
| Base | `2ebf1a9b087653da9f8ffd66356d5aeed3b5b748` |
| Кандидат | `43764f080ad3ff615613ce3efdc3e1a06587df4b` |
| Принятый эталон TASK-010 | `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09` |

## Замечания Implementer

1. **P2 · AC-002. Диагностика дубликата ID при объединении `direct` и `endtoend` теряет источники.** В копии манифеста каждой из этих ролей назначен отдельный CSV с одной валидной строкой и одинаковым ID `2000000000`. У каждой роли свой корректный SHA-256 и число строк. С заменой только одной роли оба запуска завершились с кодом `0`. При замене обеих CLI вернул код `1`, пустой stdout и только `Duplicate rate id 2000000000` в stderr. Дубликат выявляется в `RateSet.of` при сборке объекта поиска за пределами пофайловой диагностики `loadSources`. Указать манифест и обе роли в сообщении, сохранить ID и покрыть сквозной пробой. [Контракт диагностики](spec.md#предлагаемый-контракт-cli) · [Объединение ставок](../../src/main/java/com/sba/routeengine/search/RouteEngineCli.java#L166) · [Воспроизведение](/tmp/sba-task012.review2.1x8xB3/edge-review.py)
2. **P2 · AC-002. `buildMoment` с именованной зоной требует числового смещения.** Утверждённая спецификация допускает смещение или часовую зону. При единственной правке `buildMoment=2024-04-05T00:00:00[Europe/Moscow]` CLI ответил `1`, stdout пуст, stderr содержит `property buildMoment: invalid zoned date-time`. С тем же временем и зоной в форме `2024-04-05T00:00:00+03:00[Europe/Moscow]` код `0` и исходные 330 строк. `ZonedDateTime.parse` требует смещение и при наличии имени зоны. Поддержать форму с именованной зоной без смещения и проверить её на том же снимке. [Контракт buildMoment](spec.md#предлагаемый-контракт-cli) · [Разбор](../../src/main/java/com/sba/routeengine/search/RouteEngineCli.java#L211) · [Лог проб](/tmp/sba-task012.review2.1x8xB3/edge-review.log)

Противоречий между утверждёнными документами и архитектурой не выявлено. Замечания относятся к новой точке входа, CR не требуется.

## Уточнение владельца по AC-002

- `date_to > now()::date` ограничивает расчёт ставками, действующими на дату запроса или построения дерева. Ставки, истёкшие к этому моменту, исключаются из расчёта. Для поиска по таким ставкам нужен срез, построенный в период их действия. [SQL отбора Rail](../../reference/sql/fillfn_prc_rate_tree_tr.sql#L67)
- Дата готовности в `getRateList` имеет тип `date`. Поле `buildMoment` в манифесте фиксирует момент расчёта контрольного среза для воспроизводимости. Открытые замечания по AC-002 касаются формата этого поля и диагностики загрузки. [Дата готовности](../../docs/business-rules/sql-traceability.md#входной-контракт-getratelist) · [Контракт манифеста](spec.md#предлагаемый-контракт-cli)

## Замечания попытки 1

| Проба | Фактический результат |
| --- | --- |
| Запрос 2 → 72, оборудование 8, stdout направлен в `/dev/full` | `1`, stderr `stdout: cannot write the TSV result` |
| В манифест добавлено `bad=\uZZZZ` | `1`, stdout пуст, stderr содержит путь манифеста и `cannot parse: Malformed \uxxxx encoding.` |
| `direct.path` заменён абсолютным путём к тому же CSV | `1`, stdout пуст, stderr содержит путь манифеста, `direct.path` и требование относительного пути |

Все три пробы подтверждают исправления. Первое ревью доступно через `git show 6bb8077:specs/TASK-012/review.md`. [Процессный лог](/tmp/sba-task012.review2.1x8xB3/process-review.log)

## Результаты по критериям

| Критерий | Результат | Независимые доказательства |
| --- | --- | --- |
| AC-001 | Подтверждён | Офлайн-сборка создала обычный JAR. Отдельный процесс Corretto 21.0.5.11.1 из временного каталога с абсолютными путями вернул `0`, 30 788 байт TSV и пустой stderr. `Main-Class` и `javap` подтвердили публичный `main`. Прямой вызов класса через `java -cp` вернул тот же stdout. |
| AC-002 | Требует доработки | Python независимо сверил восемь ролей, SHA-256 и 489 605 логических строк через CSV-парсер с TASK-004. Момент `2024-04-05T00:00:00+03:00`, Drop Off 259, агент 8332, пустой NAK, `MissingColumns=(0,false,0)` и допущение о полноте справочников подтверждены. Подмена хеша, числа строк и отсутствие роли дали `1` с диагностикой и пустым stdout. `--from abc` дал `2`, назвал аргумент и оставил stdout пустым. Явный `--from-ext-id 0` и сдвиг момента на 15 мая дали только заголовок. Остаются два замечания выше. |
| AC-003 | Подтверждён | Отдельная Java-проба скомпилирована против точной принятой ревизии TASK-010 и использовала исходный JSON TASK-004. Python сравнил её TSV, stdout JAR и `expected.tsv` по всем девяти полям и кратности 330 строк. Топологии дали 10 / 2 / 139 / 121 / 58 кандидатов. Принятый сравнитель TASK-008 применён к моделям, восстановленным из stdout JAR. Он подтвердил структуру 253 ключей и 735 деталей SQL без расхождений, остальные 77 строк включены в сравнение TASK-010. Запрос с отправлением 2147483647 вернул `0` и только заголовок (88 байт). |
| AC-004 | Подтверждён | Защищённые пути совпадают с baseline. Изменения `build.gradle` ограничены атрибутом `Main-Class` и передачей пути JAR сквозным тестам. JUnit XML подтверждает все 231 принятое имя в 32 наборах, 18 новых тестов и совпадение `system-out` базовых наборов. |

## Команды и доказательства

Сборки выполнены в отдельных Git-клонах на точных ревизиях. `review_dir=/tmp/sba-task012.review2.1x8xB3`. `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`. Gradle использовал копию локального кэша и флаг `--offline`. Первая попытка в песочнице завершилась с `1` из-за недоступности локального сокета Gradle. После запуска вне песочницы прогон из `git archive` завершился с `1` на проверке Git HEAD в `Task008EnvironmentTest`. Повтор в полноценном клоне устранил ограничение среды.

| Команда | Exit | Результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-012` и `check TASK-010` | 0 / 0 | Хеши утверждённых SDD совпали, `READY_FOR_REVIEW` / `ACCEPTED` |
| `git diff --name-status 2ebf1a9..43764f0` и `git diff 3219f69..43764f0` | 0 / 0 | Проверены весь кандидат и доработка. Принятые тесты, эталоны, поиск, зависимости и SDD сохранены |
| `git diff --check` и `git diff --check 2ebf1a9..43764f0` | 0 / 2 | В commit diff 272 завершающих табуляции в `expected.tsv` кодируют пустое последнее поле. Исключение одного TSV из этой проверки даёт `0` |
| Кандидат · `./gradlew --offline clean build` | 0 | JAR и 249 тестов |
| Кандидат · `./gradlew --offline test --tests 'com.sba.routeengine.search.Task012*Test' --rerun-tasks` | 0 | 18 тестов |
| Кандидат · `./gradlew --offline test --rerun-tasks` | 0 | 249 тестов |
| TASK-010 · `./gradlew --offline test --rerun-tasks` | 0 | 231 тест |
| `python3 "$review_dir/compare-review.py"` | 0 | Сверка TSV и JUnit XML, 0 отказов, ошибок и пропусков |
| `javac --release 21`, `java ... Task012ReferenceProbe`, `javap -public` | 0 для каждого вызова | Эталон TASK-010, сверка структуры stdout JAR с SQL, проверка метода `main` |
| `python3 "$review_dir/process-review.py" candidate-git`, `python3 "$review_dir/edge-review.py"` | 0 / 0 | Фактические коды дочерних процессов, stdout и stderr сохранены в логах |

Из `review_dir` штатный запуск воспроизводится командой `"$JAVA_HOME/bin/java" -jar "$review_dir/candidate-git/build/libs/sba-route-engine-0.0.1-SNAPSHOT-plain.jar" --manifest "$review_dir/candidate-git/src/test/resources/task-012/snapshot.properties" --from 2 --to 72 --unit-type 8`. [Сценарий Gradle](/tmp/sba-task012.review2.1x8xB3/gradle-git-review.sh) · [Коды Gradle](/tmp/sba-task012.review2.1x8xB3/gradle-exits.log) · [Сводка XML](/tmp/sba-task012.review2.1x8xB3/junit-review.log) · [Проба TASK-010](/tmp/sba-task012.review2.1x8xB3/Task012ReferenceProbe.java) · [Сверка SQL](/tmp/sba-task012.review2.1x8xB3/sql-review.log) · [TSV JAR](/tmp/sba-task012.review2.1x8xB3/valid.stdout)

- SHA-256 JAR процессных проб — `09aa598c01be0b46a313a4af16463a2223c316486ec644b4f5bddd8aaed2d42f` после `clean build` и `fe3592a43ee641dfe17d9a4076effd05364f81e8db401552f301eb5d963c20ed` после полного перезапуска тестов.
- SHA-256 манифеста — `807c0f4deba33c1825a619bdb51efb463de63b0ba576b44f2a2d1b5c55142327`.
- SHA-256 полученного эталона TASK-010, поставленного `expected.tsv` и stdout JAR — `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`.

Запуск Application проверялся прямым вызовом того же Java-класса, без интерактивного запуска из интерфейса IDEA. Применены закреплённые `verification-before-completion` и `ponytail`. JVM проверена локальным JDK. Внешний JVM-аудитор в `.ai/tools.lock.json` не утверждён.
