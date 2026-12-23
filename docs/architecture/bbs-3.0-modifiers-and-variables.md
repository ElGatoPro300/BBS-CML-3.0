# BBS 3.0 — Modifiers and Variables Timelines

> **Superseded in part (2026-10-21):** the generic hook described below (`Modifier#evaluate(ModifierContext)`, `RenderModifierState`, `ModifierPipelineCategory`) was never wired and has been removed. Modifiers take part through **capabilities**: see [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) and [how-to-modifier.md](how-to-modifier.md).

This document defines the design for two BBS 3.0 timeline systems to be
implemented in this greenfield repository:

* **Modifiers timeline**: a hybrid system where Forms own modifier slots and
  static defaults, while each Replay owns the keyframe animation of those
  modifiers for film playback.
* **Variables timeline**: named tracks (film-global and replay-local) that can
  drive formulas and modifier parameters from one central place.

The goal is to preserve the behavior of the existing camera, action, and replay
timelines while adding a non-destructive overlay layer for procedural and
centralized animation control.

## Design Goals

* Existing timelines stay unchanged. Camera clips, action clips, and replay
  keyframes remain the base animation data.
* Modifiers never rewrite base keyframes during normal playback. They act as a
  non-destructive runtime overlay (similar in spirit to pose overlay tracks).
  Transform DATA composes sequentially onto a running transform/pose; numeric
  channels may still accumulate additively unless a type documents otherwise.
* Forms can define modifier slots and static default values outside the film
  editor (form editor subsection).
* Modifier keyframes for **film** live on the **replay**; modifier keyframes for
  **animation states** live on each state (model block / form editor), not on
  the film path (see **Film vs animation state — decided**).
* Variables can be either replay-local or film-global.
* Math formulas should be powerful enough to reproduce Blockbench-style limb
  formulas when used in form/limb modifiers.
* The system should be generic enough to target Form / Limb / BodyPart values,
  while each modifier type can restrict which targets and components it supports.
* The modifier system should follow a Registry + Descriptor API pattern (Domain
  + Client layers) to support addon extensibility, parallel to Forms and Clips.
* This document should remain extensible as new modifier ideas are discovered.

## High-Level Evaluation Model

The proposed runtime evaluation order is:

1. Evaluate the existing base timeline data (including form property keyframes).
2. Evaluate global and local variable tracks when in a **film** context.
3. Resolve each form's modifier stack: form defaults + **context keyframes**
   (replay in films; animation state only outside the film evaluation path).
4. Evaluate modifiers top-to-bottom as a sequential overlay (form stack, then
   context stack): each DATA step updates running pipeline state for the steps below it.
5. Send the final runtime state to forms, actors, renderers, and export.

```mermaid
flowchart LR
    baseTimelines["Base Timelines"] --> baseState["Base Runtime State"]
    variableTracks["Variable Tracks"] --> variableScope["Variable Scope"]
    formDefaults["Form Modifier Defaults"] --> modifierStack["Resolved Modifier Stack"]
    replayKeys["Replay Modifier Keyframes"] --> modifierStack
    baseState --> modifierStack
    variableScope --> modifierStack
    modifierStack --> finalState["Final Runtime State"]
    finalState --> renderers["Renderers / Export"]
```

Modifiers should not mutate the stored keyframes from the existing timelines.
They should only affect the final evaluated value for the current tick/frame.

---

## Modifier Ownership Model (Asymmetric + hybrid keys)

> **4i landed:** Timeline **Add** writes `Replay.contextModifiers` /
> `AnimationState.contextModifiers` only; form editor owns `Form.modifiers`.
> Timeline UI concatenates form then context (ownership icons). Evaluate:
> form-then-context unless a context modifier is anchored between form modifiers
> (`runs_before` / `runs_after`, see the anchors blueprint); keys still override that instance’s defaults (4h).
>
> **4j landed:** ownership **transfer** — promote form→keyed contexts on form
> Remove when keys exist; film menu bake playhead + demote context→form.
> Plan: [`modifiers-implementation-phases.md`](../plans/modifiers-implementation-phases.md)
> §4j / [`.es.md`](../plans/modifiers-implementation-phases.es.md) §4j.

### Form owns slots and static defaults

Each `Form` contains a `ModifierStack`: an ordered list of modifier instances
with static parameter values (defaults). This is editable from a dedicated
**Modifiers** subsection in the form editor, with or without a film open.

These defaults behave like other form properties: they travel with the form
asset and can be configured offline. Form-owned rows **mirror** onto film/state
Modifiers timelines (MORPH icon).

### Replay owns film-only slots + modifier keyframes

Each **replay** may hold `contextModifiers` (timeline Add / promoted instances)
and sparse `modifierKeyframes`. The film Modifiers timeline shows form slots
plus this context stack (FILM icon on context rows). Keys live on the replay
and override the owning instance’s defaults when channels are non-empty.

### Animation state owns state modifier keyframes (planned)

**Animation states** (per-form timelines in the **animation state editor** —
standalone forms and **model blocks**) already animate `FormProperties` over a
state duration (`AnimationState.properties` in 2.2). The same hybrid pattern
extends to modifiers:

* The **form** still owns modifier **slots** and **static defaults**.
* Each **`AnimationState`** owns modifier **keyframes** for that state only
  (parallel to replay-owned modifier keys in films).

At playback **outside the film path** (model block, state editor preview, morph
state player in-world), when a state is active: base form → state property
keyframes → modifier stack (form defaults + **that state's** modifier keys).
**Film** playback uses replay modifier keys only (option B); see
**Film vs animation state — decided** below.

```mermaid
flowchart TD
    subgraph Form["Form (slots + defaults)"]
        MS["ModifierStack"]
        M1["ShakeModifier defaults"]
        M2["OutlineModifier defaults"]
        MS --> M1
        MS --> M2
    end

    subgraph Replay["Replay (film context)"]
        RTL["Film Modifiers Timeline"]
        RKF["Replay modifier keyframes"]
        RTL --> RKF
    end

    subgraph AnimState["AnimationState (form / model block context)"]
        STL["State Modifiers Timeline"]
        SKF["State modifier keyframes"]
        STL --> SKF
    end

    M1 -.->|"defaults"| RKF
    M1 -.->|"defaults"| SKF
    M2 -.->|"defaults"| RKF
    M2 -.->|"defaults"| SKF
```

### Editing surfaces

| Surface | When it is used | What it allows |
|---|---|---|
| **Form Editor → Modifiers** | Editing a form directly (no replay required) | Add/remove modifiers, configure scope, set static defaults, reorder stack |
| **Film → Modifiers timeline** | Film open, replay selected | Animate modifier parameters on the **replay**; reorder stack; fold package vs multi-track |
| **Animation state editor → Modifiers timeline** (planned) | Form or model block, animation states open | Animate modifier parameters on the **selected animation state**; same track UX as film modifiers timeline |

### Animation state editor — dual timeline UI (planned)

The animation state editor today is a **base** keyframe timeline over
`AnimationState.properties` (pose, form fields, etc.). Modifiers add a second
view on the same stack:

```text
┌─ Animation state: "walk" ─────────────────────────────────────┐
│  [ Base timeline ▾ | Modifiers timeline ]   ← mode switch      │
├───────────────────────────────────────────────────────────────┤
│  Base: existing property/pose sheets (unchanged role)          │
│  Modifiers: same patterns as film (tracks, drag, compact/…)   │
└───────────────────────────────────────────────────────────────┘
```

**UX intent (parity with film editor)**

* A clear control (tab, segmented toggle, or timeline-group switch — exact
  control TBD) switches between **Base** and **Modifiers** while staying inside
  the animation state editor dock (form editor and model block editor).
* The **Modifiers** view reuses the shared modifier timeline widget / track
  model documented for films (stack order, hover icons, context menus, add-modifier
  picker styling).
* Duration and playhead follow the **animation state's** duration and scrubber
  (modifier keys are keyed in **state local time**, not film tick), unless a
  future feature explicitly links state length to film.

**Stack mirroring and empty tracks (film + animation state)**

The Modifiers timeline in the **film editor** and the **Modifiers** view in the
animation state editor always reflect the form's `ModifierStack` (same types,
order, instance ids). They are **animation layers** on top of that stack, and
also a **second place to grow the stack**:

