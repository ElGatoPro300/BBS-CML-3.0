# Cursor + Antigravity CLI (`agy`) subagents

Opt-in workflow for **BBS CML EDITION 3.0** only: Cursor orchestrates; Antigravity CLI (`agy`) runs **narrow research / investigation subtasks** (critique, review, structured reasoning) so **premium** Cursor tiers (Media / Fuerte / Muy fuerte) can stretch further. By default `agy` is **read-only**; it must **not** edit the repo unless the user’s prompt **explicitly** authorizes write/code work for that turn. This is **not** a native Cursor↔Antigravity integration and **not** a bypass of FEATURE-RULES.

**Honest cost framing:** CLI mode does **not** automatically reduce Cursor spend. Default `agy` is research-only, so Cursor still writes almost all code. Orchestrating `agy` (prompt, shell, reconcile) is itself Cursor work. Below the **break-even** (§3.1), CLI mode often **increases** Cursor Auto usage. Savings appear mainly when (a) the plan row is Media / Fuerte / Muy fuerte and eco keeps premium turns few, and/or (b) a single above-break-even `agy` call returns a short digest that Cursor does **not** re-ingest as a full tree dump.

**Rule stubs (attach / request when activating CLI mode):**

- Cursor: `.cursor/rules/SUBAGENT-AGY.mdc` (`alwaysApply: false`)
- Other agents: `.agents/rules/subagent-agy.md`

