# Cursor + Antigravity CLI (`agy`) subagents

Opt-in workflow for **BBS CML EDITION 3.0** only: Cursor orchestrates; Antigravity CLI (`agy`) runs **narrow research / investigation subtasks** (critique, review, structured reasoning) so premium Cursor Auto can stretch further. By default `agy` is **read-only**; it must **not** edit the repo unless the user’s prompt **explicitly** authorizes write/code work for that turn. This is **not** a native Cursor↔Antigravity integration and **not** a bypass of FEATURE-RULES.

**Rule stubs (attach / request when activating CLI mode):**

- Cursor: `.cursor/rules/SUBAGENT-AGY.mdc` (`alwaysApply: false`)
- Other agents: `.agents/rules/subagent-agy.md`

---

## 1. Activation (opt-in)

**Default:** Cursor only. Do **not** invoke `agy` unless CLI mode is active for the current user turn.

**Activate** when the user’s message clearly asks for CLI mode, including phrases such as (any language / close variants):

- `Use CLI mode` / `Use CLI + Cursor` / `Cursor + CLI`
- `Usa modo CLI` / `Usa modo cursor + CLI` / `Aplica el modo CLI`
- `Use agy` / `modo agy` / similar explicit requests

**Deactivate** on later turns that do **not** repeat an activation phrase (unless another user rule explicitly overrides this default).

When the user activates CLI mode, load this deep-dive (and the matching rule stub if not already attached) before the first `agy` call.

---

## 2. Roles

| Actor | Responsibility |
|-------|----------------|
| **Cursor** | Orchestrator: plan, choose subtareas, build short prompts, run shell, validate stdout, apply all `docs/` and code changes, enforce FEATURE-RULES + repo architecture. |
| **`agy`** | Research worker: investigation, design critique, blueprint review, structured reasoning. **Stdout only** unless the user explicitly authorizes writes in that prompt. |

**Authority:** Cursor + FEATURE-RULES + architecture docs **always win** if `agy` contradicts them. Treat `agy` like an internal subagent — no requirement to label every finding as “from agy” in the user-facing reply.

---

## 3. Allowed and forbidden work

### Allowed (default — research only)

- Research and investigation (APIs, options, failure modes)
- Critique of designs / blueprints / short excerpts
- Review of small diffs or proposed contracts (advice only; no edits)
- Structured reasoning for a **single** subtask
- Draft *content* suggestions for docs (Cursor writes the actual Markdown files)

### Forbidden by default / Cursor-only

- Any repo writes (code, docs, configs, plans) **unless** the user’s prompt **explicitly** says `agy` may edit / implement / apply changes for that turn
- Multi-file feature implementation (even if writes are authorized — prefer Cursor; keep any authorized `agy` write narrowly scoped)
- Large refactors or “fix everything”
- Writing or rewriting `docs/` / `docs/plans/` (Cursor applies doc edits)
- Skipping FEATURE-RULES Phase 0–2 for non-trivial work
- Dumping full chat history or huge repo blobs into `agy`

### Explicit write authorization (exception)

CLI mode alone does **not** grant write access. Only if the **same user message** clearly authorizes it (e.g. `allow agy to edit …`, `agy may apply this small change`, `permite que agy modifique …`) may Cursor instruct `agy` to touch files — and then only within the scope named in that message. If unclear, keep `agy` read-only.

---

## 4. Shell contract

- **Working directory:** repository root of BBS CML 3.0.
- **Primary invoke:** `agy -p "<prompt>"` (adjust flags if the local CLI differs; verify with `agy --help`).
- **Permissions:** do **not** pass dangerous skip-permission / unrestricted flags. **Default: read-only / stdout-only.** Allow writes only when the user’s prompt explicitly authorized them for that turn, and keep the scope equal to that authorization.
- **Prompt language:** same language as the active Cursor chat (or whichever best preserves working context).
- **Prompt size:** objective + constraints + **short grounded context** (paths, signatures, 5–20 lines of verified facts). No full-plan paste, no dumping chat history, no huge repo blobs.
- **Grounding over invention:** Prefer a **summarized / high-level context pack** that Cursor already verified (what exists, what was tried, exact errors, file paths). Instruct `agy` explicitly: answer only from the provided context + general knowledge; if something is unknown or not in context, say so under **Open questions** — do **not** invent paths, APIs, auth flows, or repo state. When the subtask needs filesystem truth, Cursor should gather facts first (or allow a narrow read-only check) rather than asking `agy` to guess.