* For **each modifier instance** on the form's `ModifierStack`, the timeline
  shows a **pre-wired track** (or compact package) for that slot: same type,
  scope summary, stack order as the form.
* **No keyframes** on that track until the user creates them in the current
  context (replay or animation state). The lane should read as **empty**, not
  missing: the modifier is present, it simply has nothing animated here yet.
* **Static values** (`amount`, `enabled` default, etc.) always come from the
  form modifier instance while the channel has no keys (and for any parameter
  at ticks before the first keyframe — see boolean hold rules).
* **Add / remove / reorder** from the film or state Modifiers timeline **mutates
  the form stack** (same `ModifierStack` the form editor shows). Adding is not
  “timeline-only”: right-click → **Add modifier** (category picker, camera/curve-clip
  style) appends a new instance to the form, then mirrors a new empty track.
  Removing a track removes the form slot (and its replay/state key channels for
  that `instanceId`). The form editor Modifiers subsection remains available for
  the same operations offline / without a film.

Optional UI polish (TBD): subtle indicator that playback uses **form defaults**
when the lane is empty (e.g. dimmed track header or "using form default" in
inspector) — not a second copy of the default values baked into the state.

**Data**

* Persist **only keyframe maps** on the `AnimationState` or replay — not duplicate
  default parameter values. State/replay stores are sparse: absent channel =
  "no animation overlay in this context."
* Copy/paste/duplicate animation states should include state modifier keyframes
  when states are copied; new states on the same form still show the same
  mirrored tracks with empty lanes until keyed.

**Variables**

* `bbs.global.*` may still be readable in formulas when a state plays in-world
  if a film/global scope exists.
* `bbs.local.*` replay variables are **film-context**; state editor playback
  without a replay should use state time + form defaults only (exact parser
  profile TBD in implementation).

### Keyframe ownership and evaluation contexts

The same form can **store** modifier keyframes in more than one place:

| Store | What it holds |
|---|---|
| **Form** `ModifierStack` | Slots, static defaults, stack order (not tick animation) |
| **Replay** | Film modifier keyframes for that replay's form |
| **`AnimationState`** | State modifier keyframes for that state |

That is intentional (author walk-cycle modifiers in a state, film-specific
modifiers on the replay). The subtle part is **runtime**: for one evaluation
pass, each animatable modifier parameter must be resolved from **at most one**
keyframe store. The engine must not silently blend two curves (e.g. replay
`amount` at film tick 100 and state `amount` at state tick 12) for the same
slot without an explicit rule — that would be undefined priority and hard to
preview in the editor.

**One active keyframe context per evaluation pass**

Pick a single `ModifierKeyframeContext` for the pass. Resolve each parameter as:

```text
resolved(param, t) = formDefault(param)
  overridden by keyframes from the active context's channel, if any keys exist
```

If the active context's channel is **empty** (no keys), `resolved` equals the
**form default** for all `t`. That matches empty tracks in the animation state /
film Modifiers timeline: the lane is wired, but animation still comes from the
form Modifiers subsection until the user keys something here.

Pick the context, then read **only that context's** keyframe maps (never blend
replay + state curves for the same parameter in one pass):

```java
public enum ModifierKeyframeContext
{
    /** Form editor / offline: static defaults; optional scrub preview TBD */
    FORM_DEFAULTS,

    /** Animation state editor preview or in-world state playback (state local time) */
    ANIMATION_STATE,

    /** Film editor or film playback: replay-owned maps (film tick) */
    FILM_REPLAY
}
```

```mermaid
flowchart LR
    defaults["Form defaults"]
    replayKF["Replay keyframes"]
    stateKF["State keyframes"]
    pick{"ModifierKeyframeContext"}
    defaults --> resolve["Resolved parameter @ tick"]
    pick -->|FILM_REPLAY| replayKF
    pick -->|ANIMATION_STATE| stateKF
    pick -->|FORM_DEFAULTS| resolve
    replayKF --> resolve
    stateKF --> resolve
```

**How the context is chosen (v1 rules)**

| Situation | Context | Time base |
|---|---|---|
| Form editor → Modifiers (no film, no state preview) | `FORM_DEFAULTS` | — |
| Animation state editor → Modifiers tab, scrubbing | `ANIMATION_STATE` | State local time (0…duration) |
| Model block / morph playing an animation state in-world (no film driving modifiers) | `ANIMATION_STATE` | State player's local time |
| Film editor scrub / film playback (any replay morph) | `FILM_REPLAY` | Film / replay tick |
| Action clips / triggers that call `playState` **during** film playback | `FILM_REPLAY` | Film tick — **state modifier keys are not used** (see below) |

**Film vs animation state — decided (option B — film host)**

