# Variables timeline — blueprint

> **Status:** **Design signed off (2026-11-04).** One phase per request. **VT0 ✅ (this document), VT1 ✅ (domain and storage).**
> **Related:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) (Variables Timeline, Formula Parser Profiles, animation-state notes), [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (§2 three variable levels, D11 formula engine, D18 publish-to-timeline deferred), [array-modifier-blueprint.md](array-modifier-blueprint.md) (phase format), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) (`var.*` is not this feature).

---

## 1. Problem and goal

The modifiers / variables design already reserves `bbs.local.*` and `bbs.global.*` and describes a **Variables timeline** next to the film timelines, but **no domain model, evaluator, formula wiring, or panel exists yet**. Authors cannot key film-scoped or replay-scoped float curves and read them from Modifier Math, camera Math, or Variables-modifier expressions.

Goal: a **new Variables timeline** with two categories — **local** (per selected / host replay, later also per animation state) and **global** (per film) — float keyframe tracks only in v1, sparse persistence, formula consumers, film dock UI (and later a Variables section on the animation-state editor), without inventing a Math modifier or D18 publish-from-stack.

Out of scope for this series: `int` / boolean / texture tracks; automatic rename propagation across formulas; publishing stack / Variables-modifier values into this timeline (D18); a dedicated Math modifier type (API hooks only).

---

## 2. Terms

| Term | Meaning |
|---|---|
| **Variable track** | One named float curve: stable `id`, optional display `label`, persisted **track color**, and a `KeyframeChannel` of floats. |
| **Local variables** | Tracks stored on a **replay** (film) or on an **animation state** (VT6+). Formula path: `bbs.local.<id>`. |
| **Global variables** | Tracks stored on the **film**. Formula path: `bbs.global.<id>`. |
| **Host replay** | The replay whose evaluation context is running (modifier / form on that replay). Locals in formulas resolve against **this** store, not against whatever replay happens to be selected in the UI. |
| **Selected replay** | The replay the film UI has selected; the Variables panel edits **its** locals. Disabled when none is selected. |
| **State locals** | Tracks owned by an `AnimationState`. Inside a state, `bbs.local.*` **always** means these tracks (never the film replay’s locals). |
| **Variables modifier** | Existing stack type (`var.*`, rules, declared variables). **Not** this timeline; it **consumes** `bbs.local.*` / `bbs.global.*` when wired (VT3). |
| **Track color** | RGB persisted on the track; used by the track / keyframe chrome (same picker UX as keyframe color). Chosen at creation (random), editable later. |

---

## 3. Decisions to lock

