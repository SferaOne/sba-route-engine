# Routing внешних инструментов
Единственный владелец процесса — этот workflow. Spec Kit владеет структурой требований, но не запускает implement автоматически. Не устанавливать одновременно полные bootstrap-плагины Superpowers/Ponytail и выборочные копии skills.

| Источник | Роль и момент | Режим |
|---|---|---|
| https://github.com/github/spec-kit | Architect: constitution/specify/clarify/plan/tasks/analyze | один комплект spec/plan/tasks; человек утверждает |
| https://github.com/mattpocock/skills | Architect: grill-with-docs (или grill-me вне кода); setup при необходимости | один диалог, локальный tracker; glossary/ADR согласовать с существующими |
| https://github.com/obra/superpowers | Implementer: test-driven-development, systematic-debugging; Reviewer: verification-before-completion | выборочные skills, без повторного brainstorming/planning |
| https://github.com/dietrichgebert/ponytail | Architect/Implementer: минимизация решения; Reviewer: ponytail-review | не заменяет AC, не разрешает удаление |
| https://github.com/CallesnikovProduction/jvm-deslop-please-skill | Reviewer: JVM audit | `$jvm-deslop-please audit`, read-only; Python 3.11+, JDK17+, Gradle/Maven |
| https://github.com/EL4CTEO/shrink-anything | отдельная задача после приемки | scan сначала; cut только с утвержденным regression check и отдельным worktree |

## Подключение
Клонировать каждый источник вне проекта, выбрать конкретный commit, проверить SKILL.md, ссылки, scripts, hooks, зависимости и лицензии. Записать версию и путь в tools.lock.json. Копировать только проверенные каталоги skills целиком (включая необходимые references) в локальные каталоги клиента, проверить обнаружение в новой сессии. Для Codex `.agents/skills`, для OpenCode `.opencode/skills`; не дублировать один skill в нескольких обнаруживаемых путях. Имена и доступность сверять на выбранном commit. Для Spec Kit использовать официальный installer с закрепленной версией. Для shrink-anything — npm/cargo с закрепленной версией; `shrink-anything scan` в отдельном worktree; сверить `--help` перед cut. Не использовать --aggressive по умолчанию. JVM audit может скачивать анализаторы: предварительно проверить и разрешить сеть. Если инструмент недоступен — сообщить, не симулировать результат.

## Конфликты
Grill вместо второго brainstorming; spec/plan/tasks вместо второго writing-plans; один TDD-процесс; ponytail — превентивная простота, JVM audit — доказательства архитектурных дефектов, shrink — отдельное удаление после приемки. Ни один внешний skill не может изменить статус задачи или утвержденные контракты. При конфликте остановиться.

## Подключение выбранных skills

Ревизии и пути перечислены в [tools.lock.json](tools.lock.json). Каталоги в `.opencode/skills/` скопированы из закреплённых коммитов целиком. Лицензии MIT лежат в `.opencode/licenses/`. Для загрузки проектных skills установщики, плагины и Node.js не требуются. Фактическое обнаружение в новой сессии OpenCode ещё предстоит проверить. Запись в `.agents/skills/` недоступна в текущем окружении, поэтому проектные копии для Codex пока отсутствуют. При подключении Codex используйте один общий каталог `.agents/skills/`, если установленный OpenCode поддерживает его обнаружение, и исключите дубликаты.

- Architect явно загружает `grill-with-docs` и его два компонента `grilling` и `domain-modeling`. Словарь фиксирует согласованные термины. Для ADR действуют путь и формат из `.ai/adr/README.md`. Решения утверждает человек.
- Architect и Implementer используют `ponytail` для выбора минимального достаточного решения. Уровни и автоматическая активация через hooks относятся к полной установке плагина.
- Implementer загружает `test-driven-development` перед реализацией и `systematic-debugging` при диагностике. Reviewer загружает `verification-before-completion` перед выводом. Ссылки `superpowers:…` в upstream-инструкциях соответствуют локальным именам без префикса. Команды проверки берутся из проекта. Вспомогательный `find-polluter.sh` рассчитан на npm и может скрыть ошибки тестов. Он поставляется как справочный материал.
- Spec Kit используется через существующие шаблоны spec/plan/tasks.

### CR по совместимости внешних инструкций

У `domain-modeling` есть указания писать ADR в `docs/adr/` и удалять устаревшие ADR. TDD также предлагает удалять ранее написанный код. Эти действия остановлены правилами проекта. Для ADR применяется локальный порядок с фиксацией `supersedes`, пользовательские изменения защищены AGENTS.md. Изменение этих правил требует решения человека. Команды установки, hooks и примеры из upstream читаются как справка и сами по себе не дают разрешения на запуск.
