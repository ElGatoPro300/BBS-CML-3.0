---
trigger: model_decision
description: Opt-in Cursor + Antigravity CLI (agy) subagent mode. Apply when the user asks for CLI mode / CLI + Cursor / modo CLI / use agy / CLI eco. Canonical spec: docs/architecture/subagent-agy.md
---

# Subagent AGY (Cursor + Antigravity CLI)

**Canonical deep-dive:** [`docs/architecture/subagent-agy.md`](../../docs/architecture/subagent-agy.md)

## When this rule applies

Attach / follow this rule when the user activates CLI mode (examples: `Use CLI mode`, `Use CLI + Cursor`, `Usa modo CLI`, `Usa modo cursor + CLI`, `Aplica el modo CLI`, `use agy`).

**CLI eco** (additive; implies CLI): `CLI eco`, `modo CLI eco`, `activar modo CLI eco`, `Use CLI + eco`, `Usa modo CLI + modo eco`. Eco = prep (Auto + optional cheap Gemini `agy`) then execute (Media/Fuerte/Muy fuerte with minimal premium calls). Protects **premium** Cursor API — not Auto decoration. See deep-dive §5.1.

If CLI mode is **not** activated for the turn → do **not** call `agy`; use Cursor only.

When wrapping up and **naming the next** plan row that is Media / Fuerte / Muy fuerte, **briefly suggest** CLI eco (do not auto-start without activation). Skip that suggestion on Auto→Auto hops. See §5.2.

## Quick contract

1. **Break-even first (§3.1):** skip `agy` on Auto-sized / trivia work even if CLI mode is on. Prefer Cursor-only below break-even. CLI research-only often **raises** Auto spend (orchestration tax).
2. Cursor orchestrates; `agy -p "..."` / `agy --print "..."` runs **narrow**, preferably **one** subtarea from repo root. Pass a short Cursor-verified context summary; tell `agy` not to invent missing facts.
3. Default `agy` model: **Gemini 3.8** (developer may later switch default to Gemini 3.7).
4. Default **research / read-only / stdout only**; no `--dangerously-skip-permissions`. Docs and code → Cursor. `agy` may write **only** if the user’s prompt **explicitly** authorizes write/edit/implement work for that turn.
5. Expected stdout: **Digest** / Findings / Risks / Open questions / Suggested next steps — digest, not dump.
6. **Do not re-ingest:** Cursor keeps the Digest; do not paste raw bulky stdout into the thread or re-read whole trees `agy` already covered.
7. Cursor + FEATURE-RULES + architecture docs **win** over `agy`.
8. If `agy` fails or soft-denies a tool (empty stdout / `jetski` notice) → short non-blocking warning → continue Cursor-only (no retry loops); **end the reply** with failed + why + fix (deep-dive §7). For **self-inspect** turns, configure local allow **up front**: `read_file(<clone>/)` + `command(*)` + strong deny (see deep-dive §4). Prefer native `view_file` / `grep_search`; context-only turns need no shell allow.
9. If **CLI eco**: finish prep before premium execute; skip eco ceremony on Auto-sized slices; prep prepares, it does not simulate the whole high-tier result.
10. After any turn where `agy` **actually ran**, report remaining **Gemini** and **Claude + GPT** quota % via `agy --print "/usage"` (optional `--output-format json`). Skip the footer if no `agy` call ran.
11. **Delete** every ephemeral `agy-*.txt` prompt file you created outside the repo once that research batch is done — before the final reply. Never commit prompt scratch files to the repo.

Optional headless **`permissions.allow`** example (local `~/.gemini/antigravity-cli/settings.json`, generic paths — **not** committed to the repo): deep-dive §4 “Headless tool permissions”.

Full break-even, digest, permissions, eco, failure footer, and quota: see the deep-dive.
