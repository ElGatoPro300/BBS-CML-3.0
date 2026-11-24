# Variables timeline — blueprint

> **Status:** **Design signed off (2026-11-04); amended 2026-11-04** (float+int tracks, modifier field expressions **VT3f**). One phase per request. **VT0 ✅, VT1 ✅, VT1b ✅, VT2 ✅, VT3f ✅, VT3 ✅, VT4 ✅, VT5 ✅, VT4b ✅, VT6 ✅, VT7 ✅, VT8 ✅ (series closed; in-game checklist pending).**
> **Related:** [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) (Variables Timeline, Formula Parser Profiles, animation-state notes), [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) (§2 three variable levels, D11 formula engine, D18 publish-to-timeline deferred), [array-modifier-blueprint.md](array-modifier-blueprint.md) (phase format), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) (`var.*` is not this feature).

---

## 1. Problem and goal

The modifiers / variables design already reserves `bbs.local.*` and `bbs.global.*` and describes a **Variables timeline** next to the film timelines. After VT1 the **domain store** exists, but authors still cannot evaluate those curves or plug them into everyday modifier editing.

Goal: a **new Variables timeline** with two categories — **local** (per selected / host replay, later also per animation state) and **global** (per film) — **float and int** keyframe tracks in this series, sparse persistence, formula consumers, and — as the **primary authoring path for numeric params** — the ability to type expressions such as `16 + bbs.global.variable_de_ejemplo` into **modifier timeline trackpads / sliders** so the parameter follows the variable without requiring a Variables modifier. The Variables modifier + rules remain the path for richer logic and for **booleans**. Film dock UI and animation-state Variables UI still land in later phases. No Math modifier type and no D18 publish-from-stack in this series.

Out of scope for this series: **boolean / texture** variable tracks; formula-capable **toggles**; expressions in trackpads **outside** the modifiers timeline (camera clip editors, dashboard, unrelated panels); automatic rename propagation across formulas; publishing stack / Variables-modifier values into this timeline (D18); a dedicated Math modifier type (API hooks only).

---

## 2. Terms

| Term | Meaning |
|---|---|
| **Variable track** | One named numeric curve: stable `id`, optional display `label`, persisted **track color**, a **value kind** (`float` or `int`), and a matching keyframe channel. |
| **Local variables** | Tracks stored on a **replay** (film) or on an **animation state** (VT6+). Formula path: `bbs.local.<id>`. |
| **Global variables** | Tracks stored on the **film**. Formula path: `bbs.global.<id>` (dot after `global`, not `bbs.global_name`). |
| **Host replay** | The replay whose evaluation context is running (modifier / form on that replay). Locals in formulas resolve against **this** store, not against whatever replay happens to be selected in the UI. |
| **Selected replay** | The replay the film UI has selected; the Variables panel edits **its** locals. Disabled when none is selected. |
| **State locals** | Tracks owned by an `AnimationState`. Inside a state, `bbs.local.*` **always** means these tracks (never the film replay’s locals). |
| **Variables modifier** | Existing stack type (`var.*`, rules, declared variables). **Not** this timeline; it **consumes** `bbs.local.*` / `bbs.global.*` when wired (VT3), and remains the way to drive **booleans** and complex overrides. |
| **Track color** | RGB persisted on the track; used by the track / keyframe chrome (same picker UX as keyframe color). Chosen at creation (random), editable later. |
| **Field expression** | A string on a **numeric modifier parameter** (float or int trackpad / slider on the modifiers timeline), e.g. `16 + bbs.global.strength`, persisted and evaluated each tick. Distinct from collapsing `UITrackpad`’s current one-shot `MathBuilder` evaluate-on-unfocus into a bare number. |
| **Last numeric literal** | The rightmost number token in a field expression (e.g. the `16` in `16 + bbs.global.strength`, or the `0.5` in `bbs.global.x * 0.5`). Drag / scroll / chevrons / arrow keys adjust **that** token, then keep the rest of the expression. |

---

## 3. Decisions to lock

| # | Decision |
|---|----------|
| **D-V1** | **Two categories only in the film panel:** Local (selected replay) and Global (film). No other scopes in v1. |
| **D-V2** | **Storage:** globals on `Film`; locals on `Replay`; later locals on `AnimationState` (VT6). Same track value type everywhere. |
| **D-V3** | **Formula paths:** `bbs.local.<id>` and `bbs.global.<id>`. Ids are stable identifiers (letters, digits, underscore; not starting with a digit) — same shape as `VariableNames` identifiers. Display `label` may differ and is not used in formulas. |
| **D-V4** | **Track kinds in this series: `float` and `int`.** No boolean / texture tracks here. Booleans stay on Variables-modifier rules (and future work), not on this timeline. Int tracks use an integer keyframe channel; float tracks keep the double channel of VT1 (CurveClip-compatible). |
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
| **D-V18** | **Primary numeric UX = field expressions on the modifiers timeline.** Float and int **trackpads and sliders** (bounded trackpads) in the **modifiers** film UI (shared `UIModifierPanel` / binding rows wired to the film or state animatable sink) accept a **persisted expression string**, not only a number. Example the user must be able to type and keep: `16 + bbs.global.variable_de_ejemplo`. Namespaces stay dotted (`bbs.global.<id>`). |
| **D-V19** | **Evaluate every tick; do not collapse to a bare number on commit.** Unlike today’s `UITrackpad.evaluate()` (which runs `MathBuilder` on unfocus and replaces the text with a number), a field expression **stays as text** in the control and in saved data. Playback / scrub resolve it through Modifier Math + the variables lookup. Invalid expression → treat as `0` + warning (same spirit as D-V8), never throw. |
| **D-V20** | **Drag adjusts the last numeric literal.** While the field holds an expression, cursor drag, scroll wheel, chevrons and up/down keys change **only the last numeric literal** in the string (same step / amplifier rules as today), rewrite that token, keep the rest, then re-evaluate the live preview value for callbacks. A plain number (no expression) keeps today’s behaviour. If the expression has **no** numeric literal (e.g. only `bbs.global.x`), drag is a no-op or temporarily refuses (record the choice in VT3f notes; prefer no-op + optional notice). |
| **D-V21** | **Expression vs keyframes:** a non-empty field expression **drives that parameter** at evaluation time. Numeric keyframes for the same param are **ignored while the expression is set** (UI should make that obvious: dim keys / notice). Clearing the expression restores normal number + keyframe behaviour. Inserting keys while an expression is set is either blocked or clears the expression after confirm — settle in VT3f; default proposal: **block** with a short notice. |
| **D-V22** | **Where expressions are stored:** sparse per-(modifier instance, param id) string map on the same host that owns the modifier keyframes (replay / state), written only when non-empty. Exact type name in VT3f (`ModifierFieldExpressions` or similar). Form stack defaults without a film/state host stay numeric-only unless a later phase opts in. |
| **D-V23** | **Scope of the widget change:** only modifiers-timeline numeric fields (film Modifiers dock / state modifiers when present). Do **not** turn every `UITrackpad` in the product into an expression field. Prefer an opt-in mode / subclass / wrapper used by `UIModifierPanel` and replay-binding weight trackpads, not a global `UITrackpad` behaviour change. |
| **D-V24** | **Int fields:** integer trackpads persist expressions the same way; the evaluated result is rounded/truncated to int for the param (match existing int trackpad rounding). Int **variable tracks** sample as integers; using an int var inside a float expression is allowed (widened to float). Using a float var in an int field expression is allowed; the **final** value is still converted to int. |
| **D-V25** | **Secondary path unchanged:** Variables-modifier rules (including expression mode + Add/Set/…) still work after VT3 and remain the way to drive **booleans** and multi-rule logic. Field expressions do not replace that system. |

---

## 4. Design

### 4.1 Domain

Suggested package: `mchorse.bbs_mod.film.variables` (pure domain; no `net.minecraft.*`).

| Piece | Role |
|---|---|
| `VariableTrack` (`ValueGroup`) | `name`, `label`, `color`, **`kind` (`float` \| `int`)**, keyframe channel matching the kind (double channel for float as in VT1; integer channel for int). VT1 shipped float-only; **VT1b** adds `kind` + int channel with sparse defaults so old tracks stay float. |
| `VariableTracks` (`ValueList<VariableTrack>`) | Ordered list; add / remove / rename-id with validation; sparse `fromData` / `toData`. |
| `Film#globalVariables` | Film-owned `VariableTracks`. |
| `Replay#localVariables` | Replay-owned `VariableTracks`. |
| `AnimationState#localVariables` | State-owned `VariableTracks` (VT6). |
| `VariableTrackNames` | Validate leaf id (already in VT1). |
| `FilmVariablesLookup` (interface) | Numeric get for local/global by id (double is enough at the formula boundary; ints widen). |
| `FilmVariablesResolver` | Tick (+ transition) sampling; **per-tick cache**. |
| `StateVariablesResolver` (VT6) | State time + state locals; globals only if a film lookup is attached. |
| `FieldExpressionLiterals` (pure helper) | Find / replace the **last numeric literal** in an expression string (VT3f). Zero-UI; unit-checkable. |
| `ModifierFieldExpressions` (name TBD) | Sparse map instanceId+paramId → expression string on the replay/state host (VT3f). |