In **2.2 today**, assigning or playing a form **animation state** from the film
editor (including the state's **main** flag) does **not** drive that state's
property timeline on the film scrubber/export path the way replay keyframes do.
Modifiers must follow the **same product path**: inside the **film editor** and
film playback/export, only **form defaults + replay modifier keyframes** apply.

| Context | Modifier keyframe source |
|---|---|
| Film editor / film playback / export for a replay | `FILM_REPLAY` only |
| Animation state editor (Modifiers tab), scrubbing | `ANIMATION_STATE` |
| Model block, morph, or other **non-film** state playback | `ANIMATION_STATE` |

Animation-state modifier tracks remain **authored and stored** on each
`AnimationState`; they simply do not participate in the film evaluation pass.
This avoids a special case where modifiers would animate in film while animation
state property keyframes do not.

**Reference example (Shake on one stack slot)**

* Form default: `Shake.amount = 0`.
* **Replay (film):** `amount = 0.8` from film ticks **60–120**.
* **State `"slash"`:** `amount = 0.3` on state ticks **0–15**.
* At **film tick 80** with an action that triggers `slash`: resolved
  `amount` is **0.8** from the **replay** curve. State modifier keys are
  ignored on the film path (same as state property keys not driving film today).

A future feature that makes animation states affect film playback would need an
explicit design for **both** property and modifier timelines together; modifiers
v1 does not introduce film/state merging ahead of that.

**What this does *not* mean**

* Data is not deleted: replay and state can both keep authored curves on disk.
* Empty state/replay lanes do **not** remove modifiers; defaults from the form
  still apply at playback.
* Editors always show the store that matches the surface you are editing (film
  timeline vs state Modifiers tab), with tracks mirrored from the form stack.
* A future "merge / layer both curves" feature would need an explicit product
  spec (priority, add, multiply) — out of scope for v1.

### Copy / reuse behavior

* Copying a form into another replay copies **modifier slots and static defaults**.
* The destination replay starts **without** modifier keyframes until the user
  animates them in that replay's Modifiers timeline.
* Copying or duplicating an **animation state** copies **state modifier keyframes**
  together with `properties` (planned).
* This keeps form portability without forcing shared animation curves across
  every replay or every state that uses the same form.

### Advantages

* Offline configuration of modifiers as form-level tools.
* Per-replay and per-animation-state independence for animated modifier curves.
* Consistency with existing BBS patterns (form properties + replay/state
  keyframe channels).
* Timeline remains a view/animation layer, not the sole owner of modifier
  definitions.
* Model blocks and standalone forms can author procedural motion on modifiers
  without opening a film.

---

## Modifier Targeting (Scope + Selection)

### Supported scopes

Each modifier targets exactly one hierarchy level:

```
Replay
 └─ Form (root)                ← scope "Form"
     ├─ Limb: "head"           ← scope "Limb"
     ├─ Limb: "left_arm"       ← scope "Limb"
     ├─ Limb: "right_arm"      ← scope "Limb"
     └─ BodyPart[0]            ← scope "BodyPart"
         └─ Form (child)
             └─ Limb: "wing_L"
```

**Supported scopes (v1):**

* `FORM` — whole form root transform / form-level targets.
* `LIMB` — hybrid rig selection: bones **and** nested body parts via one tree
  (see below). There is **no** separate `BODY_PART` scope.
* `REPLAY` — additive overlay on replay property/pose **tracks** (film/state UI
  label **Replay**) or form **Values** (form editor label **Properties**).
  Opt-in per `IModifierType` (Shake supports it). Ordered `replayBindings`;
  overlay only (no key writes). Operator guide:
  [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md).

**Removed / not used as a modifier scope:** `BODY_PART` (folded into `LIMB`).

**Not supported as a modifier scope:** Replay/entity root world position
(distinct from scope `REPLAY`, which targets channels/values, not world XYZ).

Replay-root motion stays on existing replay position/rotation tracks. If a user
needs to remap or override form XYZ via modifiers, use:

* a **Math** modifier on form transform components, and/or
* a future **Remapper** modifier (inspired by the camera Remapper clip).

### One scope per modifier track

A modifier with scope **Limb** can select **multiple** targets at once (several
bones and/or nested body parts). It cannot mix Limb with Form in the same track.

> **Rule**: If you want the same effect on the whole Form AND on specific
> limbs/body parts with different parameters, use **two separate modifier tracks**.

### Visual rig mini-tree for selection (Limb scope)

The Limb inspector shows a rig outline. Selection is **checkbox-only** (no
whitelist/blacklist mode). Multi-select is required.

```
┌─ Modifier: Shake ──────────────────────────────┐
│  Scope: [Limb ▾]                                │
│  ┌─ Rig Selection ──────────────────────────┐   │
│  │ ☑ │ [+] left_arm                         │   │
│  │ ☑ │     right_arm                        │   │
│  │ ☐ │     head                             │   │
│  │ ⚠ │     (missing) old_bp…   [red row]    │   │
│  │  [Select All] [Clear All] [Invert]       │   │
│  └──────────────────────────────────────────┘   │
└─────────────────────────────────────────────────┘
```

**Checkbox chrome**

* One checkbox per row, **pinned to the far left** of the row.
* When the tree scrolls **horizontally**, checkboxes stay visually fixed; the
  name / drill icon scroll with the content.

**Drill-down into nested body parts (replaces BODY_PART scope)**

* When a limb has nested body parts, show a **[+]** (or limb) icon **immediately
  left of the limb title** (this icon **does** scroll horizontally with the
  title — it is not sticky like the checkbox).
* Clicking the icon **replaces** the current tree with that limb’s **subtree**
  (full substitution, not an in-place expand). A breadcrumb / back control
  returns to the parent tree.
* **Future alternative (not v1):** true drill-down / folder history UX may be
  considered later; v1 is replace-subtree + back.
* Inside a limb submenu, the **base limb appears as a parent row** and can be
  checked independently of its children. Parent unchecked + children checked is
  valid: evaluation applies **only to checked targets** (parent is not implied).
* Selections **persist across navigation**: root-tree checks remain while the
  user browses a subtree; mixed root + nested selections are allowed on one
  modifier.

**Missing / orphan selections**

* If a previously selected path no longer resolves (body part or limb removed),
  keep it listed as a selected orphan: red background + “not found” label (IKey).
* User may clear the checkbox manually, or leave it so the effect returns if the
  same path/id is reintroduced later.
* **ID strategy (v1):** prefer stable `LimbTarget` ids: `limb/<bone>` for bones,
  `bp/<bodyPartValueId>/self` for a body part's base transform, and deeper
  `bp/<id>/…/limb/<bone>` (see the limb form-tree selector blueprint). Body-part **list index** alone is not enough (reorder). Exact path
  grammar is an implementation detail of phase **4g**; collisions of bare bone
  names across nested forms are solved by path depth, not blacklist mode.

**Form scope**

* Applies to the **form root** transform (`Form.transform`) only — not every
  bone in the pose. Component mask (below) selects which root channels receive
  the effect for that modifier type.
* **Future (not 4f):** optional Form-scope mode **“Apply to all bones”** that
  would fan the same DATA effect across pose limbs, with an explicit
  whitelist/blacklist of bone ids (separate from Limb-scope target picking).
  Documented here so 4f stays root-only and does not reintroduce per-bone FORM
  shake by accident.

### Target filter data model

```java
public enum ModifierScope
{
    FORM,
    LIMB
    /* BODY_PART removed — nested BPs selected under LIMB */
}

/**
 * Domain-pure filter: scope + explicit selected target paths.
 * No whitelist/blacklist flag — presence in selectedIds is the whitelist.
 * Serializes via the Value system. No Minecraft imports.
 */
public class ModifierTargetFilter extends ValueGroup
{
    public final ValueEnum<ModifierScope> scope;
    public final ValueStringList selectedIds; /* path ids: limb/… and limb/…/bp/… */

    public boolean matches(String elementId)
    {
        return this.scope.get() == ModifierScope.FORM
            || this.selectedIds.contains(elementId);
    }
}
```

Migration note: existing stacks that used `BODY_PART` scope or a blacklist flag
should be migrated once in the phase that lands the domain change (**4d** /
**4g** as scheduled).

### Component selection

Within a chosen scope, modifiers may select which numeric/transform **components**
receive the effect (`translate` / `rotate` / `scale` / `pivot` × X/Y/Z):

* Persisted as `ValueStringKeys` of stable ids (`translate_x`, …) on
  `Modifier.componentMask` (base field). Types that do not need a mask (e.g.
  future Leash) leave `IModifierType.getComponentMaskOptions` empty → no UI.
* UI: short X/Y/Z toggles under Translate / Rotate / Scale / Pivot rows.
* Defaults for **Shake**: translate X, Y, and Z selected (empty stored set also
  falls back to those defaults at evaluate time for legacy stacks).
* **Shake FORM** → form root transform; **Shake LIMB** → selected bone poses.
* Implementation phase: **4f**.
---

## Modifiers Timeline

The modifiers timeline is a new timeline panel shown alongside the existing
timeline group. It should be listed in the 3.0 window/layout visibility system.

When a replay is selected, the modifiers timeline reads the form's
`ModifierStack` and shows each modifier as an animatable track backed by
replay-local keyframe data.

### Track order and stack order

Modifier tracks are applied in visual stack order:

* Lower tracks are applied first.
* Higher tracks are applied last.
* Reordering tracks updates stack order (see **Track list interactions** below).

### Track list interactions (reorder)

Users need Blender-like control over stack priority from the Modifiers timeline
track list (left column / track title area). Reordering must update
`ModifierStack` order immediately for preview and playback.

**Context menu (right-click on a modifier track)**

Add entries on the track context menu (labels via `IKey` / `UIKeys`, not raw
strings), for example:

| Action | Behavior |
|---|---|
| **Move track up** | Swaps this track with the one above (toward the top of the list / earlier in evaluation). Disabled when the track is already at the top. |
| **Move track down** | Swaps with the track below (toward the bottom / later in evaluation). Disabled when already at the bottom. |

Other standard timeline actions (copy/paste keyframes, remove modifier, etc.)
remain on the same menu as implemented for other timelines.

**Drag reorder (track header)**

* Each modifier track row exposes a **drag handle** icon at the **far left** of
  the track title zone, visually consistent with existing timeline toolbar drag
  grips (`bbs.ui.timeline_toolbar.drag` pattern).
* Press-drag on the handle reorders the track in the list; release commits the
  new stack order (same data model as move up/down).
* On film/state timelines the list is form-owned tracks then context-owned
  tracks, interleaved by context anchors. Dragging never changes ownership: it
  re-anchors film tracks (*Move to form* / *Move to film* change the owner
  explicitly; keyframes stay keyed by `instanceId`). The two stacks are saved
  apart; the anchors (`runs_before`) are what keeps the interleaved order.
* Dragging should not steal focus from keyframe editing on the right side of the
  panel when the gesture starts on the handle only.

**Consistency**

* Context menu moves and drag reorder must produce the same visual order as
  each other. Form-editor list edits `Form.modifiers` only; film/state timeline
  concat reorder may also promote/demote across ownership.
* Form editor may use a simpler list UI; within a single owning stack, order
  semantics stay identical.

### Track header controls (hover icons)

The left **track title** strip for each modifier row shows an optional drag
handle while the pointer hovers that track's title area (not the keyframe lane
on the right). Detail (package vs multi-track) is controlled by the **group fold
chevron**, not a bank-mode button.

