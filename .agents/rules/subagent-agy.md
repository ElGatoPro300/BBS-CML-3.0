---
trigger: model_decision
glob:
description: Opt-in Cursor + Antigravity CLI (agy) subagent mode. Apply when the user asks for CLI mode / CLI + Cursor / modo CLI / use agy. Canonical spec: docs/architecture/subagent-agy.md
---

# Subagent AGY (Cursor + Antigravity CLI)

**Canonical deep-dive:** [`docs/architecture/subagent-agy.md`](../../docs/architecture/subagent-agy.md)

## When this rule applies

Attach / follow this rule when the user activates CLI mode (examples: `Use CLI mode`, `Use CLI + Cursor`, `Usa modo CLI`, `Usa modo cursor + CLI`, `Aplica el modo CLI`, `use agy`).

If CLI mode is **not** activated for the turn → do **not** call `agy`; use Cursor only.

## Quick contract

1. Cursor orchestrates; `agy -p "..."` runs **narrow** subtareas from repo root. Pass a **short Cursor-verified context summary**; tell `agy` not to invent missing facts (put unknowns under Open questions).
2. Default `agy` model: **Gemini 3.8** (developer may later switch default to Gemini 3.7).
3. Default **research / read-only / stdout only**; no dangerous permission flags. Docs and code → Cursor. `agy` may write **only** if the user’s prompt **explicitly** authorizes write/edit/implement work for that turn (CLI mode alone is not enough).
4. Expected stdout: Findings / Risks / Open questions / Suggested next steps.
5. Cursor + FEATURE-RULES + architecture docs **win** over `agy`.
6. If `agy` fails → continue Cursor-only; **end the reply** with a short report: that it failed, **why**, and **how to fix** (see deep-dive §7). Do not hide a failed call.
7. After any CLI-mode `agy` work in the turn, report remaining **Gemini** and **Claude + GPT** quota % via `agy --print "/usage"` (optional `--output-format json`). Do not block on interactive `/usage` TUI. `agy-usage` is optional fallback only.

Full permissions, model mapping, prompt skeleton, failure footer, and quota footer: see the deep-dive.
