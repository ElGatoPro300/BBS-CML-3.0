# Modifiers & Variables — Implementation Phases

> **Spanish copy (lectura rápida):** [`modifiers-implementation-phases.es.md`](modifiers-implementation-phases.es.md)  
> Keep both files in sync when changing subtasks or power tiers.
>
> **Living plan** for landing Block **J** (prerequisite for Block **B** color-mask modifiers) with **maximum Auto / minimum premium API**, accepting more PRs and wall-clock time.
>
> **Product / behavior:** [`docs/architecture/bbs-3.0-modifiers-and-variables.md`](../architecture/bbs-3.0-modifiers-and-variables.md)  
> **Package / class map (M1–M6):** [`docs/architecture/modifiers-core-blueprint.md`](../architecture/modifiers-core-blueprint.md)  
> **Authoring checklist:** [`docs/architecture/how-to-modifier.md`](../architecture/how-to-modifier.md)  
> **Port roadmap:** [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md) (Block **J**, phase **P1**)

**Rule:** Do not re-litigate ownership, scopes, stack order, or dual add entry points (form **and** timeline). Those are **decided**. Open items stay open until the phase that needs them.

---

## 0. Cost / power policy (Auto-first)

### 0.1 Power tiers

| Potencia | Cursor usage | Cuándo |
|----------|--------------|--------|
| **Auto** (normal / Composer) | **Default** for most subtasks | Wiring, stubs, UIKeys, feature gates, mirror UI, copy patterns, organize imports, DoD checklists, small follow-ups |
| **Media** | Occasional | UI non-trivial but pattern exists; thin glue across 3–5 files; first pass that Auto failed once |
| **Fuerte** | **Few** core slices | New Domain API, Value persistence contracts, evaluate loop, keyframe resolver, first DATA type skeleton |
| **Muy fuerte** | **Rare** | First RENDER/Iris path; parser profile if Media/Fuerte stall; only after lower tiers fail or table says so |

**Target mix (ideal):** ~60–70% Auto · ~15–25% Media · ~10–15% Fuerte · ≤5% Muy fuerte.

### 0.2 Escalation ladder (do not skip)

```text
Auto (try 1) → Auto (try 2, tighter brief) → Media (short) → Fuerte (short) → Muy fuerte (last resort)
```

- After **2 Auto failures** on the same subtask → **Media**, not Fuerte.
- After **1 Media failure** (or Media clearly out of depth) → **Fuerte**.
- **Muy fuerte** only if: (a) table marks it, or (b) Fuerte failed twice on the same core slice.
- Never “stay on Auto for a week” rewriting the same API.

### 0.3 Chat hygiene (mandatory)

1. **One subtask = one PR / one claim** (`port(J): 3d-mirror-tracks`).
2. **Minimal context:** this file’s subtask row + 1 blueprint § + ≤5 files. Never paste the full 1400-line architecture doc.
3. **No redesign** in implementation chats; one clarifying question then stop if blocked.
4. Prefer **many small Auto PRs** over one large Fuerte PR (except Domain 1a).
5. Cold-start each chat; flip status table + roadmap icons when merged.
6. Block **B** (paint/glow/grade) stays **out** until film skeleton (through **3g**) is usable.

### 0.4 Why more Auto is OK

Trade **calendar time** (more PRs, more merges) for **less premium API**. Quality stays high if Fuerte/Muy fuerte only **set contracts** that Auto then fills.

### 0.5 CLI eco (prep → execute) on Media★ / Fuerte★ / Muy fuerte★ rows

When the chat uses **CLI mode** and the subtask is **Media / Fuerte / Muy fuerte**, also activate **CLI eco** (`CLI eco`, `CLI + eco`, `modo CLI eco`, etc.):

1. **Prep (Auto + cheap `agy` Gemini):** clear the path — working `agy` recipe, repo facts, context pack, draft premium prompt. Do **not** re-do the full Fuerte design.
2. **Execute (Media / Fuerte / Muy fuerte):** decide and implement with **minimal** premium Cursor API calls.

Canonical detail: [`docs/architecture/subagent-agy.md`](../architecture/subagent-agy.md) §§5.1–5.2. This does **not** add new rows to the phase table; it is an execution protocol.

When **naming the next** Media/Fuerte/Muy fuerte subtask, the agent should **briefly suggest** activating CLI eco (do not auto-start without the user’s activation phrase).

---

## 1. Mental model (how modifiers are used)

Modifiers are a **non-destructive stack** on the **form** (slots + static defaults). Film animation of those parameters lives on the **replay** as sparse keyframes. One evaluation pass walks the stack **bottom → top**.

**Scopes (v1):** `FORM` | `LIMB` — never replay-root world pose. **`BODY_PART` scope removed**; nested body parts are selected under **Limb** (drill/replace subtree).

**Selection:** one scope per modifier; Limb multi-select via **sticky checkboxes** + path ids (no whitelist/blacklist). Form + limb with different params → **two** stack rows.

**UI surfaces (dual create)**

| Surface | What you do |
|---------|-------------|
| Form editor → **Modifiers** | Add / remove / reorder; edit defaults — works offline |
| Film → **Modifiers timeline** | Mirrors form stack + film contextModifiers; **Add** → context only; **key** on replay |
| Animation state | Same dual list; **Add** → state contextModifiers; keys on the state |