### Suggested prompt skeleton

```text
Role: read-only research worker for BBS CML 3.0.
Goal: <one sentence>
Constraints: obey Domain/Adapter + FEATURE-RULES; do not edit any files; stdout only;
  do not invent repo paths, APIs, or facts not present in Context — mark unknowns under Open questions.
Context (Cursor-verified summary — treat as source of truth):
- <bullets: paths, commands tried, exact errors, relevant signatures>
Authorized writes: none
Return exactly:
## Findings
## Risks
## Open questions
## Suggested next steps
```

If (and only if) the user explicitly authorized writes, replace the role/constraints/`Authorized writes` lines with the exact scope from their message. Otherwise always pass `Authorized writes: none`.

### Expected stdout sections

1. **Findings**
2. **Risks**
3. **Open questions**
4. **Suggested next steps**

Cursor reconciles that output with repo rules, then applies any doc/code changes itself.

---

## 5. Models and effort

### Default model

- **Base / Auto default for `agy`:** **Gemini 3.8** (exact Antigravity label may be e.g. `Gemini 3.8 Flash` — confirm with `/model` or `~/.gemini/antigravity-cli/settings.json`).
- If Gemini 3.8 stalls or loops badly in practice, the developer may change the project default to **Gemini 3.7**; update this section when that happens.

Set the model via CLI flags if reliable on the installed build, otherwise via `settings.json` `"model"` before the call. Prefer an explicit model for the call when escalating.

### Effort mapping (example, not a fixed vendor list)

Feature plans (e.g. `docs/plans/modifiers-implementation-phases.md`) use power tiers such as **Auto / Media / Fuerte / Muy fuerte**. Map roughly:

| Plan tier | Typical `agy` choice |
|-----------|----------------------|
| Auto | Gemini 3.8 (default) |
| Media | Gemini 3.8 or Gemini Pro-class if needed |
| Fuerte | Claude Sonnet (Thinking) or Gemini Pro-class |
| Muy fuerte | Claude Opus (Thinking) only when justified |

Medium/high-effort models are **available** but **not mandatory** for every “high reasoning” row — pick the cheapest model that fits the **subtask**, not the parent task label.

There is **no** hard cap on `agy` calls for now; still keep prompts narrow.

---

## 6. Quota report (mandatory after CLI-mode work)

Whenever CLI mode was used in a turn (one or more `agy` calls), **end the Cursor reply** (or the end of that work batch) with remaining Antigravity quota for **both** groups:

1. **Gemini models** — remaining %
2. **Claude and GPT models** — remaining %

Prefer **five-hour** and **weekly** remaining when available (Antigravity tracks them separately per group).

### How to obtain percentages

Prefer the **official non-interactive** slash command via print mode (works with the
same `agy` login / Credential Manager session on Windows):

```bash
agy --print "/usage"
# optional structured parse:
agy --print "/usage" --output-format json
```

Do **not** run interactive `agy` and then type `/usage` in a TUI from Cursor (that
blocks). Print mode returns text lines and, with `--output-format json`, a
`command.data.groups[].buckets[]` payload with `remaining_fraction` and `reset_time`.

**Fallback (optional):** `agy-usage status` / `agy-usage json` only if installed **and**
it can read auth on this machine. On Windows, `agy-usage` often fails because it
expects `~/.gemini/antigravity-cli/antigravity-oauth-token` while `agy` stores the
session in Credential Manager — so **`agy --print "/usage"` is the primary path**.
Keeping `agy-usage` installed is optional; it is not required for CLI-mode quota
reporting once print `/usage` works.

If neither works: print a **non-blocking** line that quota % could not be read, and continue.