```
┌─ Modifiers timeline — track title strip (hover) ─────────────┐
│  [::]  ▶ ☑ Shake · Limb · …                      (keyframes) │
│   ^    ^                                                     │
│ drag  fold (package ↔ children)                              │
└──────────────────────────────────────────────────────────────┘
```

| Control | Placement | Interaction |
|---|---|---|
| **Drag handle** | Leftmost in the title strip | Reorder stack (see above). |
| **Fold chevron** | Group header (standard keyframe group arrow) | Collapse = package / column-sync UI (ex-compact); unfold = children + companions. |

**Visibility and color**

* The drag handle is **hidden by default** and appears on hover over the
  left-hand title/name region (when the stack has more than one modifier).
* Default icon tint: **muted white-gray** (timeline chrome secondary color).
* On hover over the icon itself: **full white** (primary interactive affordance).

**Folded vs unfolded (always multi-track model)**

| Fold | Behavior |
|---|---|
| **Collapsed** (default) | Package sheet uses the first dope param (usually `amount`) with compact column-sync; children and companions stay in the model but are hidden in the list |
| **Unfolded** | Parent package is `enabled`; nested child tracks per animatable param + Phase / companions when enabled |

Keys always live under the **`expanded/`** bank path. The legacy `compact/`
bank enum remains dormant (no UI toggle, no migration). Fold state persists per
instance in `ValueEditorLayout.modifier_track_folds` (default folded). Same UX
on **film replay**, **clip**, and **animation state** Modifiers views. See
[modifiers-track-fold-unify-blueprint.md](modifiers-track-fold-unify-blueprint.md).

### Modifier parameter keyframes (numeric and boolean)

Modifier parameters exposed on the Modifiers timeline use the same **keyframe
channel** model as replay form properties and other BBS timelines (via registered
`IKeyframeFactory` implementations per value type).

**Float / int (and similar scalars)**

* Interpolate between keyframes according to the channel's interpolation mode
  (linear, Bezier, etc.), consistent with existing keyframe editors.

**Boolean parameters**

* Use `ValueBoolean` (or boolean keyframe channels) for on/off modifier fields
  (`enabled`, feature toggles, mode flags, etc.).
* **Hold semantics:** between two boolean keyframes, the evaluated value stays
  constant at the **previous** keyframe's value until the playhead reaches the
  next boolean keyframe — the same **step / hold** behavior as other boolean
  keyframes in BBS (no cross-fade from `true` to `false`).
* Example: `enabled` is `true` at tick 0 and `false` at tick 40 → from 0–39
  (inclusive of 0, exclusive of 40) evaluation treats the modifier as enabled;
  from tick 40 onward it stays disabled until another keyframe changes it.

This applies to modifier timeline animation only. The **Variables timeline**
remains numeric-first in MVP (`float` / optional `int`); boolean **variable**
tracks stay a future type and must not be conflated with boolean **modifier**
parameters.

### Overlay rule (non-destructive)

Default mental model — **non-destructive** relative to stored base keyframes:

```text
running = copy(base)
for each enabled modifier (top → bottom, per stack walk):
    running = apply(modifier, running)   // type-specific
final = running
```

* **Transform DATA** (e.g. Shake): sequential local-frame composition onto the
  running transform/pose (see
  [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md)).
  Not a blind world-space `+=` that ignores prior rotation.
* **Numeric DATA** (Math and similar `deltaBuffer` channels): still typically
  `base + sum(deltas)` unless the type documents another mode.
* Root form / base keyframes are not overwritten during normal playback.
* Stored base keyframes are not edited unless a future explicit bake feature is
  added.
* Other modes (replace, multiply-only, etc.), if ever needed, must be explicit
  per modifier.

### Stack order and modifier interactions (Blender-like)

The modifiers timeline is intentionally **order-dependent**, similar to Blender's
modifier stack: moving a track up or down changes the final result when modifiers
compose or fork the same target.

**Visual ↔ evaluation mapping**

* The track list order is the **stack order**.
* **Top track = applied first** (index 0 in `ModifierStack`).
* **Bottom track = applied last** (closest to the final result the user sees), as in Blender.
* Reordering tracks in the Modifiers timeline (or in the form editor stack list)
  must change evaluation order 1:1.

**Single pass, top → bottom**

Evaluation walks the resolved stack **once**, in list order. Each enabled modifier
calls `evaluate(ModifierContext ctx)` (and, for render-integrated types, may
also register hooks on `RenderModifierState`). Pipeline category (`DATA` vs
`RENDER`) describes *what* a modifier writes, not a separate global phase that
ignores stack position.

```text
base state
  → modifier[0] (top)
  → modifier[1]
  → …
  → modifier[n-1] (bottom)
  → final numeric state + final render graph / instances
```

This is required so pairs such as **Shake + Array** vs **Array + Shake** can
differ visually.

**Same-target DATA stacking**

When multiple **DATA** modifiers affect the same scoped target/components:

* They run in stack order; each sees the context produced by the modifiers above
  (Blender-style sequential pipeline — see
  [modifiers-sequential-composition-blueprint.md](modifiers-sequential-composition-blueprint.md)).
* Transform DATA (e.g. Shake) **composes** onto the running transform/pose
  (local-frame translate, quaternion rotation mul, scale multiply). Pure
  translate⊕translate still **commutes as vector math**; Shake also samples a
  **procedural phase from the concat stack index** (form then context), so
  reordering tracks / form-list rows changes the waveform mix even for
  translate-only masks (keys stay on `instanceId`). Rotate/scale compose is
  the non-commutative TRS path.
* Numeric `deltaBuffer` channels (Math, etc.) remain additive unless a modifier
  documents another mode; later modifiers may read `getFinalValue()` / prior
  deltas.

**Order-dependent pairs (examples)**

| Stack (top → bottom, evaluation order) | Typical visual outcome |
|---|---|
| **Shake → Array** | One shaken transform (or deformed pose) is **duplicated**; copies share the same shake phase/offset unless Array randomizes per instance. |
| **Array → Shake** | Base pose is duplicated first; **each instance** is shaken independently (different phase/offset per copy when the shake modifier supports instance index). |
| **Translate → Math** | Math formulas see translation already applied in the context for the tick. |
| **Outline → Array** | Outline settings apply to the draw that Array then multiplies (silhouette per instance depends on renderer contract). |
| **Array → Outline** | Instances are built first; outline pass may treat each instance separately (implementation detail of `IModifierRenderer`). |

Concrete modifiers must document:

* Whether they **only append deltas**, **fork instances** (Array), or **configure
  render passes** (Outline, shaders).
* Whether they are **instance-aware** (read `instanceIndex` / instance count from
  context when present).
* Any **non-commutative** interaction with modifiers above/below (called out in
  the modifier spec and in UI tooltips where confusing).

**`ModifierContext` evolution**