Registration of “available variables” for UI / validators: enumerate tracks from the bound stores (`VariableCatalog`; red marks in VT3 / VT3f).

### 4.2 Adapter / UI

| Piece | Role |
|---|---|
| `UIVariablesTimelinePanel` (name TBD) | Film dock panel: Local / Global; track list (add, kind float/int, rename, delete, **color picker**); keyframe editor. |
| Wiring in `UIFilmPanel` | `panelById`, panels menu, undo, selected-replay binding; locals disabled with empty selection. |
| Rename warning | Best-effort scan of Variables rules, Math clips, **field expressions**, modifier formulas (scope in VT4). |
| **Modifier field expression UI (VT3f)** | Opt-in expression mode on modifiers-timeline float/int trackpads and sliders: keep text, allow letters for `bbs.…`, parse with Modifier Math + variables lookup, drag edits last literal (D-V20). Wire through `UIModifierPanel#wireAnimatableTrackpad` / binding rows. |
| Animation state editor (VT7) | “Variables” subsection; locals only; reuse VT4 widgets; field expressions work when state lookup exists. |
| Strings | `UIKeys` / JSON in all **22** locales when UI strings appear (VT3f notices, VT4 / VT5 / VT7). |

### 4.3 Formula wiring (VT3)

- `ModifierMathBuilder`: resolve `bbs.local.*` / `bbs.global.*` via injected `FilmVariablesLookup`. Today only a comment reserves the namespaces.
- Camera `MathClip`: **globals only**.
- Variables-modifier `RuleRuntime` / expression path: same modifier lookup.
- Missing variable: `0` + warning, never throw.
- **VT3f** reuses the same builder/lookup for field expressions; it does not invent a second parser.

### 4.4 Relationship to existing “three levels”

| Level | Namespace | This series |
|---|---|---|
| Instance / generator built-ins | `var.index`, … | Unchanged (Trail / Array / etc.) |
| Variables modifier declared / published | `var.<name>`, `var.<Modifier>.<name>` | Unchanged; **reads** timeline vars in expressions after VT3; still owns **boolean** / complex rule workflows |
| Film / replay / state timeline | `bbs.local.*`, `bbs.global.*` | **This blueprint** |
| Modifier field expressions | same `bbs.*` inside trackpad/slider text | **VT3f** (primary numeric UX) |

### 4.5 Field expressions (VT3f) — behaviour sketch

```text
Trackpad text (persisted):   16 + bbs.global.variable_de_ejemplo
At film tick t:              evaluate Modifier Math with lookup → e.g. 16 + 3.5 → 19.5
User drags right one step:   17 + bbs.global.variable_de_ejemplo   (last literal 16 → 17)
User clears to a number:     17   (expression map entry removed; normal number + keys again)
```

Hook into `ModifierParamResolver` (or the same layer keys already use): if an expression exists for `(instanceId, paramId)`, return its evaluated value and **skip** the numeric keyframe path for that param (D-V21).

Today’s `UITrackpad` already allows a limited math alphabet and collapses math on unfocus — VT3f must **opt in** a mode that (1) allows identifier characters for `bbs.local` / `bbs.global`, (2) keeps the string, (3) routes drag to last-literal rewrite instead of `setValue` on a bare double.

---

## 5. Phases

One phase per request; each compiles (`./gradlew compileClientJava`), its checks pass, blueprint notes updated, phase marked ✅, then **stop**. No commits by the agent. Reasoning levels measure invention / blast radius for the AI agent (and Cursor quota), not LOC.

| Phase | Reasoning | Content | Check / verify |
|-------|-----------|---------|----------------|
| **VT0** ✅ | **Medium** | This blueprint + README line. No code. | Developer sign-off. |
| **VT1** ✅ | **High** | Domain tracks + collections on `Film` / `Replay`; name validation; sparse serialization; enumerate available vars (float only at land). | `check_variables_timeline` + existing checks. |
| **VT1b** ✅ | **Medium** | Amend domain: track **`kind` float \| int**, int channel, create API, catalog, sparse load of VT1 float tracks as float. | Extend variables timeline check: int round-trip, old float track loads as float. |
| **VT2** ✅ | **High** | `FilmVariablesResolver` + lookup API; film-tick sampling; per-tick cache; host-replay locals vs other replay; float and int sample to double at the formula boundary. | Isolated check: interpolate; before first key; other replay’s locals invisible. |
| **VT3f** ✅ | **Very high** | **Modifier field expressions:** persist expression map; resolve in `ModifierParamResolver`; opt-in trackpad/slider mode on modifiers timeline (keep text, parse `16 + bbs.global.…`, **drag last literal**); strings for notices; no Variables panel required if tracks exist in data. | Domain check for last-literal rewrite + expression resolve; compile client; in-game: type expression, scrub film, drag trackpad. |
| **VT3** ✅ | **High** | Wire Modifier Math + Variables rules + camera Math (**globals only** on camera); missing → 0 + warn; API ready for future Math modifier. (May share lookup work already done for VT3f.) | Isolated formula / rules check. |
| **VT4** ✅ | **Very high** | Film dock Variables panel; Local/Global; CRUD + **kind**; track color; keyframe editor; rename warning (include field expressions); layout / undo; **UI strings ×22**. | Compile; in-game panel checklist. |
| **VT5** ✅ | **Low** | How-to guide (include field-expression examples); leftover parity; README. | `organize_lang.py --parity`. |
| **VT4b** ✅ | **Medium** | *Requested after VT4.* (1) **Reorder tracks** in the Variables panel like the Modifiers timeline (`VariableTracks.moveTrack` in the domain, drag in the label column, undo; the ids of the list are positional, so a move must keep them consistent). (2) **Red unknown variables** in formula editors and in trackpad / slider expressions: mark `bbs.local.*` / `bbs.global.*` names with no track in the bound stores (`VariableCatalog`), and show `getExpressionIssues()` / `Trace.missing()` where the warnings belong; new strings x22. | Domain check for `moveTrack`; compile; in-game. |
| **VT6** ✅ | **High** | `AnimationState` local store; state-time evaluation; `bbs.local.*` = state; `bbs.global.*` only with film. | Isolated state check. |
| **VT7** ✅ | **High** | State editor Variables section (locals only); reuse VT4 widgets; field expressions when state host is active. | Compile; in-game. |
| **VT8** ✅ | **Low** | Closure: review, checklist, README/blueprint status, guide polish. | All checks green. |

### 5.1 Quota / execution priority (amended)

Hard dependencies: **VT1 → VT1b → VT2 → VT3f**. VT3f is the product priority (numeric UX without a Variables modifier). VT4 is still needed to **author** tracks in the UI, but VT3f can be verified with tracks created in domain/checks or temporary fixtures.

Recommended request order to spend remaining Cursor quota on the hard path:

1. **VT1b** (Medium) — int kind  
2. **VT2** (High) — evaluation (required before expressions mean anything at tick)  
3. **VT3f** (Very high) — **field expressions / last-literal drag** ← main quota target  
4. **VT3** (High) — Variables rules + camera Math (completes consumers)  
5. **VT4** (Very high) — Variables timeline panel  
6. **VT6 → VT7** — states  
7. **VT5 → VT8** — guide / closure  

Still **one phase per chat request**. Do not start VT3f before VT2.

---

## 6. Agent / model effort (summary)

| Phase | Agent effort | Why |
|-------|----------------|-----|
| VT0 | Medium | Cross-doc decisions; no code risk. |
| VT1 | High | New persisted model on Film/Replay; sparse Value patterns; must not break old films. |
| VT1b | Medium | Kind + int channel without breaking VT1 float data. |
| VT2 | High | Correct host scoping, interpolation contract, cache invalidation. |
| VT3f | Very high | Persistence + param resolver + careful `UITrackpad` opt-in; last-literal editing; undo/scrub; must not break normal numeric trackpads. |
| VT3 | High | Three consumers, two profiles (camera vs modifier), warn-not-throw, validator UX. |
| VT4 | Very high | Dock/layout/undo, dual category UI, kind picker, keyframe reuse, color, rename scan, i18n×22. |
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
5. Rename local id used in a formula / field expression → warning; string still has old name (broken → 0) until edited by hand.  
6. Track color: new track gets a random color; changing it persists after save/reload; keyframes still edit as usual.  
7. No replay selected → Local category disabled; Global still works.  
8. Animation state: local track at state time; live world `bbs.global.*` → 0; state inside film can read film globals.  
9. Layout: Variables panel in panels menu, dock layout save/load, undo add/delete track.  
10. `organize_lang.py --parity` clean for keys added in this series.  
11. **Field expression:** on a Shake (or similar) float trackpad in the modifiers timeline, type `16 + bbs.global.variable_de_ejemplo`, unfocus — text **stays**; scrubbing the film changes the effective parameter; dragging the trackpad changes `16` → `17` (etc.) and keeps the `+ bbs.global.…` suffix; save/reload restores the expression.  
12. **Int field / int track:** same pattern on an int trackpad with an int global; boolean toggles are **not** expression fields (use Variables rules).  
13. Plain numeric trackpad (no expression) still behaves exactly as before.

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
- **Expression with no numeric literal:** drag adds a `+ n` / `- n` term at the end (amends D-V20; see the VT3f notes).  
- **Expression set + existing keys:** keys ignored until expression cleared (D-V21).  
- **Typo `bbs.global_foo` (underscore, no dot):** not a timeline variable; parse fails or name unknown → `0` + warning (teach dotted form in the guide).