| # | Decision |
|---|----------|
| **D-V1** | **Two categories only in the film panel:** Local (selected replay) and Global (film). No other scopes in v1. |
| **D-V2** | **Storage:** globals on `Film`; locals on `Replay`; later locals on `AnimationState` (VT6). Same track value type everywhere. |
| **D-V3** | **Formula paths:** `bbs.local.<id>` and `bbs.global.<id>`. Ids are stable identifiers (letters, digits, underscore; not starting with a digit) — same shape as `VariableNames` identifiers. Display `label` may differ and is not used in formulas. |
| **D-V4** | **Type v1 = float only.** No int / boolean / texture tracks until a later series. |
| **D-V5** | **Film evaluation time:** both locals and globals sample at the **film tick** (plus transition where the host already passes fractional time). |
| **D-V6** | **Host vs UI for locals:** formulas on a replay resolve `bbs.local.*` from **that replay’s** store (host). The panel edits the **selected** replay’s store. Selecting another replay does not change what a running host reads. |
| **D-V7** | **Camera Math clip:** may resolve **`bbs.global.*` only**. **`bbs.local.*` is not offered** there (no single host replay; same id on two replays would be ambiguous). Unknown / disallowed name → `0` + warning, never throw. |
| **D-V8** | **Modifier Math profile + Variables-modifier rules/expressions:** resolve **both** `bbs.local.*` (host replay or state — see D-V12) and `bbs.global.*` (film when present). Missing → `0` + warning, never throw. Leave a small lookup API so a future Math modifier can plug in without new wiring. |
| **D-V9** | **Sparse persistence:** old films / replays / states without the block load unchanged. The variables block is written only when the user has created data (same compatibility rule as modifiers sections). |
| **D-V10** | **Rename:** changing `id` does **not** rewrite formula strings in v1. UI **warns** that references may break. Automatic propagation is a later improvement. Changing `label` only does not break formulas. |
| **D-V11** | **Track color:** persisted per track (domain). On create, assign a **random** RGB (avoid near-black / near-white if a fixed palette helper is easier). Editable with the **same color-picker UI pattern** used for keyframe color. Color does not affect evaluation. |
| **D-V12** | **Animation states:** state editor gets a **Variables** section (locals only). State locals evaluate at **state time**. Inside a state, `bbs.local.*` = that state’s tracks only. `bbs.global.*` readable **only when a film context exists** (read-only); in live world without film → `0` (and warning if referenced). Replaying a state inside a film does **not** merge replay locals into `bbs.local.*`. |
| **D-V13** | **D18 / Math modifier:** out of scope. Do not publish stack variables into this timeline; do not add a Math modifier type. Hook the resolver so both can attach later. |
| **D-V14** | **Empty channel behaviour:** no keys → evaluate as `0` (document in guide). Before the first key → hold first key’s value (standard channel interpolate behaviour — verify against existing `KeyframeChannel` and lock in VT2 notes). After last key → hold last. |
| **D-V15** | **Duplicate ids** forbidden within the same store (globals on one film; locals on one replay / one state). Globals and locals may share the same id string (namespaces differ). Two replays may each have `bbs.local.speed`. |
| **D-V16** | **Panel integration:** new film dock panel id (e.g. `variables`), registered like Modifiers (`panelById`, panels menu, `ValueEditorLayout`, undo). Reuse curve/keyframe editing patterns from `UICurveClip` / shared keyframe widgets; do not fork a private dock engine. |
| **D-V17** | **Feature gate:** follow the same experimental / visibility pattern the film already uses for Modifiers if one applies; otherwise always available once VT4 lands. Settled in VT4 notes if a gate is required. |

---

## 4. Design

### 4.1 Domain

Suggested package: `mchorse.bbs_mod.film.variables` (pure domain; no `net.minecraft.*`).

| Piece | Role |
|---|---|
| `VariableTrack` (`ValueGroup`) | `id` (`ValueString`), `label` (`ValueString`), `color` (`ValueInt` RGB), `channel` (`KeyframeChannel<Double>` or project float channel factory — match CurveClip / existing float keys). |
| `VariableTracks` (`ValueList<VariableTrack>` or thin wrapper) | Ordered list; add / remove / rename-id with validation; sparse `fromData` / `toData`. |
| `Film#globalVariables` | Film-owned `VariableTracks`. |
| `Replay#localVariables` | Replay-owned `VariableTracks`. |
| `AnimationState#localVariables` | State-owned `VariableTracks` (VT6). |
| `TimelineVariableNames` (or shared helper) | Validate id: identifier, non-empty, not duplicate in store; reject empty / invalid. Do **not** treat `bbs` as a user id segment — users only type the leaf id. |
| `FilmVariablesLookup` (interface) | `double getLocal(String id)`, `double getGlobal(String id)` (or optional + warn sink). Implemented by a resolver bound to film tick + host locals store + film globals. |
| `FilmVariablesResolver` | Builds lookup for a tick (and transition); **per-frame / per-tick cache** of evaluated maps so many formulas in one frame do not re-interpolate every track. |
| `StateVariablesResolver` (VT6) | State time + state locals; globals only if a film lookup is attached. |

Registration of “available variables” for UI / validators: enumerate tracks from the bound stores (and optionally expose names to `ModifierFormulaValidator` for red marks — detail in VT3).

### 4.2 Adapter / UI

| Piece | Role |
|---|---|
| `UIVariablesTimelinePanel` (name TBD) | Film dock panel: category switch Local / Global; track list (add, rename id/label, delete, **color picker**); keyframe editor reused from curve / keyframe stack patterns (`UICurveClip` collaborators where practical). |
| Wiring in `UIFilmPanel` | `panelById`, layout controller / panels menu, undo, selected-replay binding; locals disabled with empty selection. |
| Rename warning | Dialog or notice when renaming an `id` that appears in known formula fields (best-effort scan of Variables rules / Math clip strings / modifier formulas in reach — exact scan scope recorded in VT4). |
| Animation state editor (VT7) | “Variables” subsection next to modifiers; **locals only**; reuse track list + keyframe widgets from VT4. |
| Strings | `UIKeys` / JSON in all **22** locales when UI strings appear (VT4 / VT5 / VT7). |