**Ownership (4i):** Form Add → Form.modifiers. Timeline Add → Replay /
AnimationState.contextModifiers only. Timeline shows form then context with
ownership **icons** (morph / film / pose). Eval: form-then-context.

### Example A — Shake on both arms

1. Form Modifiers **or** film timeline → **Add modifier → Shake**.
2. Scope **Limb**, check `left_arm` + `right_arm` (multi-select).
3. Set static amount/speed; no keys → form defaults everywhere.
4. Different amount per arm → two Shake rows.

### Example B — Create + animate from film only

1. Timeline → Add modifier → Shake (film `contextModifiers` row + empty track).
2. Inspector: scope/limbs; scrub and key `amount`.
3. Playback: `FILM_REPLAY` keys if present, else that instance’s defaults.
4. Form Modifiers panel does **not** show this row.

### Example C — Stack order

Bottom Translate (Form) then top Shake (head): translate first, then shake in that context.

### Example D — Not modifiers

World actor motion → replay tracks. Color paint/glow/grade → later Block **B** types on this same stack.

---

## 2. Phase map (Auto-heavy subdivision)

Maps to blueprint **M1–M6** + Variables. Subtasks marked ★ are the **premium cores**; everything else should start on **Auto**.

| Fase | ID | Entrega | ≈ | Potencia **inicial** | Notas |
|------|-----|---------|---|----------------------|--------|
| **1 Domain** | **1a** ★ | `Modifier` / `Stack` / `Context` / `Registry` / `Evaluator` contracts + empty evaluate loop | M1 | **Fuerte** | Una sola base; no diluir |
| | **1b** | `ShakeModifier` + `ShakeModifierType` implementing 1a | M1 | **Auto** → Media | Tras 1a estable |
| | **1c** | Package polish, constants, feature-flag stub constant | M1 | **Auto** | |
| **2 Form** | **2a** | `Form.modifiers` field + serialize empty stack | M2 | **Auto** | |
| | **2b** | Feature gate + `UIKeys` stubs | M2 | **Auto** | |
| | **2c** | `UIModifierStackPanel` list + reorder only | M2 | **Auto** → Media | Pattern from other lists |
| | **2d** | Shared **Add modifier** picker shell (categories) | M2 | **Media** | Camera/curve-clip pattern |
| | **2e** | `UIShakeModifierPanel`: scope + limb tree + defaults | M2 | **Media** → Fuerte | Escalate if rig tree hard |
| | **2f** | Wire picker → stack; save/load smoke | M2 | **Auto** | |
| **3 Film** | **3a** ★ | `ModifierKeyframeMaps` + float/bool hold resolver (domain) | M3 | **Fuerte** | Sin UI |
| | **3b** | `Replay.modifierKeyframes` field wire | M3 | **Auto** | |
| | **3c** | Mount `UIModifiersTimelinePanel` shell in film dock | M4 | **Auto** → Media | Collaborator pattern |
| | **3d** | Mirror tracks from form stack (read-only lanes) | M4 | **Auto** | |
| | **3e** | Timeline context **Add modifier** → form stack + new track | M4 | **Media** | Same picker as 2d |
| | **3f** | Keyframe write/read for Shake `amount` in UI | M4 | **Auto** → Media | |
| | **3g** ★ | Playback hook `FILM_REPLAY` only | M5 | **Fuerte** (try **Media** first if call site obvious) | Short chat |
| | **3h** | In-game DoD checklist / small fixes | M5 | **Auto** | |
| **4 States** | **4a** | `AnimationState.modifierKeyframes` field | M6 | **Auto** | |
| | **4b** | Reuse timeline widgets in state editor (Base/Modifiers) | M6 | **Media** | |
| | **4c** | Smoke: key on state; film ignores state maps | M6 | **Auto** | |
| **4 UX catch-up** | **4d** | Limb multi-check (sticky) + remove blacklist from domain/UI | — | **Media** | After 4c |
| | **4e** | Timeline drag handle + compact/expanded (film **and** state) | — | **Media** | |
| | **4f** | Component mask (Shake default translate XYZ; Form+Limb) | — | **Media** → Fuerte | |
| | **4g** | Limb subtree replace-nav for nested BPs; orphan “not found” rows | — | **Media** | Paths `limb/…/bp/…` |
| | **4h** | Hybrid timeline UX: keys override form defaults; clear keys ≠ remove slot | — | **Media** | After 4g |
| | **4i** ★ | Asymmetric ownership: form mirror + context-only timeline Add | — | **Fuerte** | ✅ Landed |
| | **4j** | Ownership transfer: promote on form-remove + bake→form from film | — | **Media** → Fuerte | ✅ Landed |
| | **4k** | Post-4j hygiene: playback clear, inspector w/o key, state demote, nested arm | — | **Media** | ✅ Landed |
| | **4l** | Sequential compose (Blender-style stack order for DATA) | — | **Media** → Fuerte | **4l-a** ✅; b/c/d pending |
| **5 Variables** | **5a** ★ | Numeric variable model + film/replay storage | — | **Fuerte** | After 4l preferred |
| | **5b** | Variables timeline UI shell + key lanes | — | **Auto** → Media | |
| | **5c** ★ | Modifier Math **parser profile** (`math.*`, `bbs.*`) | — | **Fuerte** (Muy fuerte if stalls) | After 5a |
| | **5d** | Bind parser into one stub formula field | — | **Auto** → Media | |
| **6 Beyond** | **6a** ★ | Outline RENDER type + adapter | post | **Muy fuerte** | Acotar Iris scope |
| | **6b** | Outline UI descriptor + picker row | post | **Auto** → Media | After 6a API |
| | **6c** | Math DATA modifier using 5c | post | **Media** → Fuerte | |
| *(later)* | **B\*** | Paint / glow / grade modifier types | Block B | **Muy fuerte** | Separate plan |

