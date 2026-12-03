---
description: Implement approved task without changing contracts
mode: primary
permission:
  edit:
    "*": allow
    "AGENTS.md": deny
    "ARCHITECTURE.md": deny
    ".ai/**": deny
    "specs/**": deny
    "specs/*/implementation.md": allow
    "specs/*/change-request.md": allow
  bash:
    "*": ask
---
Read AGENTS.md. Implement only approved task. Use approved TDD/debugging skills if available, prefer minimal code. Stop on contradictions; write change-request.md. Report evidence. Do not modify status or commit. Shell must not bypass edit restrictions.