### 4.3 Formula wiring (VT3)

- `ModifierMathBuilder`: resolve `bbs.local.*` / `bbs.global.*` via injected `FilmVariablesLookup` (or equivalent context set each evaluate). Today only a comment reserves the namespaces.
- Camera `MathClip`: inject **globals-only** lookup from the film; do not bind locals.
- Variables-modifier `RuleRuntime` / expression path: same modifier lookup as Math profile.
- Missing variable: `0`; report through existing formula / modifier warning channels if present, else a lightweight log / UI mark decided in VT3 notes.

### 4.4 Relationship to existing “three levels”

| Level | Namespace | This series |
|---|---|---|
| Instance / generator built-ins | `var.index`, … | Unchanged (Trail / Array / etc.) |
| Variables modifier declared / published | `var.<name>`, `var.<Modifier>.<name>` | Unchanged; **reads** timeline vars in expressions after VT3 |
| Film / replay / state timeline | `bbs.local.*`, `bbs.global.*` | **This blueprint** |

---

## 5. Phases

One phase per request; each compiles (`./gradlew compileClientJava`), its checks pass, blueprint notes updated, phase marked ✅, then **stop**. No commits by the agent. Reasoning levels measure invention / blast radius for the AI agent (and Cursor quota), not LOC.

| Phase | Reasoning | Content | Check / verify |
|-------|-----------|---------|----------------|
| **VT0** ✅ | **Medium** | This blueprint + README line. No code. | Developer sign-off. |
| **VT1** ✅ | **High** | Domain tracks + collections on `Film` / `Replay`; name validation; sparse serialization; enumerate available vars. No evaluator UI. | Isolated `tools/checks/` + `tools/check_*.py`: save/load, valid/duplicate names, old film without block. Existing modifier/trail/rule checks still pass. |
| **VT2** | **High** | `FilmVariablesResolver` + lookup API; film-tick sampling; per-tick cache; host-replay locals vs other replay. | Isolated check: interpolate between keys; before first key; locals of another replay invisible to host. |
| **VT3** | **High** | Wire Modifier Math + Variables rules + camera Math (**globals only** on camera); missing → 0 + warn; API ready for future Math modifier. | Isolated formula check; existing math/rule checks still pass. |
| **VT4** | **Very high** | Film dock Variables panel; Local/Global; CRUD; track color picker; keyframe editor; rename warning; no selection → locals disabled; layout / undo; **UI strings in 22 languages** for this panel. | Compile client; in-game checklist items for panel (section 7); domain checks still pass. |
| **VT5** | **Low** | How-to guide `how-to-variables-timeline.md`; any leftover string parity; README cross-links. Prefer landing panel strings in VT4 so this stays documentation-heavy. | `organize_lang.py --parity`; guide reviewed. |
| **VT6** | **High** | `AnimationState` local store; state-time evaluation; `bbs.local.*` = state; `bbs.global.*` only with film. | Isolated state check. |
| **VT7** | **High** | State editor Variables section (locals only); reuse VT4 widgets; strings in 22 languages. | Compile; in-game state editor checklist. |
| **VT8** | **Low** | Closure: review, checklist, README/blueprint status, guide polish. | All checks green; section 7 signed off as far as possible without claiming unrun client tests. |

### 5.1 Quota / execution priority (after sign-off)

Dependency order is fixed for correctness: **VT1 → VT2 → VT3 → VT4**, then **VT6 → VT7**, with **VT5** documentation (and **VT8** closure) as lighter follow-ups.

To spend remaining Cursor API quota on the hardest work first, run requests in this order:

1. **VT1** (High) — foundation  
2. **VT2** (High) — evaluation  
3. **VT3** (High) — formula consumers  
4. **VT4** (Very high) — film UI (largest adapter blast radius)  
5. **VT6** (High) — state domain  
6. **VT7** (High) — state UI  
7. **VT5** (Low) — guide / leftover langs  
8. **VT8** (Low) — closure  

