# How to: terminal-primary `agy` for plan phases

> **Status:** Living how-to. Use when you want **Gemini (via Antigravity CLI `agy`) in a terminal** to implement a **single low-reasoning plan phase**, without the Antigravity IDE and without Cursor Auto as the main worker.
>
> **Related:** Cursor-orchestrated research → [`subagent-agy.md`](subagent-agy.md) (break-even, digest, CLI eco).  
> **Modifiers plan:** [`../plans/modifiers-implementation-phases.md`](../plans/modifiers-implementation-phases.md) · [ES](../plans/modifiers-implementation-phases.es.md)  
> **Blueprint:** [`modifiers-core-blueprint.md`](modifiers-core-blueprint.md)

This is **not** a substitute for FEATURE-RULES or for Media / Fuerte / Muy fuerte slices that need Cursor judgement. Prefer **Auto-tier** (or “Auto → Media” after a failed Auto) mechanical phases.

---

## 1. When to use this path

| Use terminal `agy` | Prefer Cursor (optionally CLI mode) |
|--------------------|-------------------------------------|
| One plan row, mostly wiring / UI mirror / keys UI copy | Design contracts, playback hooks, Iris/render |
| You want **near-zero Cursor Auto** for that slice | You need FEATURE-RULES interrogation / multi-file redesign |
| You will **verify** with `git diff` + compile yourself | You want Cursor to write and own the PR |

**Do not** chain many phases in one vague “do the rest of the plan” prompt. One phase = one session claim (`port(J): 3f-…`).

Suggested order for the current modifiers film UI:

1. **3e** — do in **Cursor + CLI mode** (Media; picker + context menu).
2. **3f** — good candidate for **this terminal how-to** (Auto → Media; key UI for Shake `amount`).
3. **3g** — prefer Cursor (playback ★).

---

## 2. Before you start (human)

1. Work on a **branch or `git worktree`** (easy to discard).
2. Confirm the previous phase DoD is done (status table ✅).
3. Pick **one** phase id (e.g. `3f`).
4. From repo root, use interactive `agy` **or** headless `agy --print` / `agy -p` with local permissions configured (see [`subagent-agy.md`](subagent-agy.md) §4). Prefer **no** `--dangerously-skip-permissions`.
5. Model: **Gemini 3.8 Flash** (or the project’s current cheap default) unless the phase table says Media and Flash already failed once.
6. If `agy` warns that CLI **settings are malformed**, check `~/.gemini/antigravity-cli/settings.json` for a **UTF-8 BOM** (details in [`subagent-agy.md`](subagent-agy.md) §4) — with a BOM, allow-rules are ignored.

---

## 3. What `agy` must read (minimal set)

Instruct the agent to open **only**:

1. This how-to (`docs/architecture/how-to-agy-terminal-phases.md`).
2. The plan row for the phase — English and/or Spanish copy:
   - `docs/plans/modifiers-implementation-phases.md` → section `### <id>`
   - optional: `docs/plans/modifiers-implementation-phases.es.md` same id
3. **One** blueprint slice if the plan points at it (e.g. film data flow / keyframe ownership in `modifiers-core-blueprint.md` §9–§10) — **not** the full 1400-line architecture essay.
4. `AGENTS.md` (Domain/Adapter, localization, import script).
5. Existing code already in-tree for the previous phase (e.g. for **3f**: `UIModifiersTimelinePanel`, `ModifierKeyframeMaps`, Shake panel patterns).

**Forbidden context dumps:** full chat history, entire `bbs-3.0-modifiers-and-variables.md`, unrelated film god-files.

---

## 4. Hard rules for the terminal agent

Copy these into every prompt (or rely on this file + “obey §4”):

1. **One phase only** — stop when that phase’s DoD is met; do not start the next id.
2. **Touch budget** — prefer ≤5 files unless the plan row clearly needs more; no drive-by refactors.
3. **Domain / Adapter** — no `net.minecraft.*` in domain packages; UI stays under `src/client/`.
4. **UI strings** — `UIKeys` / `IKey` + **all** locale JSON files; no `IKey.raw` for UI.
5. **Persistence** — Value system for durable data; reuse `Replay.modifierKeyframes` / maps from 3a–3b.
6. **No monolith paste** from BBS CML 2.2.
7. **Imports** — after Java edits, note that the human/Cursor should run `python tools/organize_imports.py` on touched files (or run it if shell allow permits).
8. **Mark plan status** — set that phase to ✅ in **both** EN and ES plan tables when DoD is done.
9. **Stdout / finish** — end with a short **Digest**: files changed, DoD checklist, how to verify in-game, open risks.

---