**Skeleton usable in film** = through **3h**.  
**J ready for addons / Block B** ≈ through **3h** + preferably **5a**; Appearance needs **6a**.

---

## 3. Per-subtask briefs

### 1a — Domain contracts ★ (Fuerte)

- **In:** blueprint §§1–7. **Out:** UI, Replay, MC.  
- **DoD:** packages compile; evaluate walks stack; no Minecraft imports in domain.

### 1b — Shake type (Auto)

- **In:** 1a interfaces. **Out:** form UI.  
- **DoD:** Shake registers; evaluate writes delta for amount/speed stub.

### 1c — Polish (Auto)

- **DoD:** imports organized; flag/constant named; no behavior change.

### 2a — Form field (Auto)

- **DoD:** form NBT/JSON round-trip empty `modifiers`.

### 2b — Gate + keys (Auto)

- **DoD:** gate hides panel; config/UI keys resolve in **`en_us` + `es_es`** (team-maintained locales). Other repo locales are optional contributor translations and do not block 2b.

### 2c — Stack list (Auto → Media)

- **DoD:** list shows instances; reorder updates stack order.

### 2d — Picker shell (Media)

- **DoD:** categories + disabled incompatible rows; click adds Shake.

### 2e — Shake panel (Media → Fuerte)

- **DoD:** Limb selection UI + defaults editable; save/load. (Multi-check sticky / no blacklist → **4d**; BP subtree → **4g**.)

### 2f — Wire (Auto)

- **DoD:** end-to-end form add Shake without film.

### 3a — Key maps ★ (Fuerte)

- **DoD:** channels by `instanceId`; empty → defaults; bool hold.

### 3b — Replay wire (Auto)

- **DoD:** field on Replay serializes.

### 3c — Timeline shell (Auto → Media)

- **DoD:** panel mounts in film layout when gate on.

### 3d — Mirror tracks (Auto)

- **DoD:** one track per stack instance; reorder syncs.

### 3e — Timeline Add modifier (Media)

- **DoD:** context menu adds to **form stack** + new empty track (curve-clip style).

### 3f — Key UI (Auto → Media)

- **DoD:** set/read `amount` keys on replay map from UI.

### 3g — Playback ★ (Media first, else Fuerte)

- **DoD:** `runClient` keyed Shake affects limbs; no state blend.

### 3h — Fixes (Auto)

- **DoD:** checklist from blueprint §13; tiny fixes only.
- **Landed:** `ModifierKeyframeMaps.removeChannelsForInstance` uses `instances/<id>/` prefix; form-editor remove (`UIModifierStackPanel`) and timeline remove share `ModifierKeyframeUiCleanup` so orphan replay channels are cleared when the open film replay shares the same `Form` reference.

### 4a — State maps field (Auto)

- **DoD:** `AnimationState.modifierKeyframes` persists via Value I/O (same type/id as Replay).
- **Landed:** field + `add` on `AnimationState` (UI in 4b; playback in 4c).

### 4b — State editor Base/Modifiers UI (Media)

- **DoD:** icon category bar (film replay style) switches Base vs Modifiers; keys write `AnimationState.modifierKeyframes`; shared `UIModifiersTimelineView` used by film + state.
- **Landed:** extraction (`ModifierTimelineHost` / `UIModifiersTimelineView` / sheet builder); `UIAnimationStateCategoryBar` in `UIAnimationStateEditor` (covers form + model-block via `UIFormPalette`); cleanup clears state maps too; viewport apply deferred to **4c**. Locales: `en_us` + `es_es` for new category keys.

### 4c — Smoke (Auto)

- **DoD:** key on state; film ignores state maps; state-editor / in-world state preview apply.
- **Landed:** shared domain `ModifierPosePlayback` (context + maps); `FilmModifierPlayback` = `FILM_REPLAY` + replay maps only; `UIFormEditor` preview + `StatePlayer.assignValues` use `ANIMATION_STATE` + `state.modifierKeyframes`.
- **Follow-up (landed UX):** compact modifier tracks titled by type (not `· Amount`); picking a key mounts the same `UIModifierPanel` as the form editor.
- **Shake visual fix:** apply on model render pose *copy* with limbs ensured (`ModelFormRenderer`); `Form.modifierPlayback` arms film/state/form-default context (empty stored `pose.transforms` was a silent no-op).

### 4d — Limb multi-select + drop blacklist (Media) ✅