Do **not** skip ahead of a dependency (e.g. no VT4 before VT1–VT3). Still **one phase per chat request**.

---

## 6. Agent / model effort (summary)

| Phase | Agent effort | Why |
|-------|----------------|-----|
| VT0 | Medium | Cross-doc decisions; no code risk. |
| VT1 | High | New persisted model on Film/Replay; sparse Value patterns; must not break old films. |
| VT2 | High | Correct host scoping, interpolation contract, cache invalidation. |
| VT3 | High | Three consumers, two profiles (camera vs modifier), warn-not-throw, validator UX. |
| VT4 | Very high | Dock/layout/undo, dual category UI, keyframe reuse, color, rename scan, i18n×22. |
| VT5 | Low | Docs + parity. |
| VT6 | High | Second host (state) and dual-context globals. |
| VT7 | High | Second editor surface; reuse without forking widgets. |
| VT8 | Low | Housekeeping. |

---

## 7. Verification checklist (in game, by VT8)

1. Create global `strength`, key it over the film; `bbs.global.strength` in a Variables rule / Modifier Math path follows the curve while scrubbing.  
2. Create local `strength` on replay A; only formulas on A see `bbs.local.strength`; replay B with the same id is independent.  
3. Camera Math clip reads `bbs.global.strength`; `bbs.local.x` in that clip yields 0 (and a warning), no crash.  
4. Old film without variables block opens unchanged; saving without creating tracks writes no new block (or empty omitted — match sparse rule).  
5. Rename local id used in a formula → warning; formula still has old name (broken → 0) until edited by hand.  
6. Track color: new track gets a random color; changing it persists after save/reload; keyframes still edit as usual.  
7. No replay selected → Local category disabled; Global still works.  
8. Animation state: local track at state time; live world `bbs.global.*` → 0; state inside film can read film globals.  
9. Layout: Variables panel in panels menu, dock layout save/load, undo add/delete track.  
10. `organize_lang.py --parity` clean for keys added in this series.

---

## 8. Edge cases

- **Empty id / invalid characters / duplicate in same store:** reject in UI (red field) and domain API.  
- **Unknown `bbs.local.foo` / `bbs.global.foo`:** `0` + warning.  
- **Local store missing (no host replay):** locals → `0`.  
- **No film (live state):** globals → `0`.  
- **Empty keyframe channel:** `0` (D-V14).  
- **Label-only rename:** formulas unchanged (safe).  
- **Same leaf id in local and global:** both legal; paths differ.  
- **D18 publish / Math modifier:** absent; lookup API must not assume them.

---

## 9. Open questions and unverified assumptions

Settled in conversation before VT0 write-up:

- Track color **persisted**; **random** at create; picker like keyframe color.  
- Camera Math: **globals only**.

Still soft / verify in implementation notes:

1. ~~**Exact sparse `toData` shape**~~ — settled in VT1: the owner omits the key of an empty list; a track is always written whole (see the VT1 notes).  
2. **Before-first-key** interpolate behaviour of `KeyframeChannel` — read in VT1 (`findSegment` holds the first key before it, the last after it; an empty double channel interpolates to `0D`), so D-V14 matches the channel; VT2 verifies it with a check.  
3. **Rename reference scan scope** (which formula fields are searched) — decide in VT4 without blocking VT1–VT3.  
4. **Warning channel** for missing vars (console vs UI mark vs formula validator) — VT3.  
5. **Random color algorithm** (full RGB vs curated palette) — VT1/VT4 helper; either is fine if contrast is decent.  
6. **Feature gate** for the Variables panel — VT4, mirror Modifiers if required by product settings.

No further product questions block VT1 after sign-off of this document.

---

## 10. Phase notes

### VT0 implementation notes ✅

- Blueprint created; README index line added.  
- Closed with the developer: persisted track color; random color on create; keyframe-like color UI; camera Math = `bbs.global.*` only.  
- Execution priority after sign-off: VT1→VT2→VT3→VT4→VT6→VT7 then VT5→VT8 (quota on high-reasoning phases first, dependencies respected).  
- No Java / checks in this phase.

### VT1 implementation notes ✅