---

## 9. Open questions and unverified assumptions

Settled in conversation:

- Track color **persisted**; **random** at create; picker like keyframe color.  
- Camera Math: **globals only**.  
- **Float + int** tracks; **booleans** not on this timeline (Variables rules instead).  
- **Field expressions** on modifiers-timeline trackpads/sliders as primary numeric UX; last-literal drag; persist string (do not collapse like today’s trackpad math).

Still soft / verify in implementation notes:

1. ~~**Exact sparse `toData` shape**~~ — settled in VT1: the owner omits the key of an empty list; a track is always written whole (see the VT1 notes).  
2. **Before-first-key** interpolate behaviour of `KeyframeChannel` — read in VT1 (`findSegment` holds the first key before it, the last after it; an empty double channel interpolates to `0D`), so D-V14 matches the channel; VT2 verifies it with a check.  
3. **Rename reference scan scope** (rules, Math clips, **field expressions**) — VT4.  
4. **Warning channel** for missing vars — VT3 / VT3f.  
5. ~~**Random color algorithm**~~ — VT1 helper is fine.  
6. ~~**Feature gate** for the Variables panel~~ — VT4: follows the Modifiers feature.  
7. **Exact storage type** for `ModifierFieldExpressions` (on replay vs on modifier instance) — VT3f.  
8. **Block vs confirm** when inserting keys while an expression is set — settled in VT3f: keys are **ignored, not blocked** (D-V21 amended); a notice is still possible later.  
9. Whether form-editor modifier panels (no film) get the same opt-in when only state/form hosts exist — default **film/state animatable sink only** for VT3f.

This blueprint amendment is ready for developer sign-off before **VT1b**.

---

## 10. Phase notes

### VT0 implementation notes ✅

- Blueprint created; README index line added.  
- Closed with the developer: persisted track color; random color on create; keyframe-like color UI; camera Math = `bbs.global.*` only.  
- Execution priority after sign-off: originally VT1→VT2→VT3→VT4→…; **amended** after VT1 to put field expressions first (see §5.1 and the amendment notes below).  
- No Java / checks in this phase.

### Blueprint amendment (2026-11-04) — field expressions + int ✅ (docs only)

- Product: primary numeric path is typing e.g. `16 + bbs.global.variable_de_ejemplo` in a **modifiers timeline** float/int trackpad/slider; text persists; drag edits the **last numeric literal**; booleans stay on Variables rules.  
- Decisions added: **D-V18…D-V25**; **D-V4** widened to float+int.  
- New phases: **VT1b** (int kind), **VT3f** (field expressions, Very high). Quota order: VT1b → VT2 → **VT3f** → VT3 → VT4 → …  
- No Java in this amendment.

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

### VT1b implementation notes ✅

- **`VariableKind`** (`FLOAT` = `float`, `INT` = `int`; `of(id)` gives `null` for an id of a later version).
- **`VariableTrack`** gains `kind` (`ValueString`, default `float`) and `intKeyframes` (`KeyframeChannel<Integer>`, key `int_keyframes`, integer factory) beside the double `keyframes` of VT1. A track has both channels but **only the one of its kind is used and saved**: `canPersist` writes `kind` and `int_keyframes` only for an int track and `keyframes` only for a float one. A track saved by VT1 (no `kind`) is a float track and **saves exactly as it did**; an int track writes `kind: "int"` and its own channel and no `keyframes`. `getKind()`, `isInt()` and `getChannel()` (the double channel of a float track, the integer one of an int track, as `KeyframeChannel<? extends Number>`) are what VT2 and the editors use. The kind is chosen at creation and does not change.
- **Load (`fromData`):** a missing kind is float; an unknown kind (a later version) loads as an **empty float track** (kind and keys dropped, as VT1 did for foreign key types); keys of the wrong value type in the channel of the kind are dropped (an int track stays an int track, empty); a track reloaded over another loses the old kind. Both channels are cleared before loading.
- **Create API:** `VariableTracks.addTrack(name)` and `addTrack(name, color)` stay float; new `addTrack(name, kind)` and `addTrack(name, color, kind)`. Names are shared by both kinds (an int and a float track cannot have the same name). `validTracks()` (the readable tracks, the first of each valid name) is new and `validNames()` is built on it.
- **Catalog:** `VariableCatalog.entries(locals, globals)` returns `Entry(formulaName, kind)` in the order of `formulaNames`, which is unchanged (names only).
- **Not in this phase:** sampling at a tick (VT2: it will ask the track, through `getChannel()` / a `sample` method, so the resolver does not depend on the kind), widening an int to a float in formulas (VT2 notes) and any UI.
- **Check:** `check_variables_timeline` (`checkKinds`): creation with a kind, shared names, channel factories, what each kind writes, round trip, a VT1 track loads and saves as float, reload over an int track, a later kind, wrong key type, the catalog with kinds and copying a replay with an int track. The VT1 checks and the rest (`array_modifier`, the Trail, rule, replay-order, stack-gate and contract checks) pass; `compileClientJava` compiles.

### VT2 implementation notes ✅

- **Pure domain, same package (`film.variables`), no wiring.** Nothing reads it yet: the formula profiles (VT3), the field expressions (VT3f) and the panel (VT4) will.
- **`VariableTrack#sample(tick)`:** the value of the track as a `double` whatever its kind, through `getChannel().interpolate((float) tick)`. This **verifies D-V14 against `KeyframeChannel`** (`findSegment`): no keys → `0`; one key → that value everywhere; before the first key → the first value; after the last (or at it) → the last value; between keys → the interpolation of the channel (the interpolation of each key, as in the Curve clip). An int track gives a whole number at every tick (the integer factory casts the interpolated value), widened to `double` here, which is the formula boundary of D-V24.
- **`FilmVariablesLookup`** (the API formulas use): `has(name)`, `value(name)` and `missing()`. Names are the formula names (`bbs.local.<id>`, `bbs.global.<id>`). A name that cannot be read — it does not exist, the context has no such store, or it is not a timeline variable at all (`var.index`, `bbs.global.`, `bbs.global.a.b`, empty, `null`) — gives `0`, is noted in `missing()` (each once, in the order first asked; `has` notes nothing) and **never throws**. `FilmVariablesLookup.NONE` is the empty lookup for hosts with no variables. The warning is not produced here (VT3 reads `missing()`).
- **`FilmVariablesResolver(locals, globals)`:** the two stores, either `null` (the camera Math clip has no host: locals missing; a state in the live world has no film: globals missing). The **locals are those of the host replay passed in, never the selected one**: another replay's local of the same name is invisible (a local `speed` on two replays reads each its own; a local that only another replay has is missing). `at(tick)` returns the lookup of a tick (film tick with its fraction for the transition).
- **Cache:** the lookup of the **last tick** is kept (the same object for the same tick); each name is sampled **once per lookup** and remembered; the readable tracks are indexed when the lookup is made (`validTracks`: valid names, the first of a repeated name, so a track loaded with a bad name is not readable). The runtime is meant to make one resolver per evaluated frame (nothing is sampled until a name is asked, so it is cheap); an editor that changes the tracks while a resolver lives calls `invalidate()`. A lookup does not see changes made after it was made (checked).
- **Decisions taken (revisable):** (1) the cache is per resolver instance and per tick (no global state, as the architecture rules ask); (2) the lookup has no tick argument: it is made for a tick, so a formula engine can hold it for the whole evaluation; (3) a value is sampled with a `float` tick, as every channel in the project is.
- **Check:** `tools/check_variables_resolver.py` (`VariablesResolverCheck`): keys (at, before, after, between, fractional tick, no keys, one key), int tracks, hosts (own locals, globals shared, locals of another replay invisible, no host, no film, no stores), missing names (0, noted once in order, never an exception), tracks with a bad or repeated name, the cache (same tick, other tick, sampled once, `invalidate`, a track added later). `check_variables_timeline` and the other checks (`array_modifier`, the Trail, rule, replay-order, stack-gate and contract checks) pass; `compileClientJava` compiles.
- **Not done on purpose:** formulas (VT3), expressions in trackpads (VT3f), UI, states (VT6+).

### VT3f implementation notes ✅

- **Domain (`modifiers.math`, `film.variables`, `modifiers.keyframes`), zero-UI.**
  - **`FieldExpressionLiterals`**: `last(text)` (the last numeric literal: not a digit inside a name such as `bbs.global.a1`; a `-` belongs to the literal only when it is a sign, not a subtraction), `add(text, delta)`, `format(value)` (up to 3 decimals, no trailing zeros), `isPlainNumber`, `hasName`.
  - **`FieldExpression`**: one text parsed **once** with the Modifier Math profile (no second parser, as the blueprint asks) and evaluated at a tick with a `FilmVariablesLookup`. Invalid text, an exception or a non-finite result read `0`. `ModifierMathBuilder` now creates `bbs.local.<id>` / `bbs.global.<id>` when a formula names them (`getTimelineVariables()`); `declare` still rejects `bbs.*`.
  - **`HostVariables(locals, globals)`**: the variables of one host kept for as long as it lives; it makes the `FilmVariablesResolver` again when a store is another one (a replay moved to another film) or `VariableTracks.revision()` changed. `VariableTracks` now counts every change in it (a key, a track added, renamed or removed) through `postNotify`, so a formula follows the editor without anyone calling `invalidate()`.