Community patterns that informed §3.1 / digest rules (Claude Code–centric; do **not** copy their plugins or `--dangerously-skip-permissions` into BBS): [antigravity-for-claude-code](https://github.com/yuting0624/antigravity-for-claude-code), [claude-antigravity-agents](https://github.com/markfulton/claude-antigravity-agents).

---

## 1. Activation (opt-in)

**Default:** Cursor only. Do **not** invoke `agy` unless CLI mode is active for the current user turn.

**Activate CLI mode** when the user’s message clearly asks for it, including phrases such as (any language / close variants):

- `Use CLI mode` / `Use CLI + Cursor` / `Cursor + CLI`
- `Usa modo CLI` / `Usa modo cursor + CLI` / `Aplica el modo CLI`
- `Use agy` / `modo agy` / similar explicit requests

**Activate CLI eco** (additive; implies CLI mode for that turn) when the user also asks for the prep/execute split, including:

- `CLI eco` / `modo CLI eco` / `activar modo CLI eco`
- `Use CLI + eco` / `Usa modo CLI + modo eco` / `CLI mode + eco`
- Close variants that clearly mean “cheap prep, then minimal premium execute”

CLI eco **does not** replace CLI mode; it is a **discipline on top of CLI** for Media / Fuerte / Muy fuerte work (see §5.1). Plain CLI without eco still allows `agy` research, but does not require the two-step split.

**Deactivate** on later turns that do **not** repeat an activation phrase (unless another user rule explicitly overrides this default).

When the user activates CLI mode (with or without eco), load this deep-dive (and the matching rule stub if not already attached) before the first `agy` call.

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

### 3.1 Cost discipline (break-even)

Delegation does **not** save Cursor tokens by itself. Calling `agy` only helps when the offloaded volume **clearly exceeds** spec-writing + shell round-trip + verification overhead. Otherwise Cursor-only is cheaper.

| Situation | Invoke `agy`? |
|-----------|----------------|
| Plan tier **Auto** — small wiring, one panel, icon, strings, localized key, single-method fix | **No** (even if user said “CLI mode”). Stay Cursor-only; mention briefly if skipping `agy` under break-even. |
| Plan tier **Media / Fuerte / Muy fuerte** — design contracts, multi-file logic, dense critique | **Yes**, preferably with **CLI eco** (§5.1): cheap prep, few premium Cursor turns. |
| Any tier but **bulk** read/audit (many files/locales) that returns a **short digest** | **Yes**, one batched call; Cursor must not re-open the whole tree. |
| User activated CLI but the next step is already fully grounded from the prior turn | **Skip** `agy`; do not invent a research call for ceremony. |

**Hard rules when `agy` runs**

1. **Break-even first.** If the subtask is small, self-contained, or judgement-only that Cursor can finish in one short pass → do **not** call `agy`.
2. **Digest in, dump out.** Cursor ingests a **short** structured reply (§4 Expected stdout). Do **not** paste raw bulky `agy` stdout into the chat thread or re-read every file `agy` already inspected (self-inspect). Verify with targeted reads / `git diff` only as needed.
3. **Batch, don’t chatter.** Prefer **one** fully-specified `agy` call per product subtask over many tiny critiques. Each extra call re-taxes Cursor orchestration and often re-taxes Gemini context.
4. **Do not use `--continue` as a cost lever.** Resume only after quota/timeout/partial failure; fresh, larger prompts beat long continued sessions for thrift.
5. **Research-only ≠ Auto thrift.** Cheap Gemini research can still **raise** Cursor Auto spend (orchestration tax). Use CLI primarily to protect **premium** Cursor API (Media / Fuerte / Muy fuerte), not to decorate Auto rows.

If the user activated CLI mode on an Auto-sized slice, Cursor may complete the work **without** `agy` and still report quota only if an `agy` call actually ran (§6).

---

## 4. Shell contract

- **Working directory:** repository root of BBS CML 3.0.
- **Primary invoke:** `agy -p "<prompt>"` (adjust flags if the local CLI differs; verify with `agy --help`).
- **Permissions:** do **not** pass dangerous skip-permission / unrestricted flags. **Default: read-only / stdout-only.** Allow writes only when the user’s prompt explicitly authorized them for that turn, and keep the scope equal to that authorization.
- **Prompt language:** same language as the active Cursor chat (or whichever best preserves working context).
- **Prompt size:** objective + constraints + **short grounded context** (paths, signatures, 5–20 lines of verified facts). No full-plan paste, no dumping chat history, no huge repo blobs.
- **Grounding over invention:** Prefer a **summarized / high-level context pack** that Cursor already verified (what exists, what was tried, exact errors, file paths). Instruct `agy` explicitly: answer only from the provided context + general knowledge; if something is unknown or not in context, say so under **Open questions** — do **not** invent paths, APIs, auth flows, or repo state. When the subtask needs filesystem truth, either (a) Cursor gathers facts first, or (b) use **self-inspect mode** below with native read/search tools — prefer that over dumping huge blobs into the prompt.

### Suggested prompt skeleton

**A — Context-only (safest; no tools):**

```text
Role: read-only research worker for BBS CML 3.0.
Goal: <one sentence>
Constraints: obey Domain/Adapter + FEATURE-RULES; do not edit any files; stdout only;
  do not invent repo paths, APIs, or facts not present in Context — mark unknowns under Open questions;
  do not invoke run_command, shell, or file tools — answer only from Context.
Context (Cursor-verified summary — treat as source of truth):
- <bullets: paths, commands tried, exact errors, relevant signatures>
Authorized writes: none
Return exactly (keep each section short — digest, not dump; prefer bullets; avoid pasting large code):
## Digest
## Findings
## Risks
## Open questions
## Suggested next steps
```

**B — Repo self-inspect (preferred when `agy` should open/search files):**

```text
Role: read-only research worker for BBS CML 3.0.
Goal: <one sentence>
Constraints: obey Domain/Adapter + FEATURE-RULES; do not edit any files; stdout only;
  do not invent facts — mark unknowns under Open questions;
  Prefer native tools view_file, list_dir, find_by_name, grep_search over run_command;
  do not use write_to_file / replace_file_content / multi_replace_file_content;
  avoid run_command unless native tools cannot answer (then only read-only shells);
  put bulky detail only in Findings bullets with path:line — do not dump whole files.
Context (Cursor-verified summary — treat as source of truth):
- <bullets: paths, signatures; list files/dirs to inspect>
Authorized writes: none
Return exactly (keep each section short — digest, not dump; prefer bullets; avoid pasting large code):
## Digest
## Findings
## Risks
## Open questions
## Suggested next steps
```

If (and only if) the user explicitly authorized writes, replace the role/constraints/`Authorized writes` lines with the exact scope from their message. Otherwise always pass `Authorized writes: none`.

### Expected stdout sections

1. **Digest** — 3–8 bullets: what was checked, key decisions, context for Cursor’s next step (largest thrift lever)
2. **Findings**
3. **Risks**
4. **Open questions**
5. **Suggested next steps**

Cursor reconciles the **Digest** (and only the needed Findings) with repo rules, then applies any doc/code changes itself. Do **not** re-ingest the full stdout into later prompts; summarize further if carrying state across turns.

### Ephemeral `agy` prompt files (cleanup required)

Long prompts are sometimes written to **temporary `.txt` files** outside the repo (e.g. the current session’s Cursor agent store under `…/AgentStores/…/files/`) when PowerShell quoting or prompt size makes inline `--print` awkward.

**Rules**

1. **Never commit** prompt scratch files to the BBS repo (`docs/`, `tools/`, etc.).
2. Name them predictably, e.g. `agy-<subtask>-<purpose>.txt` (`agy-1a-review.txt`, `agy-3a-research.txt`).
3. **Delete every `agy*.txt` (or `agy-*.txt`) you created for that research batch** once all `agy` calls for the subtask / turn batch are finished and stdout has been reconciled — **before** the final user-facing reply. Do not leave them to accumulate in the agent store.
4. Prefer **inline `--print`** or a **single** temp file reused for the batch when possible; create extra files only when needed.
5. If cleanup fails (permissions, path missing), note it briefly in the reply; do not retry in a loop.

This hygiene is **Cursor orchestrator** duty; `agy` does not delete these files.

### Headless tool permissions (optional, local only)

In **`agy --print` / headless** mode there is no approval UI. If a tool needs a permission that is not allowed, you may see stderr like *soft-denied … permission* and **empty stdout**. Configure local permissions when you want **self-inspect** (native read/search tools and/or narrow shells). Context-only mode needs no allow rules if the model obeys “no tools”.

**Where to configure (never commit this file to the BBS repo):**

| OS | Path |
|----|------|
| Linux / macOS | `~/.gemini/antigravity-cli/settings.json` |
| Windows | `C:\Users\User\.gemini\antigravity-cli\settings.json` |

Replace `User` / clone path with yours. Official syntax: [Headless mode](https://antigravity.google/docs/cli/headless/), [Permissions](https://antigravity.google/docs/cli/permissions/).

**UTF-8 BOM (Windows — observed):** if Notepad / some editors save `settings.json` with a BOM, `agy` logs `settings file is malformed: invalid character '\ufeff'…` and **falls back to defaults** (your `permissions.allow` are ignored → soft-denies / jetski). Save as **UTF-8 without BOM** (VS Code / Cursor: status bar encoding → “Save with Encoding” → UTF-8). First bytes of a healthy file should be `{` (`0x7B`), not `EF BB BF`.

#### Tool names ≠ permission action names (important)

Headless `agy` exposes **tools** such as `view_file`, `list_dir`, `find_by_name`, `grep_search`, `run_command`, `write_to_file`, …. The permission engine does **not** use those names as `action(...)` rules. Supported permission **actions** (see Antigravity Permissions docs) include:

| Permission action | What it gates (among others) |
|-------------------|------------------------------|
| `read_file(path\|*)` | Native **read/search** tools: `view_file`, `list_dir`, `find_by_name`, `grep_search` (path targets). Workspace reads are often auto-allowed when `cwd` is the repo; an explicit prefix makes intent clear outside auto-allow edge cases. |
| `write_file(path\|*)` | Native write tools (`write_to_file`, edits). **Do not** put broad writes in BBS default allow. |
| `command(...)` | `run_command` / shell only |
| `read_url` / `execute_url` / `mcp` | Web / browser / MCP (usually leave as Ask) |

There is **no** valid `view_file(...)`, `list_dir(...)`, or `grep_search(...)` permission rule — granting repo inspection is done with **`read_file(<clone>/)`**, then prompting `agy` to prefer those native tools over `run_command`.

On Windows, Antigravity normalizes paths (strips drive letter, `\` → `/`) before matching; keep a stable absolute prefix to your clone.

**Policy when tools will be used:** if the turn plans **self-inspect** (skeleton **B** — `agy` may open/search files or shell), configure local allow **up front** with `read_file(<clone>/)` **and** `command(*)`. Do **not** start self-inspect on a regex-only allow, soft-deny / empty stdout, then add `command(*)` after the fact — that wastes a turn. Context-only (skeleton **A**) needs no shell allow.

`command(*)` is **not 100% safe** (shell is not path-scoped to the clone). Pair it with a strong **deny** list and empty `ask`. Prefer prompting native `view_file` / `grep_search` so shells stay rare; `command(*)` exists so when the model *does* invent PowerShell, headless does not fail.

**Example — recommended self-inspect allow (illustrative):**

```json
{
  "permissions": {
    "allow": [
      "read_file(c:/Users/User/path/to/BBS-CML-3.0/)",
      "read_file(C:/Users/User/path/to/BBS-CML-3.0/)",
      "command(regex:^rg(\\s|$))",
      "command(regex:^rg\\.exe(\\s|$))",
      "command(regex:^findstr(\\s|$))",
      "command(regex:^Get-ChildItem(\\s|$))",
      "command(regex:^Get-Content(\\s|$))",
      "command(regex:^Select-String(\\s|$))",
      "command(regex:^Select-Object(\\s|$))",
      "command(regex:^type(\\s|$))",
      "command(regex:^cat(\\s|$))",
      "command(regex:^python tools/)",
      "command(regex:^\\.\\\\gradlew(\\s|$))",
      "command(regex:^git (status|diff|log|show|ls-files|grep)(\\s|$))",
      "command(*)"
    ],
    "deny": [
      "command(regex:.*--dangerously-skip-permissions.*)",
      "write_file(.git/)",
      "command(regex:^(Remove-Item|rm|del|rmdir|Move-Item|Copy-Item|Set-Content|Out-File|Add-Content|New-Item|echo\\s.*>) )"
    ],
    "ask": []
  }
}
```

Notes for anyone copying this template:

- **Native first in prompts:** prefer skeleton **B** wording (`view_file` / `list_dir` / `find_by_name` / `grep_search`) even when `command(*)` is allowed.
- **`command(*)` up front for toolful turns:** include it whenever self-inspect is intended. Narrow `command(regex:…)` alone is a **stricter / optional** profile for developers who accept soft-denies; it is **not** the recommended path for reliable Claude/GPT/Gemini headless on Windows.
- **Shell vs path scope:** `read_file(prefix)` is limited to that tree; `command(*)` is **not**. Keep destructive / write-ish shells in **deny**; do not grant `write_file` broadly.
- **Precedence:** Deny > Ask > Allow — deny regexes still win over `command(*)` when they match. Keep `ask` empty (or free of `command(*)`) so Ask does not override Allow in headless.
- **Do not** add `--dangerously-skip-permissions` to Cursor-driven `agy` calls; BBS CLI mode forbids it.
- **BBS Cursor policy:** Cursor-driven `agy` remains research/stdout-first. Local `command(*)` is a headless convenience, not a license for `agy` to edit the repo. Writes still need an explicit user authorization in that turn.
- Some older CLI builds ignored `permissions.allow` in headless; update `agy` if rules have no effect.

This repository does **not** ship a project-level `settings.json` for `agy`; each developer maintains their own global file locally.

#### Soft-deny / empty stdout (observed on Windows + Gemini 3.8)

When a required permission cannot be prompted in headless mode, Antigravity **soft-denies**:

- stderr (example): `jetski: no output produced — a tool required the "command" permission…` (or another action name)
- exit code often still **`0`**
- **stdout can be empty** → treat as failed research; continue Cursor-only (no retry loops — §7)

**Common causes**

1. **`run_command`** without `command(*)` (or a matching narrow regex) — PowerShell invents verbs/pipelines no finite list covers. Example shape:

```text
Get-ChildItem -Recurse -Filter "Form.java" | Select-Object -ExpandProperty FullName
```

2. Prompt invited tools but the model used **shell** instead of **native** `view_file` / `grep_search` (fix the prompt; ensure the recommended allow above is already in place — do not wait for a failed turn to add `command(*)`).

3. Path outside `read_file` prefix (rare if `cwd` is the clone and workspace auto-allow applies).

**Two workable modes**

1. **Context-only (skeleton A):** no tools; Cursor supplies facts; no shell allow required.
2. **Self-inspect (skeleton B):** configure the recommended allow **before** the call (`read_file` + `command(*)` + deny); prompt native tools first.

**Diagnose** (local, optional):

```bash
agy --model gemini-3.8-flash-medium --print-timeout 3m --output-format stream-json --print "…"
```

Look for `tool_name` (`view_file`, `grep_search`, `run_command`, …), parameters / `CommandLine`, and `denied_actions` (e.g. `{"action":"command",…}` or `read_file`). Then: widen **`read_file`** if a path was denied; if `command` was denied and `command(*)` is missing from allow, **add it now** for future self-inspect turns (and keep deny mitigations); or switch to skeleton A for this turn.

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

Prefer **at most one** `agy` call per product subtask unless a second call is clearly above break-even (e.g. independent adversarial review). Soft cap is discipline, not a hard product limit — still obey §3.1.

### 5.1 CLI eco — prep / execute split (premium thrift)

**Goal:** spend Cursor Auto (and optional cheap `agy` Gemini) on **clearing the path**, then run Media / Fuerte / Muy fuerte with **as few premium Cursor turns as possible**. Eco protects **premium** Cursor API — it is **not** a way to make Auto rows cheaper.

Observed waste without eco: a premium Cursor model burns turns discovering `agy` flags, PowerShell quoting, and repo facts *before* any useful design/code work.

**When to use**

- User activated **CLI eco** (see §1), **or**
- The current (or next) plan row is **Media / Fuerte / Muy fuerte** and the user is in CLI mode — Cursor should **briefly suggest** eco before starting that slice (see §5.2). Skip the suggestion for pure Auto rows.

**Do not use eco** as the default for Auto→Auto plan hops. If the user asks for “CLI eco” on an Auto-sized slice, treat it as plain Cursor work (or plain CLI only if above break-even) and skip the two-step ceremony.

**Two sub-phases (same product subtask; not new plan-table rows)**

| Step | Who | Does | Must not |
|------|-----|------|----------|
| **1 — Prep** | Cursor **Auto** / Composer + optional `agy` **Gemini 3.8** | Verify `agy` invoke recipe once if needed; gather grounded facts (paths, signatures, errors); draft a short context pack + the high-tier prompt; optional **one** above-break-even `agy` digest | Re-implement the full Fuerte design; dump the whole plan; spin on failed `agy` retries; call `agy` for trivia |
| **2 — Execute** | Cursor **Media / Fuerte / Muy fuerte** (+ optional `agy` Sonnet/Opus for **one** narrow critique) | Decide contracts / write code using the pack; minimal exploratory tool loops | Re-discover CLI flags; re-read the whole subsystem; re-paste full prep/`agy` dumps into the thread |

**Prep deliverable (Cursor keeps it; hand to step 2):** verified facts bullets, working `agy` command shape for this machine (if used), draft premium prompt, known open questions, and any **Digest** from `agy`. Prep **prepares**; it does **not** “simulate” the entire high-tier result.

**When eco is a poor fit:** trivial Auto wiring; already-verified context from the previous turn; prep would be longer than just doing the slice once on Media; or the only “prep” would be a below-break-even `agy` call (§3.1).

### 5.2 Suggest eco when naming the next high-tier phase

When a reply (or DoD wrap-up) **names the next** plan subtask and that row’s power is **Media / Fuerte / Muy fuerte**, Cursor should end with a **short optional suggestion**, e.g.:

> Next is **3a** (Fuerte). To thrift premium Cursor API, activate **CLI eco** (`modo CLI eco` / `CLI + eco`) so Auto prep clears `agy` + facts first, then Fuerte runs with minimal calls.

Do **not** nag on every Auto→Auto hop. Do **not** start eco without user activation (except continuing an already-active CLI/eco turn per §1).

---

## 6. Quota report (mandatory after CLI-mode work)

Whenever **one or more `agy` calls actually ran** in the turn (not merely “CLI mode was on” while Cursor skipped `agy` under break-even), **end the Cursor reply** (or the end of that work batch) with remaining Antigravity quota for **both** groups:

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

If `agy` is missing, auth fails, rate-limits, hangs, soft-denies tools (empty stdout + `command` permission / `jetski` notice), permission-denies, or returns unusable / empty output:

1. Emit a **short non-blocking warning** in the Cursor reply (mention soft-deny if stderr said so).
2. **Continue** with Cursor-only behavior for the rest of the turn (do not block the user’s task).
3. Do not retry `agy` in a loop on the same failure (including “widen permissions and retry” unless the user asked to change `settings.json`).
4. **At the end of the Cursor reply** (after the work summary / quota footer when present), always include a short **`agy` failure report** with three parts:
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

**Terminal-primary Gemini (optional):** when the developer runs `agy` in a console as the **main** implementer for one Auto-tier plan phase (near-zero Cursor Auto), use [`how-to-agy-terminal-phases.md`](how-to-agy-terminal-phases.md) — not this Cursor-orchestrator doc. Do not mix both modes on the same worktree without a branch/worktree split.

---

## 9. Checklist (CLI mode turn)

- [ ] User activated CLI mode this turn (and CLI eco if the two-step split applies)
- [ ] Break-even checked (§3.1): skip `agy` on Auto-sized / trivia work; batch above-break-even calls
- [ ] If eco: prep finished before premium execute; eco not used as Auto decoration
- [ ] Subtask is narrow; prompt is small; at most one primary `agy` call unless a second is justified
- [ ] Default model Gemini 3.8 unless escalated / overridden
- [ ] No `--dangerously-skip-permissions`; self-inspect uses `read_file` + `command(*)` + deny + native tools first (see §4); soft-deny → Cursor-only
- [ ] `agy` read-only unless user explicitly authorized writes this turn
- [ ] Cursor ingested **Digest** only — no raw dump re-paste; no wholesale re-read of trees `agy` already covered
- [ ] Docs / code edits done by Cursor (or only within explicit user-authorized `agy` scope)
- [ ] FEATURE-RULES still obeyed
- [ ] If naming a next Media/Fuerte/Muy fuerte phase → short eco suggestion (§5.2); not on Auto→Auto hops
- [ ] Ephemeral `agy-*.txt` prompt files deleted after research batch (§4)
- [ ] Quota footer (Gemini + Claude/GPT) only if `agy` actually ran — or non-blocking unavailable note
- [ ] If `agy` failed: end-of-reply report with **failed** + **reason** + **fix** (see §7); work may still continue Cursor-only

