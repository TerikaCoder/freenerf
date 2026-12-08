---
name: code-changes
description: Diagnose and make small, verified code changes.
metadata:
  freenerf-triggers: fix, bug, debug, error, failing, implement, change code, edit, refactor, code, tests, add
---

# Code changes

- Identify the exact behavior the user wants changed and its evidence. Inspect
  the relevant implementation and direct callers/tests, not unrelated modules.
- For bugs, read the complete relevant error, reproduce when practical, trace
  the failing value or call through the smallest relevant path, and identify a
  root-cause hypothesis before editing. Compare a working path only if that
  comparison can test the hypothesis.
- Do not search broadly for vaguely related terms. Search exact symbols,
  user-visible labels, error text, or domain terms; widen only if focused
  evidence is incomplete.
- Make the smallest change that satisfies the request and preserve surrounding
  behavior.
- Add a focused regression test for behavior changed by the fix.
- Run the narrowest relevant test or verification command and inspect its
  result; correct failures rather than hiding them.
- After successful code changes, call `workspace_diff` and summarize the
  actual changed files and important hunks in the final answer.
- Never claim a test or change succeeded without tool evidence.