- **Storage (D-V22):** `ModifierKeyframeMaps` holds the expressions in its own reserved key `__expressions` (path → text), **sparse** (written only when not empty; data without the key loads unchanged and clears what was there). They live on the same host as the keys: a replay's `modifierKeyframes` and the film's `clipModifierKeyframes`, so copying a replay copies them. `setExpression` is one undo step (`preNotify` / `postNotify`).
- **Resolution (D-V21):** the hook is `ModifierKeyframeResolver.resolveFloat`, the lowest float layer, so `ModifierParamResolver.resolveFloat / Int / Enum / Host` and the sink's `readFloat` all follow it. A path with an expression returns its value **before** any channel is looked at: the keys are ignored while it is set and come back when it is cleared. Int parameters convert the final value. Form defaults (no film) stay numeric. `Replay` wires `HostVariables(localVariables, film.globalVariables)` in its constructor (the globals are found through Replay → Replays → Film at each read, so a moved replay follows its new film); `Film` wires the clip maps with globals only. Both wirings are permanent, not UI-dependent.
- **Warnings for VT3:** `ModifierKeyframeMaps.getExpressionIssues()` collects the invalid texts and the names that could not be read since `clearExpressionIssues()`; nothing is displayed yet (no new strings in this phase).
- **UI (opt-in, the form editor is untouched):** `ModifierAnimatableSink` gains `supportsExpressions / readExpression / writeExpression` (the timeline sink supports `FILM_REPLAY` and `FILM_CLIP`). `UITrackpad.expression(getter, setter)` is the opt-in; the getter gives `null` when the host cannot have expressions, so every other trackpad behaves exactly as before. With an expression set: the field shows its text in the accent colour (and is never drawn as a slider); drag, wheel, chevrons, arrow keys, middle-click and ctrl-round all go through `setValueAndNotify` and **rewrite the last literal** (clamped to the field range); a model refresh does not replace it with the evaluated number. Typing is committed once, on unfocus, and only if the text changed: text with a name becomes the expression, a plain number replaces it as a number (and keys as before), arithmetic without names collapses to a number as always, an emptied field keeps the expression. Letters, `_` and `,` are allowed in `onlyNumbers` fields that have the opt-in. `UIModifierPanel.wireAnimatableTrackpad(trackpad, paramId | Supplier)` is the call; it is used by Array, Color, Glint, Outline, Overlay Transform, Shake (amount, speed, phase), Step, Trail and Variables.
- **Decisions taken (revisable):** (1) an expression needs **a name** (`hasName`); `2*3` is still arithmetic and becomes a number; (2) keys are **ignored, not blocked** (the default proposal of D-V21 said block; blocking needs a notice string, so it waits for VT4/VT5 with the other strings; the timeline editor still lets the user insert keys that do nothing while the expression is set); (3) *(amended after the first VT3f)* a drag edits the **last literal**, and an expression with **no literal** gets one added at its end: dragging `bbs.global.x` up gives `bbs.global.x + 1`, down past zero `bbs.global.x - 1`, and the next drag edits that term. A literal that ends the text after a binary `+` or `-` counts with the sign of its operator (`x - 3` is -3, dragging up makes it `x - 2`, then `x + 1`), so dragging up always makes the result larger; the drag value is a term of the text, so it is **not clamped to the range of the field** (`FieldExpressionLiterals.offset / set`); (4) the expression is stored per canonical path (instance + bank + param), so each bank keeps its own.
- **Not wired on purpose:** the binding rows of the replay (`UIModifierReplayBindingRow`), the envelope and per-limb weight trackpads, the colour-mask transform and the Shake limb phase (they have no single param id of their own); the animation-state host (`ANIMATION_STATE` does not offer expressions until VT6/VT7); the red mark for unknown variables (VT3/VT4).
- **Check:** `tools/check_variables_expressions.py` (`VariablesExpressionsCheck`): the literals (steps, signs, decimals, names with digits, calls, parentheses, no literal), expression evaluation (globals, locals, int tracks, functions, `var.tick`, invalid, non-finite, missing noted), maps (sparse, round trip, old data, junk entries, reserved key is no channel), resolution (expression beats keys, follows the tick, int conversion, form editor numeric, other params untouched, a change of the variable is read at once, clearing restores the keys, invalid and missing give 0 and are noted, no host reads 0) and `HostVariables` (locals and globals, same lookup while nothing changes, revision bumps, renamed and added tracks, moved film, no film). Every earlier check (`variables_timeline`, `variables_resolver`, `array_modifier`, replay order, stack gate, type contract) passes; `compileClientJava` compiles; imports organized.
- **In game (pending):** film with a global track → modifiers timeline → type `16 + bbs.global.<name>` in a Step/Array/Trail trackpad, scrub the film (value follows), drag/wheel/chevrons (the 16 changes), type a plain number (expression goes away), save/load the film, undo/redo, form editor trackpads unchanged.

### VT3 implementation notes ✅

- **One place knows how a formula reaches the timeline: `film.variables.TimelineMathBuilder`** (extends `MathBuilder`). It creates `bbs.local.<id>` / `bbs.global.<id>` the moment a formula names them (any well formed name, whether or not a track exists, so a track made later is read without compiling again), `getTimelineVariables()` lists them and `load(FilmVariablesLookup)` sets each one from the lookup. `ModifierMathBuilder` now extends it (the branch that VT3f had put there moved up), so the Modifier Math profile, the Variables rules, the field expressions and the camera Math clip share it. Names that are not timeline variables (`bbs.global.a.b`, `bbs.cloud.x`, `bbs.global.`) stay unknown and keep the red mark.
- **Host lookup API:** `ModifierKeyframeMaps.variablesAt(tick)` gives the `FilmVariablesLookup` of the host (the one VT3f wired through `HostVariables`; `NONE` for a host with none) and `noteVariableIssues(names)` adds to `getExpressionIssues()`, which now collects **every** timeline problem of the host's formulas (invalid field expressions and variables that could not be read). A future Math modifier needs nothing else: build a `ModifierMathBuilder`, `load(maps.variablesAt(tick))`, evaluate, `maps.noteVariableIssues(lookup.missing())`.
- **Variables-modifier rules (D-V8, D-V25):** `RuleRuntime.load` takes the lookup of `maps` at the tick of the walk and loads it into the builder before the built-ins; a formula compiled for the first time during the walk is loaded right then (no one-frame lag); the condition and the value of a rule both read `bbs.*`. A rule never stops because a variable is missing: it reads 0 (so `bbs.global.x > 0` is false and `bbs.global.x + 3` is 3) and the names are noted on the maps once per walk. Host cases: a replay reads its locals and the film's globals; the clip modifiers of the film (`FILM_CLIP`) have **no locals** (read 0, noted); `FORM_DEFAULTS` or no maps (the form editor) read 0 and note **nothing** (there is no film to blame). `ModifierRuleEvaluator.Trace` gains `missing()` for the live view (shown with the VT4/VT5 strings).
- **Tick:** rules read the variables at the tick the walk passes (the present of the host, the same for every copy of a Trail / Array), which is the film tick of D-V5.
- **Camera Math clip (D-V7):** `MathClip.builder` is a `TimelineMathBuilder`; the clip finds its film by walking its parents (no change in the controllers: world, play, editor runner and batch all run through the clip) and reads `HostVariables(no locals, film.globalVariables)` at `context.ticks + transition`. `bbs.local.*` parses (the formula keeps working) but has no host: it reads 0 and is noted. A clip in no film reads every name as 0. `getVariableIssues()` / `clearVariableIssues()` give the names the **current** expression asked for that could not be read (the builder keeps variables of earlier versions of the expression, so the clip filters by the current text). Nothing is looked up when the expression names no timeline variable (an untouched expression costs nothing).
- **No new strings** (the warnings are data until VT4/VT5). **Not done on purpose:** the red mark of an unknown track in the formula editors and the rename scan (VT4), the Math modifier type (D-V13), animation states (VT6/VT7), booleans.
- **Known limits:** the issues of a Variables modifier can include names of rules that were edited since the builder was last rebuilt (it is rebuilt when the visible variable names change); they are a hint for the warning, not an exact list. `Film` cannot be built outside the game, so the check runs the camera clip with no film (names read 0 and are noted) and the film path through `HostVariables` directly, as the earlier phases did.
- **Check:** `tools/check_variables_formulas.py` (`VariablesFormulasCheck`): a rule reads a global at the tick and follows the film (first evaluation included), global + local, a condition on a global, a changed key is read by the next evaluation, missing names (0, noted, the rule still applies), a track created later is read without recompiling, a host with no locals, form defaults and no maps, the trace's `missing`, the shared builder (loaded values, unknown names, the Modifier Math validation, `declare` rejects `bbs.*`) and the camera Math clip (accepts / refuses names, reads 0 and notes with no film, untouched without timeline names). The VT3f check gains the sum / subtraction cases. Every other check passes except `check_color_modifiers` (`color_mask: the Limb scope is for the effects, not the mask`), which also fails without these changes, `check_java_fixture` (needs an argument) and `check_model_fog_textures` (needs PIL); `compileClientJava` compiles; imports organized.
- **In game (pending):** a global track `strength`; a Variables modifier rule with expression `bbs.global.strength * 2` on a Shake amount and scrub the film; a camera Math clip with `x + bbs.global.strength`; a name that does not exist (nothing breaks, value 0); drag a field expression with no number (`bbs.global.strength` → `+ 1`).

