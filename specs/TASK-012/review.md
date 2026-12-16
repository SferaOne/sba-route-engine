# TASK-012 — независимое ревью, попытка 1

| Поле | Значение |
| --- | --- |
| Вердикт Reviewer | **REWORK_REQUIRED** |
| Статус workflow | `READY_FOR_REVIEW` |
| Base | `2ebf1a9b087653da9f8ffd66356d5aeed3b5b748` |
| Кандидат | `3219f69a6909826f2ce49cdc9137cc33fdfddb66` |
| Принятый эталон | TASK-010, `ed76e66213e9932c26a73b3ae1e233d4c7ee8f09` |

Штатная выдача совпала с эталоном TASK-010 по всем девяти полям и кратности. Для приёмки нужно устранить расхождения с контрактом CLI при записи результата и разборе манифеста. Замечания относятся к новой точке входа. Противоречий между принятыми документами и архитектурой не обнаружено. [Спецификация](spec.md) · [План](plan.md) · [Отчёт Implementer](implementation.md)

## Замечания Implementer

1. **P1 · AC-001, AC-003. Ошибка записи TSV возвращает успешный код.** Штатный запрос с перенаправлением stdout в `/dev/full` завершился с кодом `0` и пустым stderr, хотя приёмник отвергает запись. `PrintStream` запоминает ошибку, а `run` после `print` и `flush` безусловно возвращает `0`. Машинный потребитель может принять потерянный или неполный TSV за успешный ответ. Вернуть ненулевой код и указать сбой stdout в stderr при отказе записи. Проверить сквозным запуском с отказом приёмника. [Запись результата](../../src/main/java/com/sba/routeengine/search/RouteEngineCli.java#L68)
2. **P2 · AC-002. Синтаксическая ошибка properties теряет имя источника.** Добавление строки `bad=\uZZZZ` в копию манифеста дало exit `1`, пустой stdout и только `Malformed \uxxxx encoding.` в stderr. `Properties.load` выбрасывает `IllegalArgumentException`, а путь добавляется только при `IOException`. По контракту сообщение должно указать источник и причину. Добавить контекст манифеста при ошибках разбора и проверить путь в stderr. [Чтение манифеста](../../src/main/java/com/sba/routeengine/search/RouteEngineCli.java#L192)
3. **P2 · AC-002. Манифест принимает абсолютный путь CSV.** Замена одного `direct.path` на абсолютный путь к тому же файлу при сохранении SHA и строк дала exit `0`. Для абсолютного аргумента `Path.resolve` возвращает сам аргумент. По утверждённому формату путь каждой роли должен быть относительным к каталогу манифеста. Проверить тип пути, назвать свойство в диагностике и перенести отрицательные тесты на относительные ссылки из временных копий. [Разрешение пути](../../src/main/java/com/sba/routeengine/search/RouteEngineCli.java#L226) · [Копии манифеста в тестах](../../src/test/java/com/sba/routeengine/search/Task012CliProcessTest.java#L190)

## Результаты по критериям

| Критерий | Результат | Независимая проверка |
| --- | --- | --- |
| AC-001 | Штатный запуск подтверждён, ошибка записи открыта | JAR собран офлайн и запущен Java 21 из временного каталога с абсолютными путями к JAR и манифесту. Код 0, stdout 30 788 байт, stderr 0 байт. В JAR объявлен `Main-Class: com.sba.routeengine.search.RouteEngineCli`. `javap` подтвердил `public static void main(String[])`. Запуск этого класса через classpath дал тот же TSV, что и `java -jar`. |
| AC-002 | Требует доработки | Независимый CSV-разбор и SHA-256 подтвердили восемь ролей и 489 605 логических строк. Сверены момент `2024-04-05T00:00:00+03:00`, Drop Off 259, агент 8332, пустой NAK, `MissingColumns=(0,false,0)` и допущение по справочникам. Подмена хеша, числа строк и отсутствие роли дали код 1 с причиной в stderr и пустым stdout. `--from abc` дал код 2 и пустой stdout. Запрос 2 → 72, оборудование 8, с `--from-ext-id 0` дал только заголовок, как и сдвиг момента на 15 мая. Остались замечания 2–3. |
| AC-003 | Эквивалентность подтверждена, ошибка записи открыта | Проба отдельно скомпилирована против принятого исходного кода TASK-010. Python сравнил мультимножества её TSV, поставляемого `expected.tsv` и stdout JAR. Совпали все девять полей 330 строк, в том числе 77 вне публичного среза. Строки stdout преобразованы обратно в модели и проверены принятым сравнителем структуры TASK-008 на входах TASK-006. Расхождений по 253 ключам и 735 деталям нет. Запрос с отправлением 2147483647 дал только заголовок и exit 0. |
| AC-004 | Подтверждён | Состав поставки ограничен новой точкой входа, манифестом JAR, подключением сквозных тестов, новыми тестами, эталоном и документами задачи. Принятый поиск, тестовые файлы, входы, зависимости и SDD сохранены. XML подтверждает все 231 принятое имя и совпадение `system-out` 32 базовых наборов. Два полных прогона кандидата дали по 246 тестов в 35 наборах, целевой прогон — 15 тестов, 0 отказов, ошибок и пропусков. |

## Команды и доказательства

`review_dir=/tmp/sba-task012.review.UBP89i`. Corretto 21.0.5.11.1. Сборка выполнялась в временных Git-копиях принятых ревизий с локальным кэшем Gradle.

| Команда | Exit | Результат |
| --- | ---: | --- |
| `python3 "$HOME/.workflow/workflow.py" check TASK-012` и `check TASK-010` | 0 / 0 | Frozen SDD проверены, `READY_FOR_REVIEW` / `ACCEPTED` |
| `git diff --name-status 2ebf1a9 3219f69`, проверка защищённых путей и совпадения исходной базы с `ed76e66` | 0 | 10 файлов поставки, защищённые пути совпали |
| `git diff --check`, `git diff --check 2ebf1a9 3219f69` | 0 / 2 | В commit diff 272 завершающих табуляции в `expected.tsv` представляют пустой последний столбец. Проверка оставшихся файлов дала 0 |
| Base `./gradlew --offline test --rerun-tasks` | 0 | 231 тест |
| Candidate `./gradlew --offline clean build` | 0 | Сборка JAR и 246 тестов |
| Candidate `./gradlew --offline test --tests 'com.sba.routeengine.search.Task012*Test' --rerun-tasks` | 0 | 15 тестов |
| Candidate `./gradlew --offline test --rerun-tasks`, Python-сверка JUnit XML | 0 / 0 | 246 тестов, все 231 имени baseline совпали |
| `javac --release 21`, `java` для `Task012ReferenceProbe` на точном TASK-010 и для SQL-сверки, `javap -public` | 0 для каждого вызова | Воспроизведён TSV и проверена структура stdout JAR |
| `java -jar <absolute-jar> --manifest <absolute-manifest> --from 2 --to 72 --unit-type 8` из `review_dir`, Python-пробы | 0 для штатного запуска | Коды отрицательных проб и stdout/stderr записаны в журнале. Для отказа приёмника использовано перенаправление stdout в `/dev/full` |

SHA-256 собранного JAR — `8986f3396b1e76e80a1b1b5a372c6f196b16bbe5e3de4e347d00c0f4ed080f75`. SHA-256 манифеста — `807c0f4deba33c1825a619bdb51efb463de63b0ba576b44f2a2d1b5c55142327`. SHA-256 stdout JAR, отдельного эталона TASK-010 и поставленного `expected.tsv` — `53921a55fdba654802d4f1c12029caa2fc11fa7e07a824367e4a0a3d8c0b7dc8`. [Git diff](/tmp/sba-task012.review.UBP89i/paths.txt) · [Лог сборки](/tmp/sba-task012.review.UBP89i/clean-build.log) · [Проба TASK-010](/tmp/sba-task012.review.UBP89i/Task012ReferenceProbe.java) · [TSV JAR](/tmp/sba-task012.review.UBP89i/valid.stdout) · [Процессные пробы](/tmp/sba-task012.review.UBP89i/process-review.log) · [Структурная сверка SQL](/tmp/sba-task012.review.UBP89i/sql-review.txt)

Повторить штатный запуск из другого каталога можно командой `java -jar "$JAR_ABS" --manifest "$MANIFEST_ABS" --from 2 --to 72 --unit-type 8`. Использовать принятый снимок и параметры AC-002. [Сверка JUnit XML](/tmp/sba-task012.review.UBP89i/junit-review.txt) · [Привязка эталона](/home/maxim/Documents/Docs/miSources/java/sba-route-engine/src/test/resources/task-012/reference.properties)

Применены разрешённые `verification-before-completion`, `ponytail` и проверка JVM локальным JDK в режиме чтения.