### Suggested footer

```text
---
Antigravity quota remaining:
- Gemini models: 5h <n>% · weekly <n>%
- Claude + GPT models: 5h <n>% · weekly <n>%
```

Omit unused fields only if the tool does not expose them; do not invent numbers.

---

## 7. Failure handling

If `agy` is missing, auth fails, rate-limits, hangs, permission-denies, or returns unusable / empty output:

1. **Continue** with Cursor-only behavior for the rest of the turn (do not block the user’s task).
2. Do not retry `agy` in a loop on the same failure.
3. **At the end of the Cursor reply** (after the work summary / quota footer when present), always include a short **`agy` failure report** with three parts:
   - **That it failed** — state clearly that `agy` did not complete usefully this turn.
   - **Why** — the concrete cause from stderr / exit (e.g. missing CLI, auth, rate limit, hang/timeout, empty stdout, headless `read_file` auto-deny, invalid `--model`).
   - **How to fix** — one actionable next step when known (examples below). If the cause is unknown, say so and suggest the smallest diagnostic (`agy --help`, `agy --print "/usage"`, check `~/.gemini/antigravity-cli/settings.json`).

Do **not** hide a failed `agy` call behind a silent Cursor-only fallback. The developer should see failure + reason + fix even when the turn’s code/docs work still finished via Cursor.

### Common causes and fixes

| Symptom | Likely cause | Fix |
|---------|--------------|-----|
| `read_file` / “headless mode cannot prompt” / empty stdout after jetski permission deny | Path not in `permissions.allow`; print mode cannot interactively approve | Add `read_file(<path>/)` under `permissions.allow` in `~/.gemini/antigravity-cli/settings.json` for every tree `agy` must read (e.g. this repo **and** a sibling 2.2 clone). Prefer both `c:/...` and `C:/...` forms on Windows. Or pass a Cursor-verified context pack so `agy` needs no filesystem reads. Do **not** use `--dangerously-skip-permissions` (repo policy + often denied in settings). |
| `invalid model selection` / model not recognized | Wrong `--model` label for this CLI build | Use a label from the error’s “Available models” list (e.g. `Gemini 3.8 Flash (Medium)`). Avoid unsupported `--effort` combos for that model. |
| Auth / login errors | Session expired or Credential Manager gap on Windows | Re-auth with the Antigravity CLI login flow; prefer `agy --print "/usage"` to verify the same session. |
| Rate limit / quota exhausted | Gemini or Claude+GPT bucket empty | Wait for reset (times from `/usage`); switch to a model group with remaining quota, or Cursor-only until reset. |
| `agy` missing / command not found | CLI not on `PATH` | Install / fix Antigravity CLI; confirm `agy --help` from repo root. |
| Hang / timeout / no output | Stuck tool or network | Kill the hung process; retry once with a **narrower** prompt and denser context pack; otherwise Cursor-only. |

### Suggested failure footer

Place after the quota footer (or alone if quota was not collected):

```text
---
agy: failed this turn.
Reason: <exact/summarized stderr or classification from the table above>
Fix: <one concrete step, or "unknown — try …">
Work continued with Cursor-only for the rest of the turn.
```

---

## 8. Scope

- Applies to **this repository (BBS-CML-3.0)** only.
- Do not copy these rules into other repos unless the developer explicitly asks.
- Generic for **any** feature — not modifiers-only.

---

## 9. Checklist (CLI mode turn)

- [ ] User activated CLI mode this turn
- [ ] Subtask is narrow; prompt is small
- [ ] Default model Gemini 3.8 unless escalated / overridden
- [ ] No dangerous `agy` permission flags
- [ ] `agy` read-only unless user explicitly authorized writes this turn
- [ ] Docs / code edits done by Cursor (or only within explicit user-authorized `agy` scope)
- [ ] FEATURE-RULES still obeyed
- [ ] Quota footer (Gemini + Claude/GPT) or non-blocking unavailable note
- [ ] If `agy` failed: end-of-reply report with **failed** + **reason** + **fix** (see §7); work may still continue Cursor-only