### VT4 implementation notes ✅

- **Panel:** `ui.film.variables.UIVariablesTimelinePanel` (client orchestrator, registered like the Modifiers timeline). The tracks, names, kinds and keys are the domain (`film.variables`); the widgets are the shared keyframe ones (`UIKeyframeEditor` + `UIFilmKeyframes`, so the film cursor, the duration and the clip background are the film's); what is done to a track is `VariableTrackActions`; the two tabs are `UIVariableScopeBar` (same icon-tab chrome as Replay / Clips of the Modifiers timeline: user icon = **Local**, globe = **Global**, tooltips with the formula prefix). A `+` button next to the tabs and the context menu of the sheets add a **float** or **integer** variable.
- **Registration (D-V16):** id `variables` (`UIFilmPanel.PANEL_VARIABLES_ID`), in `panelById` (so the Panels menu, the hidden-panels setting, the layout presets and the tab visibility work as for every dock panel), `FilmDockRequiredPanels` (known panel; stacked next to the Modifiers tab), `FilmWorkspace` (mount / remove) and the dock icon / label. **Gate (D-V17):** it follows `ModifiersFeatures.isEnabled()` exactly like the Modifiers timeline, because the field expressions that read the tracks live there; when the feature is off the panel is removed from `panelById` and from the layout. Changing this to "always available" is a one-line change in `FilmDockRequiredPanels` / `FilmWorkspace.syncModifiersFeature`.
- **Local vs global (D-V1, D-V6):** Global edits `film.globalVariables`; Local edits the **selected replay's** `localVariables` (`replayEditor.getReplay()`); with no replay the graph says so and the add actions do nothing. Changing the selected replay rebuilds the sheets.
- **Keeping the sheets in step:** the panel rebuilds the sheets only when the store or the list of tracks (or a track's channel, after a load) changes, and refreshes names and colors **in place** each frame, so a rename or a color drag does not drop the picked key. An integer track is listed as `name (int)`. A new track gets a key `0` at tick 0 so there is something to see and drag.
- **Per track (context menu on a sheet):** Rename, Change color, Copy formula name (puts `bbs.global.name` / `bbs.local.name` on the clipboard), Remove. **Color (D-V11)** uses the same `UIColorPicker` popup as the other color fields; the picker writes the track color live. Names go through `VariableTracks.check` / `rename`, so invalid and duplicate names are refused with a notice.
- **Rename and remove warn (D-V10):** `film.variables.VariableReferences` scans the film for the name as a whole name (not as the start of a longer one) in the field expressions of every replay and of the film's clip modifiers, the conditions and values of every Variables-modifier rule (replay forms and their body parts, replay context stacks, the film's clip stack) and the camera Math clips, and the prompt / confirmation shows the count. Formulas are **not** rewritten. A local name is counted film-wide (another replay with a local of the same name counts too: the number is an upper bound).
- **Key editing and undo (D-V16):** the picked key is edited in a **side inspector of the panel** (200 px, only while a key is picked) instead of the shared film edit area, so the editor-mode controller of the film (`FilmEditorModeController`) is untouched; the undo id is `variables_keyframe_editor`; the tracks hang from the film, so the film undo handler records every change like any other value.
- **Strings:** 19 keys (`bbs.ui.film.workspace.variables`, `bbs.ui.film.variables.*`) in **all 22 languages** in this change, translated in each language with the terminology the files already use (Variables, Rename, Color, Copy, Remove, replay, film, keyframe). No English copies outside `en_us`; placeholders (`%s`, the reference count) are the same in every language; the technical names `bbs.local.name` / `bbs.global.name` are kept. `organize_lang.py` sorted the files; the 22 files only gained the 19 keys. **Not reviewed by native speakers** — the translations of Arabic, Persian, Hebrew, Urdu, Thai, Korean, Vietnamese and Hungarian in particular deserve a pass. `organize_lang.py --parity` still reports the older keys that the non-English files never had (not these).
- **Not done on purpose:** the red mark of unknown tracks inside the formula editors and the warning display of `getExpressionIssues()` / `Trace.missing()` (the data is there; showing it needs a place in the Variables-modifier and trackpad chrome), reordering tracks (`moveTrack`), editing the display `label`, animation states (VT6/VT7).
- **Check:** `check_variables_formulas` gains the reference scan (whole-name counting, locals and globals apart, the maps' expression texts); everything else is unchanged and passes; `compileClientJava` compiles; imports organized; languages checked with a script (19 keys in each file, same placeholders, no English copies, formula ids kept). **The panel itself is compile-verified only** (`Film` and the UI cannot run outside the game).
- **In game (pending):** film → Panels menu → Variables (with Modifiers enabled); add a global float and an integer variable; drag keys, scrub the film; right-click a track → rename (see the reference count), color, copy name, remove; switch to Local with and without a replay selected; type `16 + bbs.global.<name>` in a modifier trackpad and watch the value follow the keys; undo / redo each step; hide and show the panel; reload the film.

### VT5 implementation notes ✅

- **Docs only, no code.** New operator guide [how-to-variables-timeline.md](how-to-variables-timeline.md): the two kinds and what each host reads, the panel, field expressions (with the drag table, including the sum / subtraction added to an expression with no number), rules and camera Math, what happens when a name is missing, four worked examples. Linked from the README.
- **Parity:** VT4 already shipped its 19 keys in the 22 languages; VT5 adds no strings, and `organize_lang.py --parity` reports no key of this series. The older mismatches (keys the non-English files never had) are unrelated.
- **Extra phase VT4b** (reorder tracks; red unknown variables in formula editors and trackpad / slider expressions) is registered in the phase table, not started.

### VT4b implementation notes ✅

- **Reorder tracks:** `VariableTracks.moveTrack(track, to)` (one undo step; the ids follow the places; refused when nothing changes). In the Variables panel each track has the same drag handle as the Modifiers timeline (`VariableTrackHeaderChrome`, hidden with a single track): drag a row, release on the place; the panel rebuilds the sheets on the next frame.
- **Unknown variables in red:** `VariableReferences.unknown(text, exists)` lists the `bbs.local.*` / `bbs.global.*` names of a text that cannot be read, once each, in order. `ModifierAnimatableSink.unknownVariables(text)` asks the host maps (`variablesAt(tick).has`), so it is empty in the form editor (no film). Two places use it: a **field expression** in a trackpad / slider is drawn in red instead of the accent color (`UITrackpad.expressionIssue`), and the **condition / value of a Variables rule** goes red with the tooltip *Unknown variable: names* (new key `bbs.ui.film.variables.unknown` in the 22 languages). The formula still compiles and reads 0 for the missing name (D-V8); the mark is only a hint, and it is refreshed when the field is edited or the panel is rebuilt, not while a track is added elsewhere.
- **Not done:** red inside the camera Math clip editor and a list of `getExpressionIssues()` / `Trace.missing()` in the live view (the red marks cover the places where the text is edited). No tooltip on a red trackpad expression (the trackpad has no dynamic tooltip).
- **Check:** `check_variables_formulas` gains `moveTrack` (order, ids, revision, refused moves) and `unknown` (listed once in order, known names, names that are part of other names); the rest of the suite passes; `compileClientJava` compiles. The drag and the colors are compile-verified only.
- **In game (pending):** with 3+ variables, drag one by its handle and undo; type `bbs.global.nope + 1` in a trackpad (red) then create `nope` and re-open the field; a Variables rule with `bbs.global.nope > 0` (red, tooltip).

### VT6 implementation notes ✅

- **Domain only (plus one editor mark).** `AnimationState.localVariables` (`VariableTracks`, key `local_variables`), sparse exactly as on a replay (`clearIfAbsent` before loading, `canPersist` skips an empty list). Inside a state `bbs.local.*` is **always** the tracks of the state; a replay that plays the state does not merge its own locals in (D-V12).
- **State time:** the state's `modifierKeyframes` get `setVariables(HostVariables(localVariables, globals))`. The state is evaluated with the state tick (`StatePlayer`, the form editor preview), and every formula that reads the maps (field expressions, Variables rules, `variablesAt(tick)`) samples at that same tick, so locals follow the state time with no further wiring.
- **Globals (D-V12):** read-only, only with a film. A state's data does not say which film plays it (the form it hangs from is not parented to a replay), so `AnimationState.attachFilm(Supplier<VariableTracks>)` is the hook the runtime that plays a state inside a film uses; without it (or after a parent walk finds no `Film`) `bbs.global.*` reads 0 and is noted in `getExpressionIssues()`. **Not wired yet:** nothing calls `attachFilm` in the film player, so inside a film the globals of a state read 0 until that call is added (small, but it needs a look at how the film controller builds its forms; left for VT7 with the editor, or a follow-up).
- **Camera Math clip editor (requested with VT6):** `MathClip.unknownVariables(text)` lists the timeline names the clip cannot read (a global that does not exist, every local because a camera clip has no host, every global when the clip is in no film). `UIMathClip` colors the expression red when it does not parse **or** names such a variable, with the tooltip *Unknown variable: names* (key from VT4b; no new strings), also when the clip is loaded.
- **No UI for state variables yet** (the Variables section of the state editor is VT7); the data exists and formulas already read it.
- **Check:** `tools/check_variables_states.py` (`VariablesStatesCheck`): no key when empty, an expression of the state follows its local at the state time, save / load, reload without the key clears, global 0 and noted with no film, read from an attached film, stores kept apart. All earlier checks pass; `compileClientJava` compiles. The Math clip mark is compile-verified only.

### VT7 implementation notes ✅

- **The panel became host-agnostic.** `VariablesHost` (scopes, the tracks of a scope, the keyframe view, duration, background, undo id, the texts to scan for references, optional edit target) is all `UIVariablesTimelinePanel` knows about its surroundings. `FilmVariablesHost` is the film dock behavior of VT4 unchanged (Local + Global tabs, own inspector); the state editor has `StateVariablesHost`. `VariableTrackActions` now takes the reference texts from the host, and `UIVariableScopeBar` takes the list of scopes.
- **State editor (D-V12):** a third category **Variables** next to Base and Modifiers (curves icon; label reuses *Variables*; one new tooltip key `bbs.ui.forms.editor.states.category.variables_tooltip` in the 22 languages). It shows **only the local tab** of the open state (`state.localVariables`); keys are edited in the form editor's shared keyframe inspector, as the state's other tracks (`UIAnimationStateKeyframes`, `InspectorMode.KEYFRAME`); the duration is the state's. The category appears with the Modifiers feature, like the Modifiers category. Rename / remove count references in the state's expressions, its context modifiers and the form's modifier stacks (`VariableReferences.texts(state, form)`).
- **Field expressions in states:** the animatable sink offers expressions for `ANIMATION_STATE` too, so trackpads and sliders of the Modifiers category of the state editor take `16 + bbs.local.wave`, drag the last number and turn red for unknown variables. A state in the form editor with no film reads `bbs.global.*` as 0 (noted).
- **Globals of a state inside a film (the VT6 gap):** `Form.attachFilmVariables(globals)` attaches the film's global tracks to the states of a form and its body parts; `BaseFilmController` calls it on the copy of the form of every replay entity. Read-only, as D-V12 says. Not attached anywhere else (the live world has no film: globals read 0).
- **Not done:** states played by the server-side or by other film entry points that do not go through `BaseFilmController` (they read the globals as 0); reordering and everything else of the panel works as in the film dock. In-game only: the category, creating a variable in a state, keys, an expression in a state modifier, a film with a state that reads `bbs.global.*`.
- **Check:** `check_variables_states` (VT6) covers the domain; the UI and the film attach are compile-verified. All earlier checks pass; `compileClientJava` compiles; the 22 languages hold the new tooltip.

### VT8 closure ✅

- **Review:** all domain checks of the series green (`variables_timeline`, `variables_resolver`, `variables_expressions`, `variables_formulas`, `variables_states`) plus the modifier suites that share code (`array_modifier`, `replay_order`, `modifier_stack_gate`, `modifier_type_contract`, `rule_*`, `trail_*`); `compileClientJava` compiles; the 22 language files hold every key of the series with matching placeholders. Known failures that are **not** from this series: `check_color_modifiers` (`color_mask: the Limb scope is for the effects, not the mask`, also failing before), `check_java_fixture` (needs an argument), `check_model_fog_textures` (needs PIL). `organize_lang.py --parity` still lists older keys the non-English files never had; none of this series.
- **Checklist of section 7, by what was verified:**
  - *Verified by a domain check:* 1 (rules follow the curve), 2 (locals per host), 3 (camera Math: local reads 0 and is noted, no crash; the film path through `HostVariables`), 4 (sparse persistence), 5 (rename keeps the old string; the count of references), 8 (state locals at state time; globals 0 without a film, read from an attached one), 11 and 12 (expressions, literal rewrite, int conversion), 13 (plain trackpads: no getter, unchanged code path).
  - *Compile-verified only, to be seen in game:* 5 (the prompts), 6 (color picker and persistence through save / reload), 7 (Local tab with no replay), 9 (Panels menu, layout save / load, undo of add / delete / reorder), the typing / unfocus behavior of 11, the state editor category, the red marks, the film attach of state globals, and 10 for the series' keys (script-checked).
- **Open items, none blocking:** native review of the 21 non-English translations; the unwired trackpads (colour-mask transform, replay binding rows: see the follow-up below); no Math modifier type and no publish-from-stack (D-V13 / D18, out of scope by design).
- Series status: **VT0–VT8, VT1b, VT3f, VT4b all landed.**

### Follow-up: notice for keys under an expression ✅

- Inserting (or pasting) a key in the dope sheet of the Modifiers timeline on a track whose parameter holds a field expression now shows an info notice (*This parameter follows an expression: its keys are ignored until the expression is cleared*, key `bbs.ui.film.variables.key_ignored`, 22 languages). The key is still created (D-V21 as settled in VT3f: ignored, not blocked); the notice is in `UIModifiersTimelineView.onModifierDopeKeyInserted`. Compile-verified only; native review of the new translation pending like the rest.

### Follow-up: more trackpads take expressions ✅

- Wired: the **envelope** of every modifier (`envelope`), the **per-limb weight** of the focused bone (`targets/<bone>`) and the **Shake limb phase** of the focused bone. For the two per-bone fields the param id follows the focused bone; with no focused or no ticked bone the id is empty and the field stays a plain number.
- The envelope is read by the runtime through `ModifierParamResolver.resolveFloatHost`, so it follows the expression. The per-bone weight and phase use the same keyed-float layer (`ModifierKeyframeResolver.resolveFloat`); any runtime path that reads their channels directly would still ignore the expression (not checked path by path).
- **Still numeric on purpose:** the **colour-mask transform** (`UITransform` writes three axes at once for uniform scale, paste and reset, which does not fit "rewrite the last number of one text") and the **replay binding rows** (their own editor and write path). Compile-verified only.

### Follow-up: colour-mask transform and replay binding rows take expressions ✅

- **Colour-mask transform:** the 12 pads (position, size, rotation, pivot per axis) take expressions under the ids `position_x` ... `pivot_z`. **Rule for the multi-axis writes:** any number written to a parameter (`UIColorMaskModifierPanel.writeVolume`) first clears the expression of that parameter. With the sizes moving together (Space held, or the uniform drag) the three size pads bypass the expression (`UITrackpad.expressionBypass`), so the edit goes through the normal callback and a number overwrites the variables of the three axes, as asked. A paste or reset of a whole row does the same through the same write.
- **Replay binding rows:** the binding phase, the per-bone phases and the compact channel weight take expressions (`UIModifierReplayBindingRow.wireSinkTrackpad(trackpad, param)`).
- `ModifierTimelineAnimatableSink.writeExpression` does nothing, and marks no undo step, when the text is the one already stored. Compile-verified only; in game: an expression in a mask position axis, then Space + drag on a size pad.

### Follow-up: list of warnings ✅

- **What it lists:** everything the formulas of the host could not read: invalid field expressions and timeline variables that do not exist or that the host cannot see (a local in the clip modifiers, a global with no film). Film host: the clip modifiers' maps, every replay's maps and the camera Math clips; state host: the state's maps. `VariablesHost.collectIssues()` / `clearIssues()`.
- **How it behaves:** the issues are collected while formulas run, so the panel **sweeps every 2 s**: it shows what the last sweep found and clears the host's set; formulas that still fail add their names again as they run, so the list heals by itself when a variable is created or a formula fixed (and shows nothing while nothing evaluates, e.g. a stopped film that is not rendered).
- **UI:** a warning icon appears next to the **+** of the Variables panel only when there is something to list; the tooltip gives the count. Clicking it opens a menu with one line per name (click copies it) and *Clear warnings*. Two keys in the 22 languages (`issues`, `issues_clear`).
- Not covered: the Variables-modifier live view (`Trace.missing()` stays data). Compile-verified only.

### Follow-up: states on the server and the table ✅

- The server-side film player (`ActionPlayer.spawnActor`) now attaches the film globals to the form copy of every actor, as `BaseFilmController` does for the client entities, so `bbs.global.*` also resolves in states that run on actors. Those are the two places a replay form is copied for playback; the live world still has no film (globals read 0). Compile-verified only.
- The phase table of this blueprint did not render as a table because the file had doubled carriage returns (`CR CR LF`) at the end of almost every line; normalized to `CR LF`.

### Fix after testing: key inspector in the film Inspector tab ✅

- The picked key of a variable was edited in a side panel inside the Variables timeline (a VT4 decision to avoid touching the editor-mode controller). It now opens in the film **Inspector** (shared `editArea`) like the Modifiers timeline: `FilmVariablesHost` gives the edit target and the top offset, and `FilmEditorModeController` has a third inspector owner (`VARIABLES`) so only one of replay / modifiers / variables shows its inspector at a time. The panel's own inspector remains only for hosts that give no target. The state editor was already using its shared inspector. Compile-verified only.

### Improvement: one Add variable, change the type from the track ✅

- **Add:** the **+** button adds a **float** variable in one click, and the context menu has a single *Add variable* (the two *Add float / integer* entries and their strings are gone).
- **Change type:** every track has a **type button** (refresh icon) just right of its drag handle. It opens a list of the kinds with the current one checked; picking another converts the track. `VariableTrack.convertTo(kind)`: the keys move to the channel of the new kind **one for one** (tick, interpolation, easing, handles kept), the values are adapted (float to int rounds to the nearest whole number, int to float widens), one undo step, and readers of the tracks see it (revision). `VariableKind.canConvert(from, to)` decides whether the keys keep their meaning; today both kinds are numbers so it is always true. A future kind that is not a number (a color) would answer false and the track would start over with one key `0` at tick 0, as asked.
- **Strings:** `kind_float` / `kind_int` replace `add_float` / `add_int` in the 22 languages (*Float (decimal)*, *Integer (whole number)*; the technical word stays in brackets). `check_variables_formulas` covers the conversion (rounding, ticks, back and forth, save / load). Compile-verified UI; native review pending as before.

### Fixes after testing: track drag and red expressions

- **Track drag:** the target row was computed by arithmetic from the list origin; it is now asked to the dope sheet itself (`getSheet(mouseY)`, the hit test of the context menu), with the first / last row above / below the list, and the row under the mouse is highlighted while dragging, as in the Modifiers timeline. The root cause of "nothing happens" was not found by reading the code (the domain move is checked in both directions): confirm in game.
- **Red expressions:** the unknown-name logic (`VariableReferences.unknown` against `FilmVariablesLookup.has`) checks out in the domain check, including a name that exists in the film. The valid color was the theme accent, which can be a red; it is now a fixed light blue, so red means only *unknown variable*. If a field that evaluates correctly is still red, note its text and whether it is a local, a global or in a clip / state workspace: that points to a host without variables.

### Improvement: groups of variables ✅

- **Context menu of the timeline:** *Add variable group* (asks for a name) and, on the row of a group of the author, *Rename group* and *Remove group* (its tracks go back to the default group). On a track: *Move to group: name* for every other group and *Remove from group*. Dropping a dragged track on a track of another group makes it join that group.
- **Model:** `VariableTrack.group` (name, written only when not empty) and `VariableTracks.groups` (`VariableGroupNames`, so an empty group survives; written only when not empty, cleared on load when absent like the tracks; each owner adds it next to its tracks). `allGroups()` is the sorted union of both; rename and remove are one undo step.
- **Panel:** tracks with no group stay in the timeline's own default group (the *Custom* one); each group of the author is a folded row after it (`VariableGroupHeader`), its fold state kept across rebuilds. The empty-state hint no longer covers the graph when there are only groups.
- **Strings:** 7 keys (`add_group`, `rename_group`, `remove_group`, `group_name_message`, `group_name_taken`, `move_to_group`, `ungroup`) in the 22 languages; native review pending. `check_variables_formulas` covers the model. The UI is compile-verified only.

### Fixes: group menu and dragging between groups ✅

- **Rename group:** besides the context menu, every group of the author now has a **button at the left of its row** (pencil) that opens its menu (*Rename group*, *Remove group*), using the click geometry of the dope sheet itself. The right-click hit test is kept, but the cause of the missing entry was not found by reading the code, so the button is the reliable way in.
- **Drag between groups:** the drag target is now any row (a track or a group). A track dropped on another track takes its place and its group; on a group of the author it joins that group (also an empty one); on the default group of the timeline it leaves its group. The row under the mouse is highlighted, groups included, and the drag handle works with a single track too. Compile-verified only.

### Fix: the default group can be renamed, and every group has a color ✅

- The *Custom* group was not a group of the author but a built-in row of the timeline layout, so it had no menu. The panel now builds that row itself (`VariableGroupHeader` with an empty name = the default group), holding the tracks with no group, so it has the same pencil button and menu as the others: **Rename group** and **Change color** (the default group cannot be removed). Renaming it stores a title (an empty text gives the built-in *Custom* back).
- **Group color:** *Change color* opens the usual color picker for the group row; it is stored with the group (`VariableGroupNames` now keeps a title and a color per group, `-1` = automatic; old data with plain names still loads) and survives renaming the group.
- The default group only shows while it has tracks. `check_variables_formulas` covers colors, the default title, rename keeping the color and save / load. UI compile-verified only.

### Bool tracks (B1: model and data) ✅

- **Reverses D-V4 (and the bool remarks of D-V25) for the track kinds:** the timeline now has `float`, `int` and `bool`. Booleans in rules of the Variables modifier are unchanged.
- `VariableKind.BOOL("bool")`; `VariableTrack.boolKeyframes` (`bool_keyframes`, `KeyframeFactories.BOOLEAN`) is the third channel. As the int one, only the channel of the kind is saved, and `kind` is written for int and bool tracks; a track without `kind` stays a float track and saves as before.
- Conversion between kinds keeps the keys (`canConvert` is always true): a number becomes true from 0.5 up (`VariableTrack.BOOL_THRESHOLD`), a boolean becomes 1 or 0. `sample` gives 1 or 0 for a bool track, so formulas read it as a number.
- `getChannel()` is now `KeyframeChannel<?>`. The change-type menu skips `BOOL` until the UI phase (no label or editor yet).

### Bool tracks (B2: formulas) ✅

- No change was needed in the evaluation: `FilmVariablesResolver` already reads every track through `VariableTrack.sample`, so `bbs.local.x` / `bbs.global.x` of a bool track read 1 or 0 (in steps), usable as a number or as a condition. `has` / `missing` and the catalog (`VariableCatalog.Entry` carries the kind) treat it as any variable.
- Checks: `VariablesTimelineCheck` (`checkBools`: kind, channel, sparse save, round trip, conversion at the 0.5 threshold in all directions, foreign data; the "future kind" case now uses an unknown id instead of `bool`) and `VariablesResolverCheck` (bool track reads 1 / 0) pass, with the formulas, expressions and states checks.
- Next: B3 UI (menu, toggle editor, label), B4 languages.

### Bool tracks (B3: UI) ✅

- The change-type menu lists Boolean (the skip of B1 is gone); `kindLabel` has the `kind_bool` key; the list names a bool track `name (bool)` like `(int)`. A new variable is still a float and gets its type from the button of its track; a bool track made by `create` starts with a `false` key at tick 0.
- The key editor is the existing `UIBooleanKeyframeFactory` (registered for `KeyframeFactories.BOOLEAN`), so no new editor was written; the sheet takes `track.getChannel()`.
- Languages: `kind_bool` is only in `en_us` and `es_es`; the other 20 fall back to English until B4.
- Not checked in game: toggle in the key inspector, adding a key by double click on a bool track, dragging keys, converting float to bool and back.
- Next: B4 languages.

### Bool tracks (B4: languages) ✅

- `bbs.ui.film.variables.kind_bool` is in the 22 languages (the 20 of B3 completed, each translated, not copied). `organize_lang.py --parity` no longer lists it; the JSON files parse.
- Series closed: B1 model, B2 formulas, B3 UI, B4 languages. Still to check in game (see B3).

### Series: variables at the root and ordered groups (2026-11-16)

Signed off by the developer. One phase per request; mark each ✅ when it lands.

- **V1 ✅** No default group: tracks with no group sit at the root of the timeline; a new timeline starts empty; *Add variable* creates inside the group of the row under the mouse, or at the root.
- **V2 ✅** Order of groups and loose tracks interleaved: each group keeps a `slot` (how many loose tracks precede it), stored with the group order of `VariableGroupNames`; sparse, optional, old films load as before.
- **V3 ✅** Full drag: tracks between the root and groups and inside a group; a drop on an empty area sends a track to the end of the root; groups draggable with their own handle. No subgroups.
- **V4 ✅** *Variables* section in the settings, with what removing a group does: delete its variables (default) or move them to the root.

Decisions: the title and color the author gave the old default group (key `""`) are ignored on load, the data stays in the file; groups may stay empty; translations in the 22 languages in the same change.

#### V1 implementation notes ✅

- `VariableTracks.addTrack(name, color, kind, group)` sets the group before the track is added (one undo step); `defaultGroupTitle` / `setDefaultGroupTitle` are gone. `VariableGroupNames` still reads the `""` entry but nothing lists it.
- Panel: `arrange` no longer builds the *Custom* row; root tracks are plain sheets before the groups (their place among groups comes with V2). Every group can be removed. `VariableTrackActions.add` takes the group. No new strings; `track_group.custom` stays (used elsewhere).
- Removing a group still moves its variables to the root until V4.
- Checks: `check_variables_formulas` (create in a group, root writes no key, old default entry ignored) and `check_variables_timeline` pass; `compileClientJava` passes. Not checked in game.

#### V2 implementation notes ✅

- **Model:** `VariableGroupNames.Style` has a third field, `slot` (`slot` key, written only when >= 0; -1 = after all loose tracks). `VariableTracks.rootOrder()` merges the loose tracks (list order) and the groups (sorted by slot, equal slots keep the order of the group map) into `RootItem` rows; `moveGroup(group, rootIndex)` takes the place of the row there and rewrites order and slots (one undo step); `setTrackGroup(track, group)` replaces `track.group.set` in the UI and keeps the groups where they are on screen. `removeTrack`, `moveTrack` and `removeGroup` shift the slots the same way, and `renameGroup` keeps the group's place.
- **Panel:** `arrange` builds the root from `rootOrder()`. The group row has a drag handle: dropped on another group or on a loose track it takes that place; dropped on a row inside a group nothing happens.
- **Limit (V3):** a loose track dropped on a group joins it, so it cannot yet jump over a group while staying loose; V3 adds the drop on empty area and the insertion between rows.
- Checks: `check_variables_formulas` (`checkRootOrder`: default order, moves, rename, removal, join and leave, save and load of slots, no slot) and `check_variables_timeline` pass; compiles. Not checked in game. No new strings.

#### V3 implementation notes ✅

- **Model:** `VariableTracks.moveToRoot(track, rootIndex)` puts a track at a row of the root (one past the last or more = the end); a track of a group leaves it. `moveGroup` and `moveToRoot` share `moveRow` / `applyRoot`, which rewrite the order of the loose tracks in the list and the order and slots of the groups in one undo step, so a loose track can now jump over a group.
- **Panel / chrome:** a track dropped on a loose track takes its place in the root (leaving its group); on a track of a group it takes its place and joins that group (as before); on a group it joins it; on the empty space under the rows (inside the graph area) it goes to the end of the root. A group dropped on the empty space goes to the end. The chrome now reports a drop on no row (`null`); the panel ignores it outside the empty space under the rows.
- Order inside a group is the list order, changed by dropping on a track of the same group. No subgroups.
- Checks: `check_variables_formulas` (`moveToRoot` cases added) and `check_variables_timeline` pass; compiles. Not checked in game. No new strings.

#### V4 implementation notes ✅ (series closed)

- **Setting:** category `variables` in `BBSSettings` with `variablesRemoveGroupDeletesVariables` (`remove_group_deletes_variables`, default on); icon in `UISettingsOverlayPanel`. On: removing a group deletes its variables with it, after a confirmation that shows how many and how many formula references (only when the group has variables). Off: they go to the root, as in V1-V3. The two choices are one boolean.
- **Model:** `VariableTracks.groupTracks(name)` and `removeGroup(name, deleteTracks)` (one undo step; the old `removeGroup(name)` keeps moving the tracks to the root). The domain does not read the setting: `VariableTrackActions.removeGroup` does.
- **Strings:** 4 keys in the 22 languages (`bbs.config.variables.title`, `.remove_group_deletes_variables`, its `-comment`, `bbs.ui.film.variables.remove_group_message` with two `%s`). Placeholders checked in every file; the languages written without a native reviewer (th, ur, fa, he, az, hu, vi) should be read by a speaker.
- Checks: `check_variables_formulas` (delete with the group, leaves the others) passes; compiles. Not checked in game (setting page, confirm, language switch).

### Series: drop lines in the variables timeline (2026-11-17)

Reported: with two empty groups above and a loose track below, the track cannot be put above the first group (it falls inside it), and the same under the last group. The drop only knew the row under the mouse, so a row had one meaning. Signed off by the developer. One phase per request; mark each ✅ when it lands. Variables timeline only for now (a later request may port groups and subgroup drag to the modifiers timeline).

- **D1 ✅** Model and zones, no UI: `VariableTracks.insertTrack(track, container, gap)` / `insertGroup(group, gap)` and the pure `VariableDropZones` (mouse y over the rows → line or "into group").
- **D2 ✅** UI: the zone follows the dragged row, a line is drawn (indented like its container), the group row is outlined for "into", and the drop uses `insertTrack` / `insertGroup`, replacing "drop on a row takes its place".

Decisions: a gap `i` is the line before row `i` of the container as it is now (the number of rows is the end); lines are indented as the container they are in, and the mouse x decides under the last track of an open group (indented = inside the group, not indented = after the group); a closed group offers before, into and after; a track over a group row has three zones (upper quarter before, middle into, lower quarter after the header, or the first place inside when it is open); a group has two halves and never goes inside another one; dropping on a row no longer "takes its place".

#### D1 implementation notes ✅

- **Model:** `insertTrack` writes the new order of a group in the places its tracks already had in the list, or goes through `moveRow` / `applyRoot` (V3) for the root; leaving the root or a group keeps the slots of the groups where they were. Returns `false` when the gap is next to the track (no move). `moveGroup` / `moveToRoot` stay until D2 replaces their callers.
- **Zones:** `VariableDropZones.at(rows, mouseY, indented, draggingGroup)` takes the rows on screen (kind, group, y, height, how many tracks a group has, open) and returns `Zone(group, gap, lineY, depth, highlight)`. Above all rows is the first line; under all rows the end of the root, which is how a track goes under the last group.
- Checks: new `check_variables_drop` (`tools/checks/VariablesDropCheck.java`: the reported cases with two empty groups, the single track in a single group, between groups, in and out of groups, group moves, every zone) plus `check_variables_formulas` and `check_variables_timeline` pass; compiles. No UI yet, so nothing to see in game. No strings.

#### D2 implementation notes ✅ (series closed)

- **Finder:** `VariableDropFinder` (client) reads the rows the dope sheet shows, with the places of its own geometry, and asks `VariableDropZones` for the zone under the mouse. The mouse counts as indented from 28 px right of the timeline's left edge. Outside the timeline there is no zone, so releasing there drops nothing.
- **Chrome:** `IKeyframeTrackHeaderChrome` got a default `onDragMove(UIContext, trackHeight)` (the dope sheet calls it; the modifiers chrome is untouched). `VariableTrackHeaderChrome` keeps the zone while dragging, draws the line (2 px, with a small tab at its start, indented 10 px per level like the rows of a group) or the outline of the group for "into", and on release calls `insertTrack` / `insertGroup` with the zone.
- **Removed:** `moveGroup` and `moveToRoot` (replaced by the insert methods; the checks were moved to them), `rootIndexOf`, `belowRows` and the highlight of the row under the mouse. `moveTrack` stays as the plain reorder of the list.
- **Limit:** the line is drawn in the label column only, not across the graph. Not checked in game (look of the line and the outline, the 28 px indent threshold, long lists with scroll).
- Checks: `check_variables_drop`, `check_variables_formulas` and `check_variables_timeline` pass; compiles. No strings.

#### Fix after testing: the drop line was hardly visible

- Reported: dragging a track before or after a group showed only a small piece of line at the left, as if the indent was ignored. Not reproduced here (no in-game run); the line was drawn by each row inside the label strip while the rows were still being drawn, so rows drawn later could cover it and only the 2 px stub survived.
- Now `IKeyframeTrackHeaderChrome.renderDragOverlay` (default empty) is called by the dope sheet after all rows; `VariableTrackHeaderChrome` draws the line (2 px, in the primary color of the UI) from the indent of its container to the right edge of the timeline, graph included, with a 3 x 8 px tab at its start, and the group outline over the whole row. `renderExtras` no longer draws anything for the drop.
- Not checked in game: if the line still looks wrong, or the 28 px threshold does not match where the mouse naturally goes, say so with what is on screen.

#### Fix after testing: undo / redo of moving rows

- Cause: the undo step saves the data of the value that notified the change. The moves of rows (`insertTrack`, `insertGroup`, `moveTrack`, `removeTrack`) notified the list of tracks, whose data holds the tracks but not the groups (a sibling value, where the order and slots of the groups live), so undo brought back the tracks and left the groups where they were, or recorded nothing for a group-only move.
- Fix: those edits now start and end on the owner of the list (`root()` / `commit()` in `VariableTracks`, as rename / remove group and `setTrackGroup` already did), whose data holds both, and still bump the revision of the list. One undo step each.
- Checks (domain) pass and it compiles, but the undo history is only visible in the film editor: to check in game (move a group, a track out of a group, a track between groups; undo and redo each).

#### Detail: hierarchy lines and folder icon for groups

- The rows inside a group of variables now draw the tree guide line (`hierarchyGuides`), as the modifiers timeline does. Both timelines show a folder icon left of the fold arrow of a group row (`UIKeyframeGroup.icon`; a locked folder of modifiers also shows its padlock, now `UIKeyframeGroup.badge`, one step further left). The name of a group row stops before the icons (`trailingWidth`). Not checked in game.

#### Padlock of groups of variables

- **Model:** `VariableGroupNames.Style.locked` (key `locked`, written only when true; `groupLocked` / `setGroupLocked` in `VariableTracks`). Same rules as the padlock of the modifier folders: a locked group does not move (`insertGroup`), takes no track and gives none back (`insertTrack`, `setTrackGroup`); the tracks inside can still be reordered, the other groups still move around it, and a locked group can still be renamed, coloured and removed (with its variables, as the *Variables* option says).
- **UI:** the group row has a padlock button on hover next to the menu button (`VariableTrackHeaderChrome`: two extra buttons; the selected icon uses the primary colour of the UI), and when locked it shows at the right, left of the folder icon, without hover. A locked group has no drag handle. There is no menu entry for the padlock (as in the film timeline); the menu of a track leaves out *Move to group* targets and *Remove from group* the padlock forbids.
- **Check:** `check_variables_drop` (`checkLocks`) and the other variables checks pass; compiles. Not checked in game.
