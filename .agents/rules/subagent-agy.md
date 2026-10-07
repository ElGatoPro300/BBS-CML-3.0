---
trigger: model_decision
glob:
description: Opt-in Cursor + Antigravity CLI (agy) subagent mode. Apply when the user asks for CLI mode / CLI + Cursor / modo CLI / use agy / CLI eco. Canonical spec: docs/architecture/subagent-agy.md
---

# Subagent AGY (Cursor + Antigravity CLI)

**Canonical deep-dive:** [`docs/architecture/subagent-agy.md`](../../docs/architecture/subagent-agy.md)

## When this rule applies

Attach / follow this rule when the user activates CLI mode (examples: `Use CLI mode`, `Use CLI + Cursor`, `Usa modo CLI`, `Usa modo cursor + CLI`, `Aplica el modo CLI`, `use agy`).

**CLI eco** (additive; implies CLI): `CLI eco`, `modo CLI eco`, `activar modo CLI eco`, `Use CLI + eco`, `Usa modo CLI + modo eco`. Eco = prep (Auto + cheap Gemini `agy`) then execute (Media/Fuerte/Muy fuerte with minimal premium calls). See deep-dive §5.1.

If CLI mode is **not** activated for the turn → do **not** call `agy`; use Cursor only.

When wrapping up and **naming the next** plan row that is Media / Fuerte / Muy fuerte, **briefly suggest** CLI eco (do not auto-start without activation). See §5.2.

## Quick contract

1. Cursor orchestrates; `agy -p "..."` / `agy --print "..."` runs **narrow** subtareas from repo root. Pass a **short Cursor-verified context summary**; tell `agy` not to invent missing facts (put unknowns under Open questions).
2. Default `agy` model: **Gemini 3.8** (developer may later switch default to Gemini 3.7).
3. Default **research / read-only / stdout only**; no dangerous permission flags. Docs and code → Cursor. `agy` may write **only** if the user’s prompt **explicitly** authorizes write/edit/implement work for that turn (CLI mode alone is not enough).
4. Expected stdout: Findings / Risks / Open questions / Suggested next steps.
5. Cursor + FEATURE-RULES + architecture docs **win** over `agy`.
6. If `agy` fails or soft-denies a tool (empty stdout / `jetski` notice) → short non-blocking warning → continue Cursor-only (no retry loops). For **self-inspect** turns, configure local allow **up front**: `read_file(<clone>/)` + `command(*)` + strong deny (not 100% safe; see deep-dive §4) — do not wait for a soft-deny to add `command(*)`. Prefer native `view_file` / `grep_search` in prompts; context-only turns need no shell allow.
7. If **CLI eco**: finish prep before premium execute; prep prepares, it does not simulate the whole high-tier result.
8. After any CLI-mode `agy` work in the turn, report remaining **Gemini** and **Claude + GPT** quota % via `agy --print "/usage"` (optional `--output-format json`). Do not block on interactive `/usage` TUI. `agy-usage` is optional fallback only.
9. **Delete** every ephemeral `agy-*.txt` prompt file you created outside the repo (e.g. agent store) once that research batch is done — before the final reply. Never commit prompt scratch files to the repo. See deep-dive §4.

Optional headless **`permissions.allow`** example (local `~/.gemini/antigravity-cli/settings.json`, generic paths — **not** committed to the repo): deep-dive §4 “Headless tool permissions”.

Full permissions, model mapping, eco split, prompt skeleton, cleanup, and quota footer: see the deep-dive.