- **DoD:** sticky left checkboxes; multi-select limbs; remove blacklist/whitelist mode from domain + UI; `selectedIds` is the only filter list.
- **Spec:** `bbs-3.0-modifiers-and-variables.md` (rig mini-tree / target filter).
- **Landed:** deleted `ModifierFilterMode`; `ModifierTargetFilter` is scope + `targets` only (legacy `mode=blacklist` clears targets; `body_part` → `LIMB`); scope cycle FORM↔LIMB; `UIBoneTreeList.checks()` sticky checkbox column + plain-click toggle; whitelist toggle removed from `UIModifierPanel`.

### 4e — Track drag + compact/expanded (Media) ✅

- **DoD:** hover drag handle + compact/expanded icon on modifiers timeline; works in **film and state** editors; compact = one package track, expanded = nested param tracks.
- **Spec:** track header controls section in the architecture doc.
- **Landed:** `IModifierType.getAnimatableParams()` (+ Shake amount/speed); `ModifierKeyframeSheetBuilder` compact package vs `ModifierTrackGroup` + param children; hover chrome via `IKeyframeTrackHeaderChrome` / `ModifierTrackHeaderChrome` (`ALL_DIRECTIONS` + `LIST`/`VERTICAL_ARROW`); drag reorder → `moveModifier` with slot highlight; **dual banks** (`instances/<id>/{compact|expanded}/…`) with active bank in maps `__active_banks` (layout `expanded_modifier_tracks` = UI mirror); expand toggle **S2** one-shot seed via `ModifierKeyframeBankSeeder`.

### 4f — Component mask (Media → Fuerte) ✅

- **DoD:** dynamic component checkboxes for Form and Limb; Shake defaults to translate X/Y/Z; playback respects mask.
- **Spec:** Component selection section (not Math-only).
- **Landed:** `Modifier.componentMask` (`ValueStringKeys`); Shake options = full transform axes; UI short X/Y/Z rows (opt-in via `getComponentMaskOptions`); FORM Shake → root `Form.transform` copy; LIMB → selected bones; empty mask falls back to TX/TY/TZ; future “apply to all bones” under FORM documented in architecture.

### 4g — Limb↔body-part subtree nav (Media) ✅

- **DoD:** no `BODY_PART` scope; [+] on limbs with nested BPs replaces tree with subtree + back; cross-view selection retained; orphan red “not found” rows for missing paths; path ids `limb/…/bp/…`.
- **Out:** full folder-history drill-down (future alternative only).
- **Landed:** `ModifierLimbPaths` (`limb/…`, `limb/…/bp/…` via `part.getId()`); `ModifierTargetFilter.matchesBodyPart` + pose/BP playback; `UIBoneTreeList` [+]/`..` back, orphan chrome; `ModifierLimbTreeFiller` root/subtree fill with merge selection; orphans root-only; locales `not_found`.

### 4h — Hybrid timeline UX realignment (Media) ✅

Align film/state Modifiers timeline with the hybrid ownership model in
[`bbs-3.0-modifiers-and-variables.md`](../architecture/bbs-3.0-modifiers-and-variables.md)
(form owns slots + defaults; replay/state owns sparse keyframes). **No parallel
film-only stack.**

**DoD**

1. **Animatable params** edited from film/state Modifiers inspector insert/update
   a keyframe at the playhead — must **not** write the form default.
2. **Non-animatable / stack config** still mutate the shared form stack.
3. Context menu: **Clear keys** (this context’s maps only) ≠ **Remove modifier**
   (form slot + channel cleanup).
4. Film scrub/play uses `FILM_REPLAY` + resolver priority; entity copy still
   synced via `FilmModifierPlayback`.
5. Locales for new strings.

**Landed:** `ModifierAnimatableSink` / `ModifierTimelineAnimatableSink`; timeline
inspector sets sink so Shake `amount`/`speed` key at playhead; form editor sink
null (defaults); host `getKeyframeContext()` (film / animation state); context
**Clear keys** + existing Remove; `clear_keys` locales; `FilmModifierPlayback`
sync kept.

### 4i — Asymmetric ownership redesign ★ (Fuerte) — ✅ landed

Product goal (user): **Form → timeline** mirrors form slots; **Timeline Add** must
**not** create slots on the form. Film/state-only modifiers live only in that
context. Keys still override defaults when present (4h).

This **replaces** the “timeline Add grows `Form.modifiers`” rule from the hybrid
doc. Architecture product text should be updated to match (follow-up OK).

#### Phase 0 — Impact

| Question | Answer |
|----------|--------|
| Subsystem | Modifiers domain + film/state timeline UI + playback |
| Files (est.) | `Replay`, `AnimationState`, `ModifierPosePlayback` / film arming, `UIModifiersTimelineView` (+ track model), stack panel, plans/architecture docs — **>5 files** → significant |
| Existing | Reuse `ModifierStack`, `ModifierKeyframeMaps`, 4h sink/Clear keys; do **not** invent a third key store |
| Blast radius | Film preview, state editor Modifiers, form editor list, save/load of films/states |
| Domain vs Adapter | New stacks on Replay/AnimationState = **Domain**; timeline concat/badges = **Adapter** |

#### Proposed approach

```text
Form.modifiers              → slots + static defaults (form editor Add/Remove/Reorder)
Replay.contextModifiers     → film-only ModifierStack (timeline Add in film)
AnimationState.contextModifiers → state-only ModifierStack (timeline Add in state)
Replay/State.modifierKeyframes  → sparse keys by instanceId (unchanged maps)
```

