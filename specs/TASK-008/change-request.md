# CR — TASK-008 не может быть реализован: статус `DRAFT`

| Поле | Значение |
| --- | --- |
| Task / spec revision | TASK-008, `status.json` attempt 0, `hashes` отсутствуют |
| Стадия | Implement gate, до чтения и изменения кода |
| Дата | 2026-12-14 |
| Статус | **Human decision pending** |

## Наблюдаемое противоречие и evidence

1. Команда реализации требует `APPROVED`, фактический статус — `DRAFT`.
   - `python3 "$HOME/.workflow/workflow.py" check TASK-008` → `DRAFT`, exit 0.
   - `specs/TASK-008/status.json`: `{"task": "TASK-008", "status": "DRAFT", "attempt": 0}`, без `base` и `hashes`.
   - Утверждение задачи — исключительное действие человека (`tk-approve TASK-008`); implementer не вправе менять статус или spec.
2. Утверждаемый контекст не зафиксирован в Git.
   - `git status --porcelain`: `?? specs/TASK-008/`, `M specs/TASK-007/status.json`, `M .ai/backlog.md`, `M docs/roadmap.md`, `?? analysis/`.
   - `workflow.py approve` вызывает `clean()` и при непустом `git status --porcelain` завершится ошибкой «Commit or resolve working tree changes first».
   - `git ls-files specs/TASK-008/` пуст: spec/plan/tasks/status не находятся под версионным контролем, поэтому заморозка спецификации хешами на `HEAD` пока невозможна.
3. Зависимость TASK-007 указана как принятая, но её статус `ACCEPTED` тоже существует только в незакоммиченном `specs/TASK-007/status.json` (`HEAD` содержит `READY_FOR_REVIEW`/иную ревизию). На `HEAD` утверждённый контекст TASK-008 не воспроизводим.

## Варианты, влияние, рекомендация

- **A (рекомендуется).** Человек проверяет и коммитит `specs/TASK-008/`, обновлённый `specs/TASK-007/status.json` и связанные документы, затем выполняет `tk-approve TASK-008`. После `APPROVED` реализация может начаться по плану. Влияние: работа не начинается до утверждения; SDD и зависимости воспроизводимы на `HEAD`.
- **B.** Человек меняет охват, протокол или границы эксперимента, после чего повторно утверждает задачу. Влияние: возможна правка spec/plan/tasks до `approve`.
- **C.** Реализация без утверждения. Отклоняется: нарушает AGENTS.md и workflow (нет `base`/`hashes`, нечем проверять заморозку спецификации).

## Ограничения

Реализация не начата, код и тесты не изменялись. `status.json`, spec/plan/tasks и Git history не изменялись; создан только этот CR. Тесты не запускались, AC не проверялись.