To support Generate/RENDER modifiers in the middle of the stack, the context is
not only `baseValues + deltaBuffer`. It also carries **pipeline state** that
downstream modifiers consume, for example:

* Current transform / pose snapshot for the filtered scope.
* **Instance list** (count, per-instance transform offsets) after an Array-like
  modifier.
* Accumulated **render flags** on `RenderModifierState` (outline, shader params).

A modifier below Array sees one logical target; a modifier above Array may see
`instanceCount > 1` and evaluate per instance or once for all copies, as
documented per type.

**UI expectations**

* Reorder via **drag handle**, **move track up/down** context menu, or form
  editor list must all update evaluation order immediately (Blender-like).
* Optional future polish: warning icon when two modifiers on the same scope are
  known to interact strongly (documentation-driven, not hardcoded for every pair).

**Planning new modifiers**

Authoring checklist and feasibility tiers:
[how-to-modifier.md](how-to-modifier.md). Operator guide for scope REPLAY:
[how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md).
Each new `IModifierType` should document stack behavior, pipeline writes,
instance awareness, and 2–3 order-dependent examples before registration. This
file stays the architecture reference; the how-tos are the living guides.

---

## Modifier Categories (Pipeline + UI)

Modifiers use **two independent category axes**.

### Pipeline category (architecture)

Determines how the modifier integrates with evaluation and rendering:

```java
public enum ModifierPipelineCategory
{
    /** Transform DATA composes running state; numeric DATA writes deltaBuffer / ops */
    DATA,

    /** Produces RenderModifierState consumed by client adapters (outline, array, shaders) */
    RENDER,

    /** Future catch-all that does not fit cleanly into DATA or RENDER */
    EXTRA
}
```

Rules:

* **DATA** modifiers update pipeline state for later steps: transform types
  compose onto a running transform/pose; numeric types typically write
  `deltaBuffer` (or documented ops) through `ModifierContext`.
* **RENDER** modifiers do **not** use the numeric delta buffer as their primary
  output. They produce / configure a `RenderModifierState` consumed later by
  `IModifierRenderer` adapters (OpenGL / Iris / compositing).
* **EXTRA** is reserved for future cases that need a different integration path.

### UI / functional category (menus)

Determines how modifiers are grouped in the Add Modifier menu (Blender-like
browse taxonomy):

| UI category | Examples |
|---|---|
| **Transform** | Translate, Rotate, Scale, Shake |
| **Deform** | Twisted, future rig deformers |
| **Appearance** | Outline, Illusions-as-modifier, future look overlays |
| **Timing / Value** | Math, Sequencer, Stepped, Remapper |
| **Generate** | Array and similar duplication tools |
| **Shaders / Extra** | Custom Shaders and catch-all future tools |

Notes:

* Start with these six UI categories.
* Add new UI categories only when a real group of modifiers justifies it.
* Addon descriptors register both `pipelineCategory` and `uiCategory`.
* Broader Blender-like taxonomies (Edit / Normals / Physics / …) remain a
  **future taxonomy expansion**, not a v1 requirement.

### Add-modifier menus and timeline context menus (UI parity)

**Where this applies**

* **Modifiers timeline** (film and animation-state Modifiers view) — right-click
  empty area / track list → **Add modifier** (category list, same idea as adding
  curve-clip / camera tracks), plus move up/down, remove, etc.
* **Form Editor → Modifiers** — **Add modifier** when editing a form offline.

Both surfaces share one **modifier picker** implementation (grouping, colors,
disabled rules). **Either surface creates the same thing:** a new instance on the
form's `ModifierStack` (stable `instanceId`). The timeline then shows the mirrored
empty track and can keyframe immediately; the form panel shows the new row with
static defaults. There is no separate “timeline-only” stack.

**Visual style (match camera clip timeline)**

Reuse the camera timeline **add clip** pattern (2.2 reference:
`UIClipsAddContextMenu`, `TimelineClipTypeGroups`, `ColorfulContextAction`):

* Entries grouped by **UI / functional category** (Transform, Deform,
  Appearance, …) — tabs or section headers as needed, same information density
  as camera clip categories.
* Each modifier row: **accent color bar** (2px) + **horizontal gradient** into
  the row background, per-type color from the client descriptor (like
  `ClipFactoryData.color` for clips).
* Icon + localized label (`IKey`) per modifier type.

**Incompatible modifiers (layered rules)**

Some modifier types only apply to certain **form types** or **rig capabilities**
(e.g. LIMB scope on a form with no bones). The picker evaluates compatibility
**before** an instance exists, using the **current form** (replay's form, form
editor root, or model block form). Incompatible types stay **visible** but
disabled.

| State | Appearance | Interaction |
|---|---|---|
| **Compatible** | Normal row (color bar + gradient + icon + label) | Click adds the modifier |
| **Incompatible** | **Dimmed / disabled** row | Hover: **red** tooltip (`IKey`) with the specific reason |

See **Compatibility matrix (v1)** below for the decision order. Generic fallback
key when no specific reason is registered:

```text
This modifier is not compatible with the associated target.
```

---

### Compatibility matrix (v1)

Compatibility is **not** only `form type id`. It is the conjunction of form
type, available scopes on that form, and whether the modifier type can use at
least one viable scope.

**`FormCapabilities` (domain snapshot, built from the root form)**

| Field | Meaning |
|---|---|
| `formTypeId` | Registry id (`model`, `billboard`, `particle`, …) |
| `hasBoneRig` | Armature / bone tree exists (`ModelForm` with loaded rig). **Bones may have no renderable geometry** (empty limbs used as attachment points). |
| `hasBodyParts` | Form has body-part children that modifiers may target |
| `limbsWithGeometry` | Set of limb/bone ids that have **renderable/deformable** mesh data (cubes/groups), when the engine can detect it |

Nested body-part editing uses the **child form's** capabilities when adding to
a stack owned by that child (future UI detail; root replay uses replay form).

**Check order (first failure → disabled row + reason key)**

1. **Form type** — `IModifierType.getCompatibleFormTypeIds()`. Empty = any type.
   Example: deform modifier lists only `model` → disabled on `billboard`.
2. **Scope availability on this form** — Let `S` = scopes the modifier type
   supports (`FORM`, `LIMB`). Let `A` = scopes **available** on the form:
   * `FORM` ∈ `A` always for any form root.
   * `LIMB` ∈ `A` if `hasBoneRig` **or** `hasBodyParts` (nested BPs are selected
     under Limb; there is no separate `BODY_PART` scope). Bones count for rig
     presence — **not** "every limb has mesh".
   * If `S ∩ A` is **empty**, the modifier is **incompatible** (e.g. LIMB-only
     type on a Label/Billboard with no rig — even if form type is loosely
     "allowed").
3. **Optional type-specific gate** — e.g. Particle-only emitter fields require
   `formTypeId == particle` regardless of rig.

**Per-limb geometry (after add — not add-menu block for transform modifiers)**

Some modifiers only make sense on limbs that carry **mesh/deformable geometry**
(e.g. twisted deform, future mesh editors). Others only need a **bone transform**
(e.g. Shake, Translate on `LIMB`) — including **empty limbs** used as anchors for
body parts.

Each `IModifierType` declares a **limb target requirement** when `LIMB` scope is
used:

```java
public enum LimbTargetRequirement
{
    /** LIMB scope not used or only FORM-level */
    NOT_APPLICABLE,

    /** Any bone in the rig; empty / no-cube limbs are valid (Shake, parenting) */
    BONE_TRANSFORM,

    /** Selected limb(s) must have renderable/deformable geometry */
    LIMB_WITH_GEOMETRY
}
```