Timeline UI builds a **read model**: `form.modifiers` then `contextModifiers`
(ownership badge Form / Film / State). Visual order within each group = stack
order. **Default evaluate order:** form stack bottom→top, then context stack
bottom→top (no auto-interleave in v1).

```mermaid
flowchart LR
  formStack[Form.modifiers] --> timelineUI[Modifiers timeline UI]
  ctxStack[Replay/State.contextModifiers] --> timelineUI
  formStack --> eval[Playback evaluate]
  ctxStack --> eval
  keys[modifierKeyframes] --> eval
```

#### Public API / contracts (draft)

- `Replay.contextModifiers` / `AnimationState.contextModifiers`: `ModifierStack`
  (empty when missing in old saves).
- `instanceId` unique across form + context stacks (regen on collision at Add).
- Timeline host: `getContextModifierStack()`, `getFormModifierStack()`, ownership
  for selected track.
- Playback: apply form stack then context stack; resolver still
  empty-channel → that instance’s own defaults (context instances have their
  own `amount`/`speed` fields — not form defaults).
- `FilmModifierPlayback`: sync **both** stacks onto the entity form copy for
  render (or evaluate from source stacks without requiring film-only rows on
  the entity form — prefer evaluate-from-source to avoid writing context slots
  into the copied form asset graph). **Open:** sync vs evaluate-from-source.

#### UX rules (v1)

| Action | Behavior |
|--------|----------|
| Form Add | `Form.modifiers` only; appears on all film/state timelines as Form-owned |
| Timeline Add | Active **context** stack only; never `Form.modifiers` |
| Clear keys | Context maps only; slot stays |
| Remove Form-owned | Blocked if any non-empty keys exist (landed); else remove form slot |
| Remove Film/State-owned | Clear-keys gate for **that** context; then remove context slot |
| Reorder | Concat visual drag (form↔film); cross-boundary drop transfers ownership (4l-b); list stays form-then-context |
| Inspector | Form-owned non-animatable → form fields; context-owned non-animatable → context instance fields; animatable → keys (4h) |

#### Risks

- `instanceId` collision across stacks if Add does not check both.
- Old films: missing `contextModifiers` → empty (must not NPE).
- Evaluate order vs visual concat if users expect one interleaved list.
- Entity `FormUtils.copy` sync: writing context slots onto entity form can leak
  into wrong persistence if not careful — prefer evaluate-from-source.
- State `contextModifiers` persistence path must match state save.

#### Relationship to BBS CML 2.2

Functional reference only for “modifiers can be film-local”; **no** monolith
copy. 3.0 keeps Domain stacks + sparse maps.

#### Out of 4i v1

- Project-level shared context modifiers across replays.
- Explicit `mergedOrder` interleave list (defer).
- Migrating existing timeline-created form slots back to context (optional
  one-shot tool later).

#### Implementation slices (after sign-off)

1. Domain: `contextModifiers` on Replay + AnimationState + serialize empty-safe.
2. Playback: form-then-context evaluate; film arming without polluting form asset.
3. UI: timeline read model + Add/Remove/Reorder ownership; badges + locales.
4. Smoke: form Shake mirrors; timeline-only Shake absent from form panel; keys;
   Clear keys / Remove gates.

**Potencia:** Fuerte (ownership + playback). CLI design digest used for critique.

#### Decisions (developer sign-off)

1. **Evaluate order:** form-then-context (no `mergedOrder` in v1). ✅
2. **Entity render path:** **evaluate-from-source** (do not sync context slots
   onto the entity `FormUtils.copy`). ✅
3. **State `contextModifiers`:** **persist** with the animation state. ✅
4. **Migration:** leave any pre-4i timeline-created slots as **form-owned**; no
   migration tool (test worlds disposable). ✅
5. **Badge chrome:** distinctive **icon** on timeline rows (Form vs Film/State). ✅

**Landed:** `Replay`/`AnimationState.contextModifiers`; form-then-context
evaluate-from-source; timeline concat + Add→context + ownership icons
(`MORPH` / `FILM` / `POSE`); reorder within owning stack; Remove/Clear-keys
gates; `UIFormEditor` / `StatePlayer` / `FilmModifierPlayback` arm context stack.

### 4j — Ownership transfer (promote + bake→form) — ✅ landed

Completes the asymmetric loop after **4i**: users can move instances between
**form** and **context** without orphaning keys or forcing a hard block.

#### Phase 0 — Impact

| Question | Answer |
|----------|--------|
| Subsystem | Modifiers ownership UX + stack transfer helpers |
| Files (est.) | Form stack remove, film timeline context menu, playhead bake util, plans/architecture — ~4–7 files |
| Existing | Reuse `ModifierKeyframeUiCleanup.hasKeys*`, maps by `instanceId`, 4i dual stacks |
| Blast radius | Form Remove, film Modifiers timeline, any open replays/states sharing the form |
| Domain vs Adapter | Clone/move/`instanceId` = Domain-leaning processor; film scan + menu + playhead = Adapter/UI |

#### Product rules (signed off)

**A — Promote on form Remove (when keys exist)**

Replaces the hard **KEEP_KEYS block** when the instance still has non-empty
channels somewhere.

1. Find every **Replay** / **AnimationState** whose `modifierKeyframes` have
   non-empty channels for this `instanceId` (**option B** — all keyed contexts).