## 5. Prompt template (copy-paste)

Replace the angle-bracket placeholders. Language: same as your usual chat (ES or EN).

```text
Role: implementation agent for BBS CML 3.0 using the Antigravity CLI in this repo clone.
I am working through the modifiers implementation plan. Do phase <PHASE_ID> only.

Orientation (read these files first, in order):
1) docs/architecture/how-to-agy-terminal-phases.md  (obey §3–§4)
2) docs/plans/modifiers-implementation-phases.md → section "### <PHASE_ID>"
3) docs/plans/modifiers-implementation-phases.es.md → same section (optional)
4) <BLUEPRINT_HINT>   e.g. modifiers-core-blueprint.md §9 film data flow
5) AGENTS.md
6) Existing code for prior phases listed below

Goal / DoD: <paste the plan DoD line for this phase>

Grounded starting points (do not invent paths):
- <path1>
- <path2>
- <path3>

Constraints:
- Gemini 3.8 Flash (or cheapest suitable); one phase; no next phase
- Domain/Adapter + UIKeys/locales; no dangerous skip-permission flags
- Prefer ≤5 files; no unrelated refactors
- When done: mark ✅ in both plan status tables; print Digest (files, DoD, verify steps)

Authorized writes: yes, only within this phase scope under the repo clone.
```

---

## 6. Example prompt (illustrative only)

**Do not add more phase-specific example prompts to this file.** Keep one sample below so the template shape stays clear; for later phases, copy §5 and fill placeholders (or keep prompts outside the repo under a local `agy-prompts/` folder). Agents and humans must not grow this how-to into a catalog of plan-row prompts.

### Sample: phase **3f** (historical shape after 3e)

Use the same structure for other Auto rows; do **not** paste new full prompts here.

```text
Role: implementation agent for BBS CML 3.0 using the Antigravity CLI in this repo clone.
I am working through the modifiers implementation plan. Do phase 3f only.

Orientation (read these files first, in order):
1) docs/architecture/how-to-agy-terminal-phases.md  (obey §3–§4)
2) docs/plans/modifiers-implementation-phases.md → section "### 3f"
3) docs/plans/modifiers-implementation-phases.es.md → "### 3f"
4) docs/architecture/modifiers-core-blueprint.md §9 (film data flow) and §10 (serialization)
5) AGENTS.md
6) Existing code:
   - src/client/java/mchorse/bbs_mod/modifiers/ui/timeline/UIModifiersTimelinePanel.java
   - src/client/java/mchorse/bbs_mod/modifiers/ui/timeline/ModifierTrackListModel.java
   - src/main/java/mchorse/bbs_mod/modifiers/keyframes/ModifierKeyframeMaps.java
   - src/main/java/mchorse/bbs_mod/film/replays/Replay.java (modifierKeyframes field)
   - Shake amount UI patterns under modifiers/ui/panel/ (reuse, do not fork)

Goal / DoD: set/read Shake `amount` keys on the replay modifier keyframe map from the film Modifiers timeline UI (empty lane until keyed; form defaults when no keys).

Constraints:
- Gemini 3.8 Flash; phase 3f only — do not start 3g playback
- Wire UI to Replay.modifierKeyframes; no parallel key store
- UIKeys + all locales for any new strings
- Prefer ≤5 files; no Iris/playback hooks (that is 3g)
- Mark 3f ✅ in both EN/ES plan status tables
- End with Digest: files changed, DoD checklist, in-game verify steps, risks

Authorized writes: yes, only for 3f scope in this clone.
```

**Human verify after 3f:** `compileClientJava` (or `runClient`) → Modifiers timeline → select replay with Shake on form → key `amount` → confirm map on replay serializes / reloads; form default when no keys.

---

## 7. After the session (human or Cursor)

1. `git status` / `git diff` — reject drive-by files.
2. `python tools/organize_imports.py` on touched Java if not already done.
3. Compile; smoke the DoD in-game when UI is involved.
4. If quality is wrong once → fix in Cursor **or** one sharper `--continue` / new brief; do not infinite-retry Flash.
5. Cursor review should stay **light** (diff + DoD). Re-implementing the whole phase in Auto cancels the thrift.

---

## 8. Relationship to Cursor CLI mode

| Mode | Who writes code | Best for |
|------|-----------------|----------|
| Cursor + CLI (`subagent-agy.md`) | Mostly Cursor; `agy` research/digest | Media/Fuerte with eco; critique |
| Terminal-primary (this how-to) | Mostly `agy` / Gemini | Single Auto (or light Media) plan row while resting Cursor Auto |

Do **not** run both at once on the same working tree without a worktree/branch split.