| Phase | `BONE_TRANSFORM` | `LIMB_WITH_GEOMETRY` |
|---|---|---|
| **Add-modifier menu** | Enabled if LIMB ∈ `A` when LIMB ∈ `S` | Same (rig/BP presence; geometry checked per limb later) |
| **Rig selection (checkboxes)** | All listed bones/BP paths selectable | User **may check** empty limbs; on hover, **red tooltip** explains no geometry; modifier **does not run** on those ids at runtime |
| **Runtime evaluation** | Applies to bone transform even if mesh empty | Skips per limb id not in `limbsWithGeometry` |

**Rig mini-tree UX (v1):** prefer **activatable checkbox + red hover tooltip** on
limbs that fail `LIMB_WITH_GEOMETRY`. Do **not** use disabled/greyed checkboxes
for this case (user may still select them for later rig changes). A separate
**inspector-only banner** (warning line only in the modifier property panel, with
no tree feedback) is **not** the primary pattern — the tree must show which
limbs are ineffective.

**Classifying `limbsWithGeometry` (v1)**

* **`.bbs.json` models:** a limb/bone id is in the set if it has **visible**
  cubes/groups assigned to that bone in the model data (domain adapter derives
  from loaded model).
* **Future BOBJ / emoticon rigs:** a bone is in the set only if **that bone**
  carries associated renderable geometry — **not** inherited from descendants.
  Example: parent bone empty, child bone with mesh → parent ∉ set, child ∈ set.
* Detection lives in adapter code building `FormCapabilities.limbsWithGeometry`;
  modifier domain stays free of format specifics.

Example: Shake on an empty `attachment` bone → **supported** (`BONE_TRANSFORM`).
Twisted on that same bone → **blocked for that limb** with tooltip/warning
(`LIMB_WITH_GEOMETRY`).

**Examples (add menu)**

| Form | Modifier type | Result |
|---|---|---|
| `ModelForm` with rig (incl. empty bones) | Shake, LIMB + `BONE_TRANSFORM` | Enabled |
| `ModelForm` with rig | Twisted, `LIMB_WITH_GEOMETRY` | Enabled; empty bones warn when selected |
| `ModelForm` without loaded model / no bones | Shake, LIMB-only | Disabled, tooltip *requires rig* |
| Billboard | Twisted, LIMB-only, model-only | Disabled (fails form type and/or scope) |
| Model with body parts (no separate BP scope) | Shake, LIMB | Enabled if `hasBoneRig` or `hasBodyParts` |

**Suggested localization keys (client)**

| Reason | Example user-facing intent |
|---|---|
| `bbs.ui.modifiers.incompatible.generic` | Not compatible with this target |
| `bbs.ui.modifiers.incompatible.form_type` | Not supported for this form type |
| `bbs.ui.modifiers.incompatible.requires_rig` | Requires a model with an armature / bones |
| `bbs.ui.modifiers.incompatible.requires_limb_targets` | Requires bones or body parts on this form |
| `bbs.ui.modifiers.incompatible.scope` | No valid scope for this form (LIMB unavailable) |
| `bbs.ui.modifiers.warning.limb_no_geometry` | This limb has no geometry; this modifier needs mesh to affect |
| `bbs.ui.modifiers.warning.target_missing` | Selected target not found on this form (orphan checkbox row) |

`IModifierClientDescriptor.getIncompatibilityTooltip(...)` receives the resolved
`ModifierCompatibility` reason; return a specific key when possible, else generic.

**After add (validation)**

If the user changes model asset, bone layout, or scope selection so a target
becomes invalid:

* **No rig / wrong form type** — non-blocking inspector warning; evaluation
  skips per modifier spec.
* **LIMB_WITH_GEOMETRY on empty bone** — warning on that limb in the rig
  mini-tree; modifier continues on other checked limbs that qualify.
* Do not corrupt saved data silently.

---

## Modifier API (Registry + Descriptor)

The modifier system follows a Registry + Descriptor pattern parallel to Forms
and Clips, but split into Domain and Client layers to respect Domain/Adapter
rules.

### Domain descriptor (version-agnostic)

```java
/**
 * Common/domain descriptor. No Minecraft, UI, or OpenGL imports.
 */
public interface IModifierType
{
    String getId();

    ModifierPipelineCategory getPipelineCategory();

    String getUiCategoryId(); /* transform, deform, appearance, ... */

    Set<ModifierScope> getSupportedScopes();

    Set<TargetType> getSupportedTargetTypes();

    /** When this type uses LIMB scope, bone-only vs mesh-required (see Compatibility matrix). */
    LimbTargetRequirement getLimbTargetRequirement();

    /**
     * Empty or null = all form types. Otherwise only these form type ids
     * (registry ids, e.g. model, particle) may host this modifier.
     */
    Set<String> getCompatibleFormTypeIds();

    default boolean isCompatibleWithForm(String formTypeId)
    {
        Set<String> ids = this.getCompatibleFormTypeIds();

        return ids == null || ids.isEmpty() || ids.contains(formTypeId);
    }

    /**
     * Full picker/runtime gate: form type + whether at least one supported scope
     * is available on the form (LIMB requires hasBoneRig, etc.). See Compatibility matrix.
     */
    ModifierCompatibility evaluateCompatibility(FormCapabilities form);

    Modifier createInstance();
}
```

```java
/** Domain-only capability snapshot for compatibility checks. */
public final class FormCapabilities
{
    public final String formTypeId;
    public final boolean hasBoneRig;
    public final boolean hasBodyParts;
    /** Bone ids with renderable/deformable mesh; may be empty while hasBoneRig is true */
    public final Set<String> limbsWithGeometry;
}

public enum ModifierCompatibilityReason
{
    OK,
    INCOMPATIBLE_FORM_TYPE,
    NO_VIABLE_SCOPE,       /* S ∩ A empty — e.g. LIMB-only on form without rig */
    REQUIRES_LIMB_TARGETS, /* rig and/or nested body parts — was REQUIRES_BODY_PARTS */
    TYPE_SPECIFIC          /* use descriptor tooltip */
}
```

Picker and add-modifier menus call `evaluateCompatibility` (not form type alone).
Per-instance `ModifierTargetFilter` (LIMB vs FORM) is chosen **after** add,
within scopes in `S ∩ A`.

### Client descriptor / registries (adapter)

```java
/**
 * Client-only presentation and editor wiring.
 */
public interface IModifierClientDescriptor
{
    String getTypeId();

    IKey getDisplayName();

    Icon getIcon();

    /** Menu row accent (ColorfulContextAction-style bar + gradient). */
    int getMenuAccentColor();

    /**
     * When non-null, the add-modifier menu shows this key on hover for
     * incompatible targets. When null, map from ModifierCompatibilityReason.
     */
    IKey getIncompatibilityTooltip(ModifierCompatibility compatibility);

    UIModifierPanel createEditorPanel(Modifier modifier);
}

public interface IModifierRenderer
{
    void beforeRender(Modifier modifier, RenderModifierState state, RenderContext ctx);

    void afterRender(Modifier modifier, RenderModifierState state, RenderContext ctx);
}
```

* `ModifierRegistry` (common): registers `IModifierType`.
* `ModifierClientRegistry` (client): registers UI descriptors.
* `ModifierRendererRegistry` (client): maps RENDER modifier ids to renderers.

### Base modifier (domain)

```java
public abstract class Modifier extends ValueGroup
{
    public final ModifierTargetFilter targetFilter;
    public final ValueBoolean enabled;
    public final ValueFloat envelope; /* 0..1 intensity multiplier */

    public abstract void evaluate(ModifierContext ctx);

    public abstract String getTypeId();
}
```

### Modifier stack (domain, owned by Form)

```java
public class ModifierStack extends ValueList<Modifier>
{
    /** Top-to-bottom evaluation (index 0, the top row, applied first). */
    public void evaluate(ModifierContext ctx) { /* enabled modifiers only */ }
}
```

### Modifier context (domain)