2. For each such context: ensure `contextModifiers` holds a **clone** of the
   modifier with the **same `instanceId`** (one Java object cannot parent under
   two stacks; same id keeps maps valid).
3. Remove the instance from `Form.modifiers`.
4. Timeline tracks that were Form-owned become **context-owned** (FILM / POSE
   icon) wherever that context is open; keys unchanged.

If **no** context has keys → remove form slot + channel cleanup as today (4h).

**B — “Add to form base” (film timeline only, v1)**

Context menu on a **context-owned** film track (not animation-state menu yet):

1. Sample animatable params at the **playhead** (same resolver priority as
   playback: keys if present, else instance fields).
2. Write those values onto the instance’s static fields (bake).
3. **Move** ownership: remove from `Replay.contextModifiers`, add to
   `Form.modifiers` (**same `instanceId`** — not a second copy).
4. Track **stays** on the timeline; icon FILM → MORPH. Replay keys still
   override form defaults (4h).
5. Form insert index: among form-owned neighbors in the visual concat (v1
   concat is form-then-context → demote usually **appends** to the form stack).

Not a duplicate evaluate path: never leave the same logical instance in both
stacks at once.

#### Public API / helpers (draft)

- `ModifierOwnershipTransfer.promoteFormToKeyedContexts(form, modifier, …contexts)`  
- `ModifierOwnershipTransfer.demoteContextToForm(form, replay, modifier, baked…)`  
- Playhead bake: thin client helper over existing keyframe resolver + tick  
- Locales: promote notify (optional), menu **Add to form base** (+ tooltips)

#### Risks

- Cloning into N contexts: must not double-add if already present in that
  context stack.
- Open editors must resync fingerprint after transfer.
- Suspected pre-4j bug (form Remove with keys still dropping the track) may be
  fixed by promote; re-test after land, then fix detection if still broken.
- Bake must not write into keyframe channels — only instance `Value` defaults.

#### Out of 4j v1

- Animation-state timeline “Add to form base”.
- Cross-replay demote when multiple films open (film menu uses **active** replay).
- Explicit `mergedOrder` interleave.

#### Decisions (developer sign-off)

1. **Promote fan-out:** all keyed contexts (replays **and** states) — **B**. ✅  
2. **Same `instanceId`** on promote clones / demote move. ✅  
3. **Demote = move + playhead bake**, track remains, form icon; keys keep
   priority. ✅  
4. **Menu only on film** context-owned tracks for now. ✅  
5. Treat old “delete drops track despite keys” as bug; prefer implement 4j
   first, then re-check. ✅  

**Potencia:** Media → Fuerte (short). CLI optional if bake/resolver wiring stalls.

**DoD**

1. Form Remove with keys → instance appears under each keyed context stack;
   form panel no longer lists it; icon FILM/POSE on those timelines.  
2. Form Remove without keys → gone everywhere (unchanged).  
3. Film menu “Add to form base” on context track → form panel shows it; track
   icon MORPH; playhead values match baked defaults when channels empty.  
4. Keys still override after demote; Clear keys / Remove gates unchanged.  
5. Locales for new menu string(s) in all supported languages.

**Landed:** `ModifierOwnershipTransfer` (domain promote/demote/bake);
`ModifierOwnershipUi` (keyed context collect + form removeOrPromote);
form Remove → promote fan-out B + notify; film context menu
**Add to form base** (bake playhead, move to form); locales
`add_to_form_base` / `promoted_to_context`.

### 4k — Post-4j hygiene ★ (Media) — ✅ landed

Closes gaps found in the 4j CLI audit and follow-up UX passes. Does **not**
reopen ownership rules (4i/4j). Prefer one PR with four small slices.

#### Phase 0 — Impact

| Question | Answer |
|----------|--------|
| Subsystem | Film/state modifier playback arming + timeline inspector + demote parity |
| Files (est.) | `BaseFilmController` / `FilmModifierPlayback`, `ModifierPlaybackFrame` call sites, `UIModifiersTimelineView` (+ maybe keyframe editor hook), state host, `FormRenderer` body-part path — ~5–8 files |
| Existing | Reuse `FilmModifierPlayback.apply`, `ModifierOwnershipTransfer.demoteContextToForm`, `createModifierInspector`, `shouldApply` |
| Blast radius | Film scrub/play when switching replays; state timeline; nested body-part forms; inspector with empty maps |
| Domain vs Adapter | Clear/arm = Adapter (client film controller); demote API already Domain; inspector wiring = Adapter |

#### Work items

```text
4k-a  Playback frame lifecycle (clear)
4k-b  Timeline inspector without a picked keyframe
4k-c  Demote “Add to form base” on animation-state timeline
4k-d  Arm nested BodyPart forms for film playback
```

##### 4k-a — `modifierPlayback.clear()` lifecycle — ✅ landed

**Landed:** `FilmModifierPlayback.clearTree(Form)` clears root + nested body-part
forms. `BaseFilmController.startRenderFrame` clear-all-then-rearm: pass 1 clears
every tracked entity form and matching actor/morph form; pass 2 applies only when
`canUpdate(..., PROPERTIES)`.

**DoD:** Pause or skip an inactive replay → no leftover FILM_REPLAY evaluate on
that entity; switching replays does not briefly apply the previous context stack.

