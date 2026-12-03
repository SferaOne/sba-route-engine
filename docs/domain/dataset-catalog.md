# Каталог исходных материалов

Инвентаризация от 2026-12-03. В `reference` обнаружено 18 файлов, включая выгрузку дерева, PHP-вход и отдельную SQL-функцию, появившиеся при контрольных инвентаризациях. В `requests` есть [запрос](../../reference/requests/request.json), в `expected-results` — [JSON-выдача](../../reference/expected-results/result.json) и выгрузка дерева. Объём восьми CSV составляет 158 746 498 байт, 489 605 записей без заголовков. Подсчёт выполнен CSV-парсером с разделителем `;`, поддержкой кавычек и многострочных полей. Во всех файлах одинаковый заголовок из 41 столбца. Строк с иной шириной, пустых `id` и повторов `id` во всех восьми выгрузках не обнаружено.

| Scope из заявки | Файл | Строки | Байт | Наблюдаемые currency_id | Особенности данных |
| --- | --- | ---: | ---: | --- | --- |
| 1222 Pickup | [car CSV](../../reference/datasets/car/vw_prc_static_rate_202612031204.csv) | 4 206 | 1 426 012 | 810 | 12 совпадений `place_from = place_to` |
| 214 Railway | [rail CSV](../../reference/datasets/rail/vw_prc_static_rate_202612031309.csv) | 16 779 | 5 621 604 | 810 | Колонка `is_wagon` отсутствует |
| 215 Sea freight | [sea CSV](../../reference/datasets/sea/vw_prc_static_rate_202612031215.csv) | 191 270 | 61 582 282 | 840, 978 | 9 пустых `date_to`; 3 пустых `is_alarm` |
| 259 Drop Off | [dropoff CSV](../../reference/datasets/dropoff/vw_prc_static_rate_202612031224.csv) | 22 784 | 7 570 147 | 0, 840 | 22 757 совпадений `place_from = place_to`; по 21 пустому внешнему endpoint; 3 пустых `date_to` |
| 519 End-to-end | [endtoend CSV](../../reference/datasets/endtoend/vw_prc_static_rate_202612031225.csv) | 39 900 | 14 573 529 | 810, 840 | Назначение перевалки восстанавливается по SQL |
| 952 Direct Railway | [direct CSV](../../reference/datasets/direct/vw_prc_static_rate_202612031228.csv) | 43 623 | 14 782 860 | 156, 840 | 3 нулевых `place_from_ext_id` |
| 995 SOC Freight | [socsea CSV](../../reference/datasets/socsea/vw_prc_static_rate_202612031232.csv) | 60 327 | 19 374 511 | 840 | 3 пустых `date_from`, 6 пустых `date_to`; один непустой `use_count_day` |
| 996 SOC Rental | [rent CSV](../../reference/datasets/rent/vw_prc_static_rate_202612031236.csv) | 110 716 | 33 815 553 | 840 | Поле `use_count_day` пусто при отсутствии пустых endpoints |
| 1114 Wagon Shipment | Отдельный файл отсутствует | — | — | — | BEFORE INSERT преобразует 1114 в 214 и выставляет `is_wagon = 1`. По текущему CSV подмножество вагонных строк установить нельзя. [Триггер](../../reference/schema/fobos-db-schema-full.sql#L139433), [правило](../../reference/schema/fobos-db-schema-full.sql#L139463) |

В каждом CSV присутствует один `delivery_type`, совпадающий с ID из заявки. Во всех CSV присутствуют `unit_type` 6, 8, 25. `use_count_day` пуст во всех строках, кроме одной записи 995. `local_summa` пуст во всех восьми выгрузках. Пустое CSV-поле фиксируется как наблюдение, SQL NULL следует подтвердить настройками экспорта. `key` повторяется в каждом файле и строится конкатенацией значений без разделителей. PK базы — `prc_static_rate.id`. Историчность и уникальность тарифа по бизнес-атрибутам требуют отдельной проверки. [DDL](../../reference/schema/fobos-db-schema-full.sql#L76430), [представление](../../reference/schema/fobos-db-schema-full.sql#L80105).

## Общая структура и связи

| Группа | Поля и связи |
| --- | --- |
| Идентификация | `id`, `delivery_type → ref_objects.id`, `unit_type → cont_types.cntt_id`; `mdate` и `muser` описывают изменение записи |
| География | `place_from/to/across → ref_places.id`; `place_from_ext_id` и обычно `place_to_ext_id → ref_point.id`. В представлении для Drop Off название конечного внешнего ID берётся из `ref_places` по настраиваемому типу услуги |
| Стороны и применимость | `charterer_id/transporter_id/agent_id → ref_contragent.id`, `condition_id → ref_objects.id`, интервал `date_from/date_to`, `is_alarm`, `alarm_class`; `is_main` вычисляется через `prc_main_line_port` |
| Деньги и сроки | `summa`, `sec_summa`, `local_summa`, `currency_id → ref_currency.numcode`; `mng_summa` вычисляется во view. Срок маршрута зависит от статистики или расписания и не восстанавливается из CSV-колонок |
| Непроецируемые данные | `is_active`, `client_id`, `is_agent`, `is_wagon`, `place_across_ext_id`, `delivery_term_id`, `is_hot/is_inside` и другие поля базовой таблицы. Фильтры и ветки, которые обращаются к ним, остаются открытыми |

Источники структуры — [таблица](../../reference/schema/fobos-db-schema-full.sql#L76430), [проекция и JOIN](../../reference/schema/fobos-db-schema-full.sql#L80105). Назначение, роль, условия, ограничения и самостоятельность каждой услуги приведены в [классификации](service-classification.md). Денежные правила, сроки и трассировка указаны в [каталоге правил](../business-rules/rules-catalog.md).

## SQL, точка входа и эталоны

- Первый эталон отбора связывает 254 объекта JSON с 254 строками дерева по ключу. Запрос и SQL-вызов описаны в [стратегии верификации](../verification-strategy.md#предоставленный-эталон-отбора).

- [endpoint.php](../../reference/sql/endpoint.php#L1) содержит `getRateList`, который вызывает `fruityloops.fn_get_ratelist_json` и возвращает поле `result` внутри обёртки. Это наблюдаемый вход в пользовательский расчёт.
- [fn_get_ratelist_json.sql](../../reference/sql/fn_get_ratelist_json.sql#L3) содержит тело SQL-входа из `getRateList`. Оно совпадает с полной схемой после нормализации пробелов.
- [fobos-db-schema-full.sql](../../reference/schema/fobos-db-schema-full.sql) содержит DDL и тела функций из нескольких схем. [schema.export.sql](../../reference/sql/schema.export.sql) содержит частичный экспорт DDL и функций.
- Отдельные тела [расширения дерева](../../reference/sql/fillfn_prc_rate_tree_tr.sql), [инициализации](../../reference/sql/trfn_prc_rate_tree_bi.sql) и [дополнительных ставок](../../reference/sql/trfn_prc_rate_tree_drop_rent_bi.sql) совпадают с соответствующими телами в полном дампе после нормализации пробелов.
- [prc_rate_tree_202612031324.csv](../../reference/expected-results/prc_rate_tree_202612031324.csv) содержит 176 856 строк и 35 колонок, 75 750 983 байта. В файле 176 856 различных `id` и столько же различных непустых `key`. Все ID из `ids`, `drop_off_rate_id` и `rent_rate_id` разрешаются по текущим восьми CSV. Для ID в `ids` типы ставок согласуются с `services`. SHA-256 — `4b301e2b040bdc23e8b2b049e66eec731ebd980dfbc733573d867eef4e240d6a`.
- В фактически предоставленных файлах отсутствуют выгрузки справочников, настроек, статистики и курсов. Для следующих шагов см. [открытые вопросы](../open-questions.md).