```java
public class ModifierContext
{
    private final float filmTick;
    private final float modifierLocalTime;
    private final IVariableScope variables;
    private final float[] baseValues;
    private final float[] deltaBuffer;
    private RenderModifierState renderState;

    public void addDelta(int component, float value) { ... }

    public float getFinalValue(int component)
    {
        return this.baseValues[component] + this.deltaBuffer[component];
    }

    public RenderModifierState getRenderState() { return this.renderState; }
}
```

### Addon registration example

```java
/* Common */
ModifierRegistry.register(new ShakeModifierType());
ModifierRegistry.register(new OutlineModifierType());

/* Client */
ModifierClientRegistry.register(new ShakeModifierClientDescriptor());
ModifierClientRegistry.register(new OutlineModifierClientDescriptor());
ModifierRendererRegistry.register("outline", new OutlineModifierRenderer());
```

---

## Modifier Types

The catalog below includes core modifiers and future concepts. Each entry lists
pipeline + UI categories.

### Translate Modifier

* Pipeline: **DATA**
* UI: **Transform**
* Adds positional offsets to Form / Limb / BodyPart transform targets.

### Rotate Modifier

* Pipeline: **DATA**
* UI: **Transform**
* Adds rotational offsets. Units/conventions should match target semantics and
  Blockbench-compatible formulas where relevant.

### Scale Modifier

* Pipeline: **DATA**
* UI: **Transform**
* Dedicated Scale type (if added) should document replace vs multiply. Shake’s
  masked scale axes already **multiply** onto the running transform under
  sequential compose (4l).

### Shake Modifier

* Pipeline: **DATA**
* UI: **Transform**
* Procedural oscillation on selected components (**amount**, **speed**, author
  **Phase**, component mask, optional envelope). Operator guide:
  [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md);
  design: [modifiers-shake-phase-blueprint.md](modifiers-shake-phase-blueprint.md).
* Applies via sequential local-frame compose onto the running Form/Limb/
  BodyPart transform (order-dependent when composition is non-commutative).
  Replay/Properties uses binding overlays (`ModifierReplayOverlay`).
* **Angle** = `tick×speed` + **phaseGeneral** (instance / keyed, default `0`) +
  **phaseExtra** (Limb path or Replay binding [+ pose bone], default `0`).
  There is no automatic per-slot phase: identical Shakes add up, and
  reordering matters only for non-commutative composition.
* Phase dope group is always visible (not gated by companion tracks). Extras
  live under `phase/limb/…` and `phase/bindings/…` (keys only).

### Math Modifier

* Pipeline: **DATA**
* UI: **Timing / Value**
* Evaluates formulas with BBS variables and, for form/limb contexts,
  Blockbench-style queries.
* Can be used to drive or remap form transform components (including XYZ) when
  replay-root targeting is intentionally unsupported.

### Sequencer Modifier

* Pipeline: **DATA**
* UI: **Timing / Value**
* Internal keyframe channels generated from selected target/components.
* Result contributes into the sequential overlay (numeric channels typically
  additive; document if a type composes transforms instead).

### Stepped Modifier

* Pipeline: **DATA**
* UI: **Timing / Value**
* Quantizes value and/or local time / interpolation (exact mode TBD).

### Remapper Modifier (future)

* Pipeline: **DATA**
* UI: **Timing / Value**
* Inspired by the camera Remapper clip: remap/override referenced values over
  time without inventing a Replay-root scope.

### Twisted Modifier (future)

* Pipeline: **DATA**
* UI: **Deform**
* Progressive rotational influence from a direction/vector, with optional
  mirror and limb blacklist.

### Outline Modifier

* Pipeline: **RENDER**
* UI: **Appearance**
* Screen-space silhouette / outline controls (color, thickness, optional
  rainbow). Emits `RenderModifierState` for client compositing.

### Color masks as modifiers (planned — paint / glow / grade)

> **Product decision** (see [`master_color_masks_plan.md`](master_color_masks_plan.md) §0 and
> [`cml2-to-cml3-port-roadmap.md`](../plans/cml2-to-cml3-port-roadmap.md) blocks **J** / **B**):
> 2.2 paint, glow, spatial tint, and color grade are **not** re-ported as fixed form
> properties. They become first-party modifier types on the stack (multiple instances
> allowed). **Concrete parameter schemas, Value types, and editor widgets are deferred**
> until the modifier core lands; this section records intent only.

| Working type | 2.2 parity | Pipeline (expected) | UI category |
|--------------|------------|---------------------|-------------|
| **Paint** | `PaintSettings`, spatial mask | **RENDER** (feeds color pass planner) | Appearance |
| **Glow** | `GlowSettings` | **RENDER** | Appearance |
| **Color grade / tint** | BCHSS + masked tint / grade | **RENDER** (framebuffer grade when applicable) | Appearance |

Each modifier instance owns its **assigned color transform** (grade/tint/mask parameters
for that row). Resolved modifier output feeds the shared render pipeline described in
`master_color_masks_plan.md` (planner → executors → shaders), rather than duplicating
per-form property UI from 2.2.

**Transition:** existing ModelForm `ColorEffects` ([`model-color-effects-plan.md`](model-color-effects-plan.md))
may remain until these types exist; then fold into the grade/tint modifier or deprecate
explicitly in the roadmap.

### Illusions-as-Modifier (future migration candidate)

* Pipeline: **RENDER** (likely)
* UI: **Appearance**
* Candidate to migrate the current illusions track/property into the modifier
  stack for consistency.

### Array Modifier (future)

* Pipeline: **RENDER**
* UI: **Generate**
* Visual duplication with configurable offsets (Blender Array-inspired).
* **Stack-sensitive**: when placed above Shake (or other procedural DATA modifiers),
  each duplicate should receive independent evaluation; when below Shake, copies
  share the shaken result from lower in the stack. See *Stack order and modifier
  interactions*.

### Custom Shaders Modifier (future research)

* Pipeline: **RENDER**
* UI: **Shaders / Extra**
* File-based and/or graph-based custom shaders for forms/limbs; Photon 2 is an
  inspiration for authoring workflow, not a code dependency.
* Deferred until the 3.0 render pipeline can support it safely with Iris/Sodium.

---

## Runtime Evaluation Flow

```mermaid
sequenceDiagram
    participant Base as Base Timeline
    participant Vars as Variable Tracks
    participant Form as Form Modifier Defaults
    participant Replay as Replay Modifier Keyframes
    participant Stack as Resolved Modifier Stack
    participant Render as Client Render Adapters

    Base->>Base: Evaluate base keyframes
    Vars->>Vars: Evaluate variable tracks
    Form->>Stack: Load modifier slots/defaults
    Replay->>Stack: Overlay replay-local parameter keyframes

    loop Each enabled modifier in stack order (top → bottom)
        Stack->>Stack: Filter by scope/selection
        alt DATA modifier
            Stack->>Stack: evaluate() updates running transform/pose and/or deltaBuffer
        else RENDER / instance modifier
            Stack->>Stack: evaluate() updates RenderModifierState / instances
            Stack->>Render: optional beforeRender hooks
        end
    end

    Stack->>Stack: Resolve final state from running pipeline + numeric context
    Render->>Render: Draw using final state + render graph
```

---

## Variables Timeline

The variables timeline is a new timeline panel alongside the existing timeline
group.

### Scopes

* **Local variables**: stored on the selected replay (`bbs.local.name`).
* **Global variables**: stored on the film (`bbs.global.name`).

UI toggles switch between local and global views. When no replay is selected,
local variables may be hidden/disabled while globals remain available.

### Naming

```text
bbs.local.name
bbs.global.name
```

Rules:

* Stable identifiers (no spaces / unsupported characters).
* UI labels may be prettier than stored IDs.
* Renaming should update references or warn about broken references.

### Variable types

**MVP**

* `float` (primary)
* `int` (optional companion numeric type)

**Future**