**Out:** Full undo coupling for promote (already mitigated by instanceId skip in
`ModifierPosePlayback`). Nested **arm** (apply) remains 4k-d.

##### 4k-b — Inspector without keyframe — ✅ landed (factored); B1 label entry reverted

**Landed:** `createModifierInspectorForInstance` + `UIKeyframeEditor.showEditPanel`
(factor for opening without a `Keyframe`). **B1 label-click entry reverted**
(2026-10-11): label clicks must not toggle compact/expanded nor open inspector;
mode switch stays on the expand/list chrome icon only. Chrome drag/expand hit
boxes realigned (expand at +0 when no drag handle).

**Follow-up:** restore inspector-without-key via **B2** context-menu Edit if
needed (DoD still wants zero-key edit path).

##### 4k-c — State timeline demote — ✅ landed

**Landed:** menu “Add to form base” when ownership is CONTEXT and keyframe
context is `FILM_REPLAY` **or** `ANIMATION_STATE`. Reuses
`demoteContextToForm` + locale; icon POSE→MORPH after demote.

**DoD:** State-only Shake → menu demote → appears in form Modifiers; track icon
MORPH; state keys still override.

##### 4k-d — Nested BodyPart form arming — ✅ landed

**Landed:** `FilmModifierPlayback.apply` walks nested `BodyPart.getForm()` trees:
syncs each nested `Form.modifiers` from the parallel source part (id / index
string lookup), arms shared `modifierKeyframes` + `contextModifiers` + tick.
Call sites unchanged (`BaseFilmController` still calls `apply`). Clear already
recursive via 4k-a `clearTree`.

**DoD:** Nested BP form with form- or context-owned Shake + film keys moves
during film scrub; clearing root also clears nested frames.

**Residual risk (CLI digest):** Form-scoped context Shake can compound on nested
roots (parent matrix already shaken). Accepted for v1 per sign-off (shared
context stack); revisit if amplitude doubles in smoke.

#### Decisions (developer sign-off)

1. **4k-b inspector entry:** **B1** (click track/label). ✅
2. **4k-d nested context stack:** shared replay maps + `contextModifiers`. ✅
3. **4k-a clear timing:** clear-all-then-rearm each properties frame. ✅

#### Potencia / workflow

**Media** (wiring + one UX decision). CLI eco optional if nested arming
surprises. Slice order: **4k-a → 4k-d → 4k-b → 4k-c** (playback safety first).

#### DoD (phase)

1. No stale playback after pause/skip/replay switch (4k-a).  
2. Configure context modifier with zero keys via timeline (4k-b).  
3. State demote works like film (4k-c).  
4. Nested BP form modifiers animate under film (4k-d).  
5. No new KEEP_KEYS regressions; organize imports; smoke with shaders optional
   (no render pass change expected beyond arming).

### 4l — Sequential composition ★ (Media → Fuerte) — ✅ landed (4l-a–d)

Blender-style stack: each DATA modifier composes onto the **running**
transform/pose (local-frame). Sign-off: local compose + quat mul + scale mul;
Option **B** target; form-then-context; UI unchanged; tooltip yes.

Detail: `docs/architecture/modifiers-sequential-composition-blueprint.md`

```text
4l-a  Domain compose helper + Shake apply path — ✅ landed
4l-b  Limb path + cross form↔film timeline reorder — ✅ landed
4l-c  Docs (product stacking wording) — ✅ landed
4l-d  StructuralWalk (Option B) — ✅ landed
```

#### Decisions (sign-off)

1. Compose local-frame + quat mul + scale multiply. ✅
2. Form/Limb **B** as StructuralWalk (not Form→bone fold). ✅
3. form-then-context. ✅
4. UI index 0 top = first. ✅
5. Before 5a. ✅
6. Tooltip / `reorder_hint`. ✅

**4l-a landed:** `ModifierTransformCompose` + `ModifierTransformShakeApply` sequential
compose (Form and Limb call sites). Residual: pure translate⊕translate may still
look similar; smoke with rotate-masked pair.

**4l-b landed:** Limb/body-part Shake walks share `ModifierTransformShakeApply`
(sequential compose). Timeline concat drag + context Move Up/Down call
`ModifierTrackListModel.moveVisual`; dropping across the form/context boundary
transfers ownership (keyframes kept by `instanceId`); display remains
form-then-context (no interleaved persistence). `reorder_hint` mentions
form↔film ownership transfer.

**4l-c landed:** Product + core docs distinguish sequential transform compose
from additive numeric `deltaBuffer`; overlay § and Shake/Scale notes updated;
timeline cross-ownership drag documented.

**4l-d landed:** `ModifierPosePlayback.applyOrdered` — one form-then-context
walk dispatches by `ModifierScope` to non-null targets. Facades
`applyToPose` / `applyToFormTransform` / `applyToBodyPartTransform` unchanged
for renderers. Scopes remain FORM | LIMB (body parts under LIMB; legacy
`body_part` → LIMB). No FoldCrossScope. Base for future Array/RENDER pre-pass.

**4l follow-up — stack-index Shake phase:** procedural phase is
`f(concatStackIndex)` (not `instanceId`). Timeline drag and form-editor
reorder both change translate-only Shake mixes; compose T⊕T still commutes
(no fake non-commutativity inside `composeLocal`).

