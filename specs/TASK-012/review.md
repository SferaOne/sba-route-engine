# TASK-012 — независимое ревью, попытка 3

**Вердикт Reviewer — PASS.** Подтверждены AC-001–AC-004. Обе доработки по AC-002 проверены отдельными запусками упакованного JAR.

| Поле | Значение |
| --- | --- |
| Статус workflow | `READY_FOR_REVIEW` |
| Base | `2ebf1a9b087653da9f8ffd66356d5aeed3b5b748` |
| Кандидат | `64e5801da4862e4c18313e79356c095c6a1b6562` |
| Принятый эталон | TASK-010, `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09` |

## Проверка доработок

| Замечание | Независимая процессная проба |
| --- | --- |
| Дубликат ID между `direct` и `endtoend` | Два отдельных CSV со своими SHA-256 и числом строк содержат одинаковый ID `2000000000`. Каждая замена по отдельности дала `0`. Вместе CLI вернул `1` и пустой stdout. В stderr указаны путь манифеста, обе роли и причина `Duplicate rate id 2000000000`. |
| `buildMoment` с именованной зоной | `2024-04-05T00:00:00[Europe/Moscow]` и `2024-04-05T00:00:00+03:00[Europe/Moscow]` дали `0`, пустой stderr и тот же TSV, что контрольное смещение `+03:00`. Локальное время без зоны и неизвестная зона дали `1`, пустой stdout и диагностику с путём манифеста и полем `buildMoment`. |

Проверки попытки 1 повторены. Запись stdout в `/dev/full`, синтаксическая ошибка properties и абсолютный `direct.path` дали `1` с диагностикой причины. В двух пробах манифеста stdout пуст. Ревью попытки 2 доступно через `git show 1f77b8c:specs/TASK-012/review.md`. [Процессные пробы](/tmp/sba-task012.review3.74BfgY/process-review.log) · [Пробы доработок](/tmp/sba-task012.review3.74BfgY/edge-review.log)

## Уточнение владельца по AC-002

