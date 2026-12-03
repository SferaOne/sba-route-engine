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