- **New package `mchorse.bbs_mod.film.variables`** (pure domain, no Minecraft imports):
  - `VariableTrack` (`ValueGroup`): `name` (the formula id), `label` (display, may be empty; `getDisplayLabel()` falls back to the name), `color` (`ValueInt` RGB with the colour subtype, default `0x7CCAC7`), `keyframes` (`KeyframeChannel<Double>`, the "float" type of D-V4 kept in a double channel as the Curve clip does, so VT4 can reuse its editors). `randomColor(Random)`: any hue, saturation 0.5–0.75, value 0.85–0.95 (bright, never grey or dark).
  - `VariableTracks` (`ValueList<VariableTrack>`): `addTrack(name)` (random colour through `ThreadLocalRandom`) / `addTrack(name, color)`, `removeTrack`, `rename` (applies only when valid and free; formulas are not rewritten, D-V10), `check(name, except)`, `find`, `validNames()`, `size` / `isEmpty`. Add and remove notify the list like `ModifierStack` (one undo snapshot).
  - `VariableTrackNames.check(name, others)` → `OK`, `EMPTY`, `INVALID`, `DUPLICATE`. The identifier rule is the one of `VariableNames.isIdentifier` (no dots, so `bbs.local.a.b` cannot exist). **Case-sensitive**, as formulas are (`Speed` and `speed` are two tracks).
  - `VariableScope` (`LOCAL` = `bbs.local.`, `GLOBAL` = `bbs.global.`): `formulaName(name)`, `trackName(formulaName)`, `of(formulaName)`. VT3 parses formula names with it.
  - `VariableCatalog.formulaNames(locals, globals)`: the "registry of available variables" — formula names a context can read, locals first; either store may be `null` (camera Math has no locals, a live state has no film). VT3 (validator red marks) and VT4 (rename warning) read it.
- **Storage keys:** `Film#globalVariables` → `global_variables`; `Replay#localVariables` → `local_variables` (VT6 will add `AnimationState#localVariables` with the same key and type). Track data: `name`, `label`, `color`, `keyframes` (`{"type": "double", "keyframes": [...]}`).
- **Sparse (D-V9):** `Film` and `Replay` override `canPersist` with `VariableTracks.persists(value)` (an empty list writes no key) and call `clearIfAbsent(data)` before loading, because `ValueGroup.fromData` leaves a child alone when its key is missing (a reload or a whole-value undo into an object that had tracks must leave none behind). A track the user created is written whole even with no keys (its name and colour are data).
- **Decisions taken inside VT1 (revisable):** (1) Tracks loaded with an invalid or repeated name are **kept** (their data survives, as `ModifierStack` keeps unknown types); `find` returns the first, `validNames` / the catalog leave the others out; the UI (VT4) can mark them. (2) A track whose keys are of another value type (a later version with boolean tracks) or of an unregistered type loads as an **empty float track** (no crash; those keys are lost on the next save). (3) No reorder (`moveTrack`) yet: it goes with the panel (VT4) if the list needs it.
- **Check:** `tools/check_variables_timeline.py` (`VariablesTimelineCheck`): names (valid, empty, invalid, duplicate, case, rename, removal keeps ids in order), random colour (RGB, bright, not grey, follows the random source), save / load of global and local tracks (label, colour, keys, empty track kept, other replay unaffected, saves again identically), sparse data (new owner writes no key, add-then-remove leaves data as before, old film loads and saves unchanged, reload without the key clears stale tracks, copying a replay copies / clears its tracks), foreign value types, the catalog and `VariableScope`. **Limit:** `Film` and `Replay` cannot be built outside the game (their clips read the factories of `BBSMod`, which loads Minecraft blocks), so the check uses two owners wired with the same two calls; the wiring in `Film` / `Replay` is compile-verified.
- **Other checks:** `check_array_modifier`, `check_trail_freeze_mode`, `check_trail_phases`, `check_trail_threshold`, `check_trail_mobs`, `check_trail_factors`, `check_rule_time`, `check_rule_time_trail`, `check_rule_time_state`, `check_rule_target_tree`, `check_rule_value_types`, `check_replay_order`, `check_modifier_stack_gate`, `check_modifier_type_contract` pass; `compileClientJava` compiles; imports organized.
- **No UI strings** in this phase (nothing is displayed yet). **In game:** nothing visible; an existing film must open and save exactly as before (no `global_variables` / `local_variables` keys appear).
