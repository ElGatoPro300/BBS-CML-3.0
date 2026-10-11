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
| Film → **Modifiers timeline** | Same stack: **Add modifier** via context menu (categories, like curve-clip tracks), reorder/remove, **key** on replay |
| Animation state (later) | Same dual entry + keys on the state |

Adding from the timeline **writes `Form.ModifierStack`** (single ownership); no film-only parallel stack.

### Example A — Shake on both arms

1. Form Modifiers **or** film timeline → **Add modifier → Shake**.
2. Scope **Limb**, check `left_arm` + `right_arm` (multi-select).
3. Set static amount/speed; no keys → form defaults everywhere.
4. Different amount per arm → two Shake rows.

### Example B — Create + animate from film only

1. Timeline → Add modifier → Shake (form row + empty track).
2. Inspector: scope/limbs; scrub and key `amount`.
3. Playback: `FILM_REPLAY` keys if present, else defaults.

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
| | **4h** | Hybrid timeline UX: keys override form defaults; clear keys ≠ remove slot | — | **Media** | After 4g; no parallel stack |
| **5 Variables** | **5a** ★ | Numeric variable model + film/replay storage | — | **Fuerte** | MVP numeric only |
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
- **Landed:** `IModifierType.getAnimatableParams()` (+ Shake amount/speed); `ModifierKeyframeSheetBuilder` compact package vs `ModifierTrackGroup` + param children; hover chrome via `IKeyframeTrackHeaderChrome` / `ModifierTrackHeaderChrome` (`ALL_DIRECTIONS` + `LIST`/`VERTICAL_ARROW`); drag reorder → `moveModifier` with slot highlight; expanded set persisted in `ValueEditorLayout.expanded_modifier_tracks`.

### 4f — Component mask (Media → Fuerte) ✅

- **DoD:** dynamic component checkboxes for Form and Limb; Shake defaults to translate X/Y/Z; playback respects mask.
- **Spec:** Component selection section (not Math-only).
- **Landed:** `Modifier.componentMask` (`ValueStringKeys`); Shake options = full transform axes; UI short X/Y/Z rows (opt-in via `getComponentMaskOptions`); FORM Shake → root `Form.transform` copy; LIMB → selected bones; empty mask falls back to TX/TY/TZ; future “apply to all bones” under FORM documented in architecture.

### 4g — Limb↔body-part subtree nav (Media) ✅

- **DoD:** no `BODY_PART` scope; [+] on limbs with nested BPs replaces tree with subtree + back; cross-view selection retained; orphan red “not found” rows for missing paths; path ids `limb/…/bp/…`.
- **Out:** full folder-history drill-down (future alternative only).
- **Landed:** `ModifierLimbPaths` (`limb/…`, `limb/…/bp/…` via `part.getId()`); `ModifierTargetFilter.matchesBodyPart` + pose/BP playback; `UIBoneTreeList` [+]/`..` back, orphan chrome; `ModifierLimbTreeFiller` root/subtree fill with merge selection; orphans root-only; locales `not_found`.

### 4h — Hybrid timeline UX realignment (Media)

Align film/state Modifiers timeline with the hybrid ownership model in
[`bbs-3.0-modifiers-and-variables.md`](../architecture/bbs-3.0-modifiers-and-variables.md)
(form owns slots + defaults; replay/state owns sparse keyframes). **No parallel
film-only stack.**

**Problem today**

- Timeline inspector mounts the same `UIModifierPanel` as the form editor and
  mutates form fields (`amount` / `speed`, etc.) when the user edits values.
- Context **Remove** deletes the form slot (and channels), so “remove from
  timeline” also removes the form modifier — opposite of “clear film override,
  keep form Shake.”
- Users expect: form Shake stays; timeline keys override during film; clearing
  timeline overrides restores form defaults in playback.

**DoD**

1. **Animatable params** (`IModifierType.getAnimatableParams()`, e.g. Shake
   `amount` / `speed`) edited from the **film or state** Modifiers inspector
   insert/update a keyframe at the current playhead on
   `replay.modifierKeyframes` / `AnimationState.modifierKeyframes` — they must
   **not** write the form default for that param.
2. **Non-animatable / stack config** (scope, limb targets, component mask,
   `enabled`, `envelope`, add/reorder) still mutate the shared form stack
   (unchanged ownership).
3. Context menu splits actions:
   - **Clear keys** (or equivalent) — delete keyframe channels for that
     `instanceId` in the current context only; form slot remains; empty lane =
     form defaults at playback.
   - **Remove modifier** — existing behavior: remove form slot + cleanup
     channels (film and state maps as today).
4. Film scrub/play: `FILM_REPLAY` + resolver already prefers non-empty channels
   over form defaults; verify Shake visible in film preview with keys and with
   empty lanes (defaults only).
5. Locales for any new menu/inspector strings in all supported languages.

**Keep**

- `FilmModifierPlayback` sync of `replay.form.modifiers` → entity form copy
  before arming playback. Entities are `FormUtils.copy` snapshots; without sync,
  stack/default edits never reach the preview form. Not a parallel stack —
  still single ownership on the replay form.

**Out**

- Parallel “timeline-only” modifier instances.
- Baking defaults into keyframe maps.
- Optional empty-lane “using form default” chrome (polish; can follow 4h).

**Suggested touch points:** `UIModifiersTimelineView` inspector wiring;
  keyframe insert helper at playhead; context menu + `ModifierKeyframeUiCleanup`;
  film/state hosts for tick source; smoke in film preview.

**Potencia:** Media (UI + thin glue; domain resolver already correct).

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
  D4f --> E5a[5a Fuerte ★]
  D4h --> E5a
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
| 4h | Media | 🔳 |
| 5a ★ | Fuerte | 🔳 |
| 5b | Auto | 🔳 |
| 5c ★ | Fuerte | 🔳 |
| 5d | Auto | 🔳 |
| 6a ★ | Muy fuerte | 🔳 |
| 6b | Auto | 🔳 |
| 6c | Media | 🔳 |

Also update Block **J** in [`cml2-to-cml3-port-roadmap.md`](cml2-to-cml3-port-roadmap.md).
