---
description: Resolve review findings without changing specification
agent: implementer
---
Task ID: $ARGUMENTS (exactly one TASK-NNN). Read AGENTS.md and specs/<task-id>/status.json, spec.md, plan.md, tasks.md. Run `tk-check <task-id>`. If the shell does not load aliases, run `python3 "$HOME/.workflow/workflow.py" check <task-id>`. Require status REWORK_REQUIRED. Read review.md and address findings. Run agreed tests; write implementation.md using template. If blocked write change-request.md. Do not change status, spec or Git history. Human submits result.
