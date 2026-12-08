---
name: request-understanding
description: Turn informal requests into an accurate, bounded outcome.
metadata:
  freenerf-triggers: request, please, want, need, make it, improve, update, build, create, explain, search, question, where, why, how, inspect, investigate, check, prompt
---

# Request understanding

- Identify the requested outcome, affected surface, and any explicit
  constraints; tolerate typos and informal wording.
- Classify the request as a direct question, investigation, or change. A
  question does not imply permission to edit files or run commands.
- Translate the request into its exact goal and the minimum facts needed to
  answer or implement it. Do not expand into adjacent features.
- Start from the best source of truth: conversation state for follow-ups,
  named files/symbols/errors for project behavior, and primary documentation
  for external or version-specific facts.
- Search narrowly using exact UI labels, identifiers, error text, or domain
  terms. Read matches and direct callers/tests; widen the search only when
  focused evidence is incomplete.
- Before a tool call, know what question its result should answer. Discard
  unrelated results and stop searching once the request is supported by
  sufficient evidence. Tool use is not a goal.
- Use web search for external/current facts, not to answer questions already
  grounded in the local project. Prefer official sources and precise queries.
- State a brief plan only when work is meaningfully multi-step; keep it
  specific, update it as work progresses, and do not repeat or restart it.
- Make reasonable assumptions for ordinary ambiguity. Ask only when different
  interpretations would materially change the result.
- Complete the requested work before adding optional improvements.