`date_to > now()::date` ограничивает расчёт действующими ставками. Дерево хранит их срез на дату расчёта. Для поиска по уже истёкшим ставкам нужен срез, построенный в период их действия. Дата готовности в `getRateList` имеет тип `date`. Поле `buildMoment` в манифесте фиксирует момент расчёта контрольного среза для воспроизводимости. Сравнение принятых исходников и тестов подтверждает сохранение условий отбора. [SQL отбора Rail](../../reference/sql/fillfn_prc_rate_tree_tr.sql#L67) · [Дата готовности](../../docs/business-rules/sql-traceability.md#входной-контракт-getratelist)

## Доказательства по критериям

| Критерий | Результат |
| --- | --- |
| AC-001 | Офлайн-сборка создала обычный JAR. Отдельный процесс Corretto 21.0.5.11.1 из временного каталога с абсолютными путями вернул `0`, 30 788 байт TSV и пустой stderr. `Main-Class` и `javap` подтвердили публичный `main`. Прямой вызов класса через `java -cp` дал тот же TSV. |
| AC-002 | Независимый CSV-разбор сверил восемь ролей, SHA-256 и 489 605 логических строк с утверждёнными входами TASK-004. Проверены момент `2024-04-05T00:00:00+03:00`, Drop Off 259, агент 8332, пустой NAK, `MissingColumns=(0,false,0)` и допущение о полноте справочников. Подмена хеша, числа строк и отсутствие роли дали `1`, ошибочный `--from abc` дал `2`. Все четыре пробы дали пустой stdout и диагностику поля или источника. Явный `--from-ext-id 0` и сдвиг момента на 15 мая дали только заголовок. |
| AC-003 | Вновь скомпилированная проба на принятом TASK-010, stdout JAR и `expected.tsv` совпали по всем девяти полям и кратности 330 строк. Сравнитель структуры TASK-008 применён к моделям из stdout JAR. Сохранённый SQL подтвердил 253 ключа и 735 деталей без расхождений. Остальные 77 кандидатов вошли в полное сравнение с TASK-010. Запрос с отправлением 2147483647 дал `0` и только заголовок (88 байт). |
| AC-004 | Принятый поиск, зависимости, тесты, эталоны и утверждённые документы совпадают с baseline. Относительно попытки 2 добавлены два теста. Все 231 принятый тест и `system-out` всех 32 базовых наборов совпали с независимо полученным JUnit XML точной ревизии TASK-010 из предыдущего ревью. Каждый полный прогон кандидата дал 251 тест, целевой прогон — 20. Отказов, ошибок и пропусков нет. |

## Команды и артефакты

Временный Git-клон кандидата находится в `/tmp/sba-task012.review3.74BfgY/candidate-git`. Использованы существующий локальный кэш Gradle и `JAVA_HOME=/home/maxim/.jdks/corretto-21.0.5`.

| Команда | Exit | Результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-012` и `check TASK-010` | 0 / 0 | Хеши утверждённых SDD совпали, `READY_FOR_REVIEW` / `ACCEPTED` |
| `git diff 2ebf1a9..64e5801`, `git diff 43764f0..64e5801`, проверка защищённых путей | 0 | Защищённые пути совпали |
| `git diff --check` и `git diff --check 2ebf1a9..64e5801` | 0 / 2 | 272 табуляции в конце строк `expected.tsv` кодируют пустой последний столбец. Проверка остальных файлов дала `0` |
| `./gradlew --offline clean build` | 0 | JAR и 251 тест |
| `./gradlew --offline test --tests 'com.sba.routeengine.search.Task012*Test' --rerun-tasks` | 0 | 20 тестов |
| `./gradlew --offline test --rerun-tasks` | 0 | 251 тест |
| `javac --release 21`, `java … Task012ReferenceProbe`, `javap -public` | 0 для каждого вызова | Свежий эталон TASK-010, повтор структурной сверки SQL, сигнатура `main` |
| `python3 process-review.py candidate-git`, `python3 edge-review.py`, `python3 assert-edge.py`, `python3 compare-review.py` | 0 для каждого вызова | Источники снимка, сквозные пробы, мультимножество TSV и сверка JUnit XML |

Из каталога доказательств штатный запуск воспроизводится командой `"$JAVA_HOME/bin/java" -jar "$PWD/process-probe.jar" --manifest "$PWD/candidate-git/src/test/resources/task-012/snapshot.properties" --from 2 --to 72 --unit-type 8`. [Сценарий Gradle](/tmp/sba-task012.review3.74BfgY/gradle-review.sh) · [Коды Gradle](/tmp/sba-task012.review3.74BfgY/gradle-exits.log) · [Сводка XML](/tmp/sba-task012.review3.74BfgY/junit-review.log) · [Проба TASK-010](/tmp/sba-task012.review3.74BfgY/Task012ReferenceProbe.java) · [Сверка SQL](/tmp/sba-task012.review3.74BfgY/sql-review.log) · [TSV JAR](/tmp/sba-task012.review3.74BfgY/valid.stdout)

- SHA-256 проверенного JAR — `5c4c5ee907a25fdf71ec9fd5cb48be5856a2fdf580ae5cb0941f5f907f87f1c7`.
- SHA-256 манифеста — `807c0f4deba33c1825a619bdb51efb463de63b0ba576b44f2a2d1b5c55142327`.
- SHA-256 эталона TASK-010, `expected.tsv` и stdout JAR — `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`.

Запуск Application проверялся прямым вызовом Java-класса. Интерактивный запуск из IDE не выполнялся. Применены закреплённые `verification-before-completion` и `ponytail`. JVM проверена локальным JDK. Внешний JVM-аудитор в `.ai/tools.lock.json` не утверждён. Архитектурных противоречий нет, CR не требуется.
