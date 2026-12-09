# CR — TASK-002 не может быть реализован: DRAFT и неутверждённый контекст

| Поле | Значение |
| --- | --- |
| Task | TASK-002 |
| Spec revision | `status.json` attempt 0, `hashes` отсутствуют |
| Стадия | Implement gate (`/implement`), до чтения кода |
| Дата | 2026-12-09 |
| Статус | **Human decision pending** |

## Наблюдаемое противоречие и evidence

1. Команда реализации требует `APPROVED`, фактический статус — `DRAFT`.
   - `python3 scripts/workflow.py check TASK-002` → `DRAFT`, exit 0.
   - `specs/TASK-002/status.json`: `{"status": "DRAFT", "attempt": 0}`, без `base` и `hashes`. Утверждение задачи — исключительное действие человека.
2. Утверждаемый контекст не зафиксирован в Git, поэтому `approve` в текущем виде невозможен.
   - `git status --porcelain`: `?? specs/TASK-002/` (spec/plan/tasks/status), `M specs/TASK-001/status.json`, `M docs/business-rules/merge-rules.md`, `M docs/domain/route-topologies.md`, `M .ai/backlog.md`, `M ARCHITECTURE.md`, `M docs/open-questions.md`, `M docs/roadmap.md`.
   - `workflow.py approve` вызывает `clean()` и завершается ошибкой при непустом `git status --porcelain`.
   - Ссылки спецификации `merge-rules.md#срез-task-002--sea--rail--drop-off` и `route-topologies.md#срез-ningbo--москва` существуют только в рабочем дереве: `git show HEAD:docs/business-rules/merge-rules.md` и `git show HEAD:docs/domain/route-topologies.md` этих разделов не содержат. На `HEAD` контракт TASK-002 не воспроизводим.
3. Ключевые границы среза сами объявлены предложением к утверждению, а не решением.
   - `plan.md`: «Предложение для утверждения — один процесс и существующий Gradle-модуль», «Предложенные в плане границы PU, рабочий контракт кандидата и правила сверки выносятся на утверждение владельца» (`spec.md`, раздел «Вопросы дальнейшего охвата»).
   - Открыты: владелец Drop Off/выделение PU, точный SQL при нескольких Drop Off, источник двух лишних пар 139.
4. `TASK-001` числится `ACCEPTED` только в незакоммиченном `status.json`; `HEAD` содержит `READY_FOR_REVIEW`. Ссылка спецификации «TASK-001 принят владельцем» опирается на незафиксированное состояние.

## Варианты, влияние, рекомендация

- **A (рекомендуется).** Человек коммитит `specs/TASK-002/` вместе с изменёнными `docs/` и `ARCHITECTURE.md`, проверяет содержимое на `HEAD`, затем выполняет `python3 scripts/workflow.py approve TASK-002`. После этого `/implement` применим. Влияние: реализация не начинается до утверждения; SDD и контекст воспроизводимы.
- **B.** Человек меняет охват/границы (PU, Drop Off, обработка неоднозначных операций), затем повторно утверждает. Влияние: возможна правка spec/plan/tasks до `approve`.
- **C.** Реализация без утверждения. Отклоняется: нарушает AGENTS.md и `workflow.py` (нет `hashes`, нечем проверять заморозку спецификации).

## Ограничения

Реализация не начата. `status.json`, spec/plan/tasks и Git history не изменялись; создан только этот CR. Тесты не запускались, AC не проверялись. Out-of-scope: любые правки `reference/`, baseline-тестов TASK-001 и утверждённых контрактов.