* `boolean`
* `texture` / link-like tracks (similar to form texture tracks)
* other typed tracks as needed

Until future types land, examples and presets should avoid implying boolean or
texture variables are already supported.

---

## Formula Parser Profiles

Prefer one shared engine with capability profiles.

### Modifier Math profile

*(Implemented as `mchorse.bbs_mod.modifiers.math.ModifierMathBuilder`; see the instances / variables / Trail blueprint, F0. Built-ins live under `var.*`; `random` and string functions are removed in favour of deterministic `rand` and `var.random`.)*

Allowed:

* `math.*`
* `bbs.local.*`, `bbs.global.*`
* current base/target component values
* modifier time/progress
* film/replay time
* Blockbench/MoLang-style form/limb queries when context supports them

### Camera Math clip profile

Allowed:

* existing camera math variables
* `math.*`
* film/global time
* `bbs.global.*`

Not allowed:

* form/limb-only Blockbench queries such as `q.anim_time`

---

## Compatibility

* Old films load without behavior changes when modifiers/variables are absent.
* Empty defaults apply when sections are missing.
* New serialized blocks (`modifiers`, `variables`, replay modifier keyframe
  maps, animation-state modifier keyframe maps) are written only when the user
  creates data for them.

---

## Dual Editing Surface — UI Layout (conceptual)

```
Form Editor → Modifiers
  [+ Add Modifier]
  1. Shake   enabled  scope=Limb   amount=0.5  speed=2.0
  2. Outline enabled  scope=Form   thickness=2.0

Modifier Timeline (selected replay)
  Track list (hover → [::][≡] icons)   Keyframes
  ☑ [::][≡] Shake                     ◆────◆────◆
  ☑ [::][≡] Shake (expanded)           ◆────◆────◆
      └ amount
      └ speed
  ☑ [::][≡] Outline                   ◆─────────◆
  Right-click track → Move up / Move down

Animation state editor (planned, form / model block)
  [ Base timeline | Modifiers timeline ]
  Same track list patterns as film when Modifiers mode is active
```

Window/layout visibility should include both Modifiers and Variables panels.
Film Modifiers timeline and animation-state Modifiers view share widgets where
possible (`UIAnimationStateEditor` + model block form editor).
Icon-only timeline tab redesign remains a separate 3.0 UI task.

---

## Pre-implementation status

**Ready to implement core skeleton (decided)**

| Area | Status |
|---|---|
| Asymmetric ownership (form stack + context stacks; replay/state keys) | Decided (4i) |
| Ownership transfer (promote / bake→form) | Decided (4j) |
| Film uses `FILM_REPLAY` only; states use `ANIMATION_STATE` off-film | **Decided (option B)** |
| Mirrored empty tracks; defaults from form when no keys | Decided |
| Stack order, single pass, interaction examples | Decided |
| Pipeline vs UI categories, menus (camera-style), compatibility matrix | Decided |
| `LimbTargetRequirement`, `limbsWithGeometry` rules (.bbs.json; future BOBJ per-bone) | Decided |
| Rig tree: checkable limb + red tooltip when no geometry | Decided |
| Boolean modifier params: hold between keys | Decided |
| Variables MVP numeric; boolean variable tracks deferred | Decided |
| Domain/client descriptor split, addon registration shape | Decided |

**Still open (can land during/after core without blocking registry + evaluate loop)**

* Per-instance evaluation API on `ModifierContext` (Array + procedural).
* Exact **serialization** package for replay vs `AnimationState` modifier key maps (reuse `FormProperties` pattern vs new `ModifierKeyframeMaps` type).
* Scale modifier semantics (add / multiply / offset-from-identity).
* Track fold default / companion fold policy polish (see fold-unify blueprint).
* `FORM_DEFAULTS` optional scrub preview in form-only Modifiers UI.
* Illusions migration priority; Custom Shaders deferred.
* Variable rename propagation; add-modifier picker tabs vs scroll-only categories.
* **Future:** animation states affecting film playback (properties + modifiers together).

**Suggested core implementation order (3.0)**

Detailed package/class map, persistence paths, and PR slices **M1–M6**:
[modifiers-core-blueprint.md](modifiers-core-blueprint.md).

Summary:

1. Domain: `Modifier`, `ModifierStack`, `ModifierContext`, `ModifierKeyframeResolver`.
2. Registry + Shake reference type + `FormCapabilities` / `evaluateCompatibility`.
3. `ModifierKeyframeMaps` on `Replay` (film path).
4. Client: `UIModifierStackPanel` + `UIModifiersTimelinePanel` (mirrored empty tracks).
5. Playback hook: `ModifierEvaluator` + `FILM_REPLAY` only.
6. Animation state maps + state editor UI (post-skeleton).
7. First `RENDER` modifier (Outline) after DATA path is stable.

---

## Open Design Questions

* Per-instance evaluation API on `ModifierContext` (index, count, seed) for
  Array + procedural modifiers.
* Exact scale overlay semantics (add / multiply / offset-from-identity).
* Whether unfolded parent track always binds to `envelope` or `enabled`.
* Keybind shortcuts for move track up/down (optional; context menu + drag are v1).
* Whether add-modifier picker uses tabs like camera clips or scrollable category
  sections only.
* Per-modifier menu accent colors for addons (palette guidelines).
* Animation state editor: exact Base / Modifiers switch control and layout dock.
* Serialization shape for modifier keyframes on `AnimationState` vs shared type.
* `FORM_DEFAULTS` scrub preview in form editor (optional mini-timeline).
* Remapper modifier details (value remap curve UI, target binding).
* Whether Illusions migration is a hard goal for modifiers v1 or later.
* Variable rename propagation UX.
* Custom shader authoring model (files vs graphs) and Iris interaction.

---

## Summary

The Modifiers and Variables systems for BBS 3.0 are a non-destructive runtime
overlay with a hybrid ownership model:

* Forms own modifier slots and static defaults (editable outside the film).
* Replays own film modifier keyframe animation; **animation states** own
  state-local modifier keyframes (planned editor parity with film Modifiers timeline).
* Scopes are Form / Limb / BodyPart only (no Replay-root scope).
* Pipeline categories (`DATA` / `RENDER` / `EXTRA`) are separate from UI
  categories (Transform, Deform, Appearance, Timing/Value, Generate,
  Shaders/Extra).
* Domain/client descriptor split enables addon modifiers without breaking
  Domain/Adapter rules.
* Variables start as numeric (`float` / optionally `int`) with
  `bbs.local.*` / `bbs.global.*` namespaces.
* Compact track mode is the default; expanded mode nests per-parameter tracks,
  switched via a **hover-only icon** left of the track title (with drag handle).
* Stack order is Blender-like: drag reorder, context **move up/down**, and form
  editor list; order-dependent modifier interactions are documented per type.
* Boolean modifier parameters use **hold** keyframe semantics like other boolean
  tracks; variables timeline booleans remain future scope.
* Add-modifier menus mirror **camera clip** context UI (categories, color bar +
  gradient); incompatible form types show **disabled** rows with red tooltips.
* `IModifierType.evaluateCompatibility(FormCapabilities)` gates the picker (form
  type + LIMB requires rig and/or body parts under the hybrid Limb tree).
* **One keyframe context per pass**; **film = `FILM_REPLAY` only** (option B,
  aligned with animation states not driving film today); state maps for model
  block / state editor; empty channels → form defaults.
* Film/state timelines **mirror** the form stack as tracks (empty until keyed);
  **Add modifier** from the timeline context menu (camera/curve-clip style) also
  appends to `contextModifiers` (4i); form editor Add still grows `Form.modifiers`.
* `LimbTargetRequirement` separates bone-only vs mesh-based LIMB modifiers.

This keeps the original intent (procedural, reusable, centralized control) while
remaining compatible with existing timelines and 3.0 architecture rules.