**DoD (phase):** rotate-masked Shake pair differs when reordered; StructuralWalk
landed; translate-only reorder changes look via stack-index phase.

### 5a — Variables storage ★ (Fuerte)

- **DoD:** `bbs.global` / `bbs.local` numeric tracks persist.

### 5b — Variables UI (Auto → Media)

- **DoD:** create/key visible in panel.

### 5c — Parser ★ (Fuerte)

- **DoD:** Modifier Math profile resolves `math.*` + `bbs.*`; camera profile separate.

### 5d — Bind stub (Auto → Media)

- **DoD:** one field evaluates expression via 5c.

### 6a — Outline ★ (Muy fuerte)

- **DoD:** silhouette; shaders on/off smoke; stack order documented.

### 6b — Outline UI (Auto → Media)

- **DoD:** picker + panel for Outline params.

### 6c — Math modifier (Media → Fuerte)

- **DoD:** formula drives a component; uses 5c.

---

## 4. Suggested Cursor workflow

```text
# Default
Chat: Auto · "port(J): 3d only. Read modifiers-implementation-phases.md §3d
      + blueprint track-binding. Touch only listed files."

# After 2 Auto fails
Chat: Media · same brief + "previous failure: <one paragraph>"

# Core only
Chat: Fuerte · "port(J): 1a only. …"
```

**Do not** start 2e/3e/5c/6a on Auto hoping it invents the architecture — use the marked ★ tier.

Never paste full `bbs-3.0-modifiers-and-variables.md`; cite section anchors.

---

## 5. Dependency diagram

```mermaid
flowchart TB
  subgraph domain [1 Domain]
    A1a[1a Fuerte ★]
    A1b[1b Auto]
    A1c[1c Auto]
    A1a --> A1b --> A1c
  end

  subgraph form [2 Form]
    B2a[2a Auto]
    B2b[2b Auto]
    B2c[2c Auto/Media]
    B2d[2d Media]
    B2e[2e Media]
    B2f[2f Auto]
    B2a --> B2c --> B2d --> B2e --> B2f
    B2b --> B2c
  end

  subgraph film [3 Film]
    C3a[3a Fuerte ★]
    C3b[3b Auto]
    C3c[3c Auto/Media]
    C3d[3d Auto]
    C3e[3e Media]
    C3f[3f Auto/Media]
    C3g[3g Media/Fuerte ★]
    C3h[3h Auto]
    C3a --> C3b --> C3d
    C3c --> C3d --> C3e --> C3f --> C3g --> C3h
  end

  A1c --> B2a
  A1c --> C3a
  B2f --> C3e
  C3h --> D4a[4a–4c States]
  D4a --> D4d[4d Media]
  D4d --> D4e[4e Media]
  D4e --> D4f[4f Media/Fuerte]
  D4d --> D4g[4g Media]
  D4g --> D4h[4h Media]
  D4h --> D4i[4i Fuerte ★]
  D4i --> D4j[4j Media/Fuerte]
  D4j --> D4k[4k Media]
  D4k --> D4l[4l Media]
  D4f --> E5a[5a Fuerte ★]
  D4l --> E5a
  E5a --> E5c[5c Fuerte ★]
  D4a --> F6a[6a Muy fuerte ★]
```

Parallel after **1a**: **2\*** and **3a** can proceed on different people/chats; **3e** needs **2d** picker + **3d** mirror.

---

## 6. Out of scope

- ShapeForm / ScreenNodeClip.  
- Full modifier catalog.  
- Color-masks ownership rewrite (Block **B** claim time).  
- Custom shaders modifier (research).

---

## 7. Status tracking

| ID | Potencia inicial | Status |
|----|------------------|--------|
| 1a ★ | Fuerte | ✅ |
| 1b | Auto | ✅ |
| 1c | Auto | ✅ |
| 2a | Auto | ✅ |
| 2b | Auto | ✅ |
| 2c | Auto | ✅ |
| 2d | Media | ✅ |
| 2e | Media | ✅ |
| 2f | Auto | ✅ |
| 3a ★ | Fuerte | ✅ |
| 3b | Auto | ✅ |
| 3c | Auto | ✅ |
| 3d | Auto | ✅ |
| 3e | Media | ✅ |
| 3f | Auto | ✅ |
| 3g ★ | Media→Fuerte | ✅ |
| 3h | Auto | ✅ |
| 4a | Auto | ✅ |
| 4b | Media | ✅ |
| 4c | Auto | ✅ |
| 4d | Media | ✅ |
| 4e | Media | ✅ |
| 4f | Media→Fuerte | ✅ |
| 4g | Media | ✅ |
| 4h | Media | ✅ |
| 4i ★ | Fuerte | ✅ |
| 4j | Media→Fuerte | ✅ |
| 4k | Media | ✅ |
| 4l | Media → Fuerte | 4l-a ✅; b/c/d 🔳 |
| 5a ★ | Fuerte | 🔳 |
| 5b | Auto | 🔳 |
| 5c ★ | Fuerte | 🔳 |
| 5d | Auto | 🔳 |
| 6a ★ | Muy fuerte | 🔳 |
| 6b | Auto | 🔳 |
| 6c | Media | 🔳 |

Also update Block **J** in [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md).
