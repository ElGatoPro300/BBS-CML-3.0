# How to add a new Modifier (prototype)

> **Status:** Living document. The Modifiers API is not fully implemented in 3.0 yet;
> treat this file as a **planning and authoring checklist**. Update it when the
> registry, evaluation pipeline, or timeline UI land and reveal new constraints.
>
> **Architecture reference (source of truth):**
> [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md)  
> **Core skeleton (packages / PR order):**
> [modifiers-core-blueprint.md](modifiers-core-blueprint.md)  
> **Replay / Properties scope (product how-to):**
> [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md)  
> **Limb scope (form tree, target ids, ancestors):**
> [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md)  
> **Clip workspace / `CLIP` scope (Landed C0–C5):**
> [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md) ·
> [modifiers-clip-workspace-blueprint.md](modifiers-clip-workspace-blueprint.md)  
> **A modifier that changes the shape of a form (Deform):**
> [how-to-geometry-modifier.md](how-to-geometry-modifier.md)

This guide is for **core contributors and addon authors** who want to introduce a
new modifier type: data model, evaluation behavior, editor UI, and (when needed)
client rendering hooks.

---

## Before you start

1. Read [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md)
   end-to-end (ownership, scopes, stack order, pipeline vs UI categories).
2. Confirm the feature belongs in the **modifier stack**, not elsewhere:

| Need | Prefer |
|---|---|
| One-off camera path / effect for the film | **Clip** ([how-to-clip](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/how-to-clip.md) in 2.2; 3.0 equivalent TBD) |
| Persistent visual identity of a form asset | **Form property** or form editor field |
| Procedural overlay on evaluated pose/transform/render, stackable & reorderable | **Modifier** |
| Film-wide or replay-local scalar driver for formulas | **Variables timeline** (same architecture doc) |
| Procedural overlay keyed to a **form animation state** (model block / form editor) | **Modifier** keyframes on `AnimationState` (planned; see architecture doc) |

3. Complete a short **feasibility note** (see below) and share it with the team
   **before** large implementations.

---

## Feasibility and difficulty (required for new proposals)

Every new modifier idea should include an explicit assessment so users and
maintainers know what they are signing up for. Use this in design threads, issues,
or PR descriptions.

### Difficulty tiers (indicative)

| Tier | Meaning | Typical effort |
|---|---|---|
| **S — Simple** | DATA-only, single scope, sequential local transform compose and/or additive numeric deltas, no instance fork, standard keyframes | Small; mirrors Translate / Shake-style modifiers |
| **M — Moderate** | Multiple scopes or component masks, formulas (Math profile), fold package / multi-track | Medium; extra UI + parser context |
| **L — Large** | RENDER integration, compositing, Iris/Sodium constraints, per-instance evaluation | Large; adapter-heavy, shader/offscreen passes |
| **R — Research / deferred** | Depends on unfinished pipeline (custom shaders, deep mesh deform) | Spike first; may be blocked |

Tiers are **not** a promise of schedule; they flag risk and review depth.

### Feasibility checklist (answer in plain language)

Copy this block into your proposal and fill it in:

```markdown
### Modifier proposal: <Name>

- **Capabilities** it will implement: pose (`IPoseModifier`), channel (`IChannelModifier`), per-copy draw (`ICopyModifier`), or none (a driver such as Variables)
- **UI category:** Transform | Deform | Appearance | Timing/Value | Generate | Shaders/Extra
- **Difficulty tier:** S | M | L | R
- **Supported scopes:** FORM | LIMB | REPLAY | CLIP (list which; REPLAY = film Replay / form Properties; CLIP = film Clip-modifiers workspace)
- **Clip workspace:** default on if REPLAY supported — set `supportsClipModifiers() == false` only for documented exceptions
- **Compatible form types:** all | list form type ids (empty set = all)
- **Scopes vs form:** will `S ∩ A` be non-empty (LIMB needs rig/bones, BODY_PART needs parts)?
- **Limb requirement:** `BONE_TRANSFORM` vs `LIMB_WITH_GEOMETRY` for LIMB scope
- **Animatable types:** float/int channels; boolean params (hold keyframes) if any
- **Stack behavior:** What it reads/writes in ModifierContext; order-sensitive pairs (e.g. vs Array)
- **Instance-aware:** yes/no — if yes, how instance index affects evaluation
- **Order:** what the modifier does when it is evaluated **before** and **after** a generator (a Trail): the time each side is evaluated at, the frame each side is applied in, and every path that does not walk the ordered stack (see *Decide the order when you design the modifier*)
- **Rules and variables:** which of its animatable parameters make sense to drive from a Variables rule (every id of `getAnimatableParams()` is a rule target with no declaration), which **instance variables** it should declare (writable per-instance values, only for generators) and which **context variables** (read-only facts), what a rule cannot reach (a color is four float channels, a packed color needs a declared variable), and how a Limb scope reads its set (through `ModifierTargetWeights#resolve`, or rules and keyed per-limb weights are ignored)
- **Technical risks:** rendering (Iris), performance, export, multiplayer sync, etc.
- **Blocked on:** (API gaps, ModifierContext fields, renderer hooks — or "none")
- **MVP vs stretch:** what ships first vs later
```

### Common limitation patterns

| Situation | Often means |
|---|---|
| Needs **world-space** replay root motion | Not a modifier scope in v1; use replay tracks + Math on **FORM** transform |
| Must **replace** base keyframes silently | The **Replace** modifier does it, never silently: it is a layer in the stack (its envelope mixes from the base to its value, a Math after it adds to the result) and it writes nothing to the keys. Anything else: the explicit "bake" feature |
| **Duplicates** geometry or draw calls | Likely **RENDER** + instance list in context (Array-like); tier **L** |
| **Screen-space** effect on final pixels | RENDER + compositing; test with and without Iris |
| **Deforms mesh** beyond transform deltas | May need deform pipeline or tier **R** (Twisted-class) |
| **Runs only in editor** | Still evaluate at playback unless `enabled` is false; do not fork a second system |
| **Addon** needs private GL | Keep GL in `IModifierRenderer`; domain stays pure |

If **Blocked on** is non-empty, say whether the modifier can ship partially (e.g.
DATA-only first) or should wait.

---

## Authoring contract (document per modifier type)

Each registered `IModifierType` should have a short spec (wiki section, PR, or
comment in the type class) covering:

1. **Identity:** `getId()`, display name keys, icon.
2. **Capabilities and UI category:** which of `IPoseModifier` / `IChannelModifier` / `ICopyModifier` it implements, and the UI category id.
3. **Scopes and targets:** `getSupportedScopes()` — public scopes are **FORM**,
   **LIMB**, opt-in **REPLAY**, and opt-in **CLIP** (planned).
   - **REPLAY** — UI label **Replay** on film/state, **Properties** on the form
     editor; ordered channel/value bindings — see
     [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md).
   - **CLIP** — film **Clip modifiers** workspace only (no scope button); same
     overlay contract as Replay via a **shared helper**, bindings reference
     **camera clip id** + embed track — see
     [how-to-modifier-clip-overlay.md](how-to-modifier-clip-overlay.md).
   - Nested body parts / bones are LIMB targets; legacy `body_part` → LIMB.
   - **Clip opt-in default:** `supportsClipModifiers()` defaults to
     `supportsScope(REPLAY)`. Override to `false` for exceptions. Do **not** put
     `CLIP` in `getSupportedScopes()` (that list drives the Form/Limb/Replay
     cycle); the Clip workspace host sets scope `CLIP` when adding instances.
   Engine Form/Limb playback uses StructuralWalk (`ModifierPosePlayback`);
   addons do not call that API — they register an `IModifierType` and write
   through evaluate / compose helpers.
4. **Compatibility:** `getCompatibleFormTypeIds()` + `evaluateCompatibility(FormCapabilities)`; tooltip keys for rig/scope failures.
5. **Evaluation:** what each capability method it implements does (`applyPose`, the channel deltas, `applyToCopy`), and what state it writes to.
6. **Composition:** sequential local transform compose vs additive numeric
   `deltaBuffer` vs multiply vs render-state only; non-commutative pairs.
   Procedural types (Shake) bind sample phase to **stack index** (auto desync)
   plus an author **Phase** param and optional limb/binding extras — see
   [how-to-modifier-shake-phase.md](how-to-modifier-shake-phase.md).
7. **Stack examples:** at least two orderings when behavior changes (e.g. Shake→Array vs Array→Shake).
8. **Keyframes:** which parameters are animatable; booleans use **hold** until next keyframe. `enabled` is the package row: list it in
   `getAnimatableParams()` but **override `getDopeTrackParams()` without it**, or it becomes a child row too and the column sync breaks
   (`tools/check_modifier_type_contract.py` fails for it, and checks the other lists the same way for every built-in type).
9. **Defaults:** form-level static defaults; replay starts without keyframes until animated.
10. **Compatibility:** old films without this modifier; missing fields → safe defaults.
11. **Menu presentation:** `getMenuAccentColor()`; picker shows disabled row + red tooltip when form type mismatches.
12. **Exposed variables (required from now on):** list every variable the modifier
    exposes, in two kinds, each with name, value type, default and a one-line
    description (localized keys):
    - **Context (read-only):** facts the system or the type provides (e.g.
      `index`, `count`, `t` for a generator).
    - **Instance (writable):** per-instance values a Variables rule may override
      (e.g. a Trail copy's opacity, delay, offset, shadow).

    They are registered with the type (`IModifierType#getExposedVariables()`, plus
    `ExposedVariableRegistry` for later additions and addons) and
    must appear in the **"?" catalog** of the modifier's parent-keyframe UI
    (bottom-right icon; it must not cover selectable controls), so users can see
    what each variable does. Think about them while designing the modifier: the
    basic parameters are the visible defaults, the exposed variables are how
    advanced users customise the rest. See
    [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md).

    **Every value a rule or a formula can reach is a declared variable**, so the
    catalog lists it (enforced by `tools/check_modifier_type_contract.py`):

    | What the modifier has | What it declares |
    |---|---|
    | Each animatable parameter (`getAnimatableParams()`), `enabled` and `envelope` included | A variable with the parameter's id (the id a rule writes to) |
    | A per-target parameter (`getPerTargetParams()`) | A parameter of a family `limb.<bone>.<param>` (`getVariableFamilies()`); the per-binding extras of a REPLAY-scope type come from its bindings |
    | A component mask (`getComponentMaskOptions`) | `mask.<component>` for each component |
    | The REPLAY scope | `weight.form`, `weight.limb`, `weight.replay` |
    | A Limb scope | Nothing more: the bone set is the rule target `targets` |

    Ids, what each one changes and how a rule combines with the keyed value (the
    keyed value is the base, `Set` replaces it, `Add` and the others change it,
    weights stay between 0 and 1): see `ModifierTargetOverrides` and the plan
    "every parameter of a modifier is a listed variable" in the blueprint. A
    variable's name and description (and a family's title) need a string in
    `en_us.json`, and in the other 21 languages with the rest of the change; a
    parameter may reuse the label its panel already shows as its name. A variable
    that is also a keyable parameter is one target, not two. The Variables modifier is
    the exception that proves the rule: the variables it declares are per instance and
    listed in its own panel, so its catalog says so and lists only `enabled`.

    **Three levels of variables:**

    | Level | Who can read it |
    |---|---|
    | Local (default) | Only the Variables modifier that declares it |
    | Published in the stack | Any modifier / rule / expression of the same host (one evaluated form); never shared between entities |
    | Shared / global (timeline of variables) | Several hosts; integrates later |

---

## Implementation outline (expected 3.0 shape)

Exact package names may change as 3.0 lands; layers must not.

### 1. Domain — modifier data + evaluation

```text
MyModifier extends Modifier (ValueGroup)
  ├─ targetFilter, enabled, envelope (inherited)
  ├─ Value* fields for parameters (serialization via Value system)
  └─ capability methods (below)      // no Minecraft / UI imports
```

```text
MyModifierType implements IModifierType
  ├─ getId(), getUiCategoryId()
  ├─ getSupportedScopes(), getSupportedTargetTypes()
  └─ createInstance()
```

**Rules:**

* No `net.minecraft.*`, Iris, Sodium, or UI imports in domain classes.
* A modifier takes part by **implementing capabilities** (next section), never by
  being listed in a walk: the pose walk, the channel overlays and the copy
  renderer iterate the stack in **stack order** and call whatever implements
  the capability. Do not add an `instanceof MyModifier` to any of them.
* **What a modifier needs to know about the others is answered by the core**, in
  one place each. Ask there; never work it out again:

| Question | Who answers (`modifiers/runtime`) |
|---|---|
| Which modifiers reach a form, and in what order | `ModifierStackWalk` (the walk), over `ModifierHostStacks` (ancestors, the form, the context stack) |
| At which tick a modifier reads its keys | `ModifierClock`: the generator, the rule on `time`, the modifiers that change the time |
| At which tick a value of the form is read | `ModifierTimeline`, with a `TimeTarget` that says what is read |
| Whether it runs | `ModifierGate`: its eye, the one of its folder, `enabled` with its keys and rules |
| How strong it is | `Modifier#strengthAt(env)`: the envelope and the fade of the animation state |
| How strong it is on the form, a body part or a bone | `PoseReach` |
| What it leaves in a table of the form | `ModifierCapabilities`, read with `ModifierFrameTables` |

Register on common: `ModifierRegistry.register(new MyModifierType());`

### 1b. Domain — capabilities (how a modifier takes part)

All in `mchorse.bbs_mod.modifiers.effects`; a modifier implements any subset:

| Capability | Method | Use it to |
|---|---|---|
| `IPoseModifier` | `applyPose(PoseTarget, ModifierEnv)` | Move a form, a body part or the bones of a model (the Shake). |
| `IChannelModifier` | `overlayFormProperties`, `replayTrackDelta` / `applyReplayTrack`, `clipTrackDelta` / `applyClipTrack` (the delta defaults to nothing; the `apply...` default is `value + delta`) | Add to form properties, or **fold** a replay track or a clip channel through the stack (an addition implements the delta, a modifier that sets or mixes the value implements `apply...`: Math, Replace). |
| `ICopyModifier` | `applyToCopy(InstanceDrawState, ModifierEnv)` | Change how each copy of a generator (a Trail) is drawn. |
| `ITimeModifier` | `coversTime(TimeTarget, ModifierEnv)`, `applyTime(float, ModifierEnv)`, `timeLag(ModifierEnv)` | Change the time that what comes after it is read at (the Step). |

* **Capabilities that collect into a per-form table** (`IColorModifier`, `IGlintModifier`, `IMaterialModifier`, `IOutlineModifier`,
  `IOutlineGeometryModifier`, `IRopeModifier`, `IParticleEffectsModifier`, `IGeometryModifier`, `IMotionLinesModifier`) are gathered by **one walk** per form and arming in each frame (`ModifierCapabilityCollect`), and every draw
  reads the result through `ModifierFrameTables` (client). A new capability of that kind keeps its interface, its target and its table in
  **its own package** and registers them with `ModifierCapabilities#register`; its draws read `ModifierFrameTables.of(form).get(...)`. It does not
  touch the core, nor add a walk of its own nor a resolver of its own. The Variables rules are prepared once
  per arming and frame (`ModifierRuleHost#prepareForFrame`) and reused by the pose walk and the capability walk.
* **Hooks instead of `instanceof` in consumers:** `Modifier#sync(List)` (read the other modifiers of the host before a walk),
  `Modifier#configureForForm(Form)` (defaults for the form the editor adds it to), `Modifier#appendTrackShape(StringBuilder)` (what
  besides its parameters gives it timeline tracks), `IModifierType#hasActionsTrack()` / `#hasVariableTracks()` (extra track kinds),
  and for colour effects `ColorModifier#shaderKind()` / `#isNeutral()`.
* **Reading parameters:** inside a modifier use `keyedFloat`, `keyedFlag`, `keyedLink`, `keyedBlend` and `keyedColor` of `Modifier`
  (they apply the keys and the Variables rules); a colour kept as four `color_*` floats goes through `ModifierColor`; a table
  capability with an animatable scope uses `ModifierScopeSplit`; variables named by a lang prefix use `ExposedVariable#prefixed`;
  a generator extends `GeneratorModifier`.

* `ModifierEnv` is what the modifier is given, already resolved for it: **its own
  tick** (stack position and generator timing applied), where its keys live
  (`keyContext`, `maps`), the **instance** of the copy it runs for, and the rule
  overrides (`overrides()`). Read nothing else from the caller.
* `InstanceDrawState` is the draw state of one copy. Write only **your own
  contribution**; it composes by fixed rules (opacity and tint multiply,
  translations add, rotations add and scales multiply around the pivot, bone
  deltas compose per bone, the shadow is on if anyone asks, the body parts are
  left out if anyone asks). Never look at what another modifier wrote. A draw
  step the renderer must run (a shader pass) goes through `addEffect`.
* **Whether the modifier is on is not your business:** the walk asks `ModifierGate`
  (the eye, the one of the folder, `enabled` with its keys and rules) and does not
  call a modifier that is off. Ask it yourself only to read your keys at **another**
  tick than the one you were given. The envelope and the scope are yours: check them
  inside the method.
  Read the envelope with `Modifier#strengthAt(env)`: it has the fade of the animation state in it. A pose modifier asks `PoseReach` how strong it
  is on the form, on a body part and on each bone, and keeps only its maths. A modifier that writes in a table of the form (colors, outlines)
  walks `LimbReach#parts`: the limbs in groups with the weight of each, so a limb that is keyed in comes in little by little. `LimbReach#of`
  is only for what a limb has or has not (a place that gives particles off, a rope).
  Honour `envelope` only if you declare it with `IModifierType#supportsEnvelope()`; the inspector shows the Envelope row only for those
  types (see "the Envelope control that most types ignore" in the Trail blueprint).
* Order is the contract: two effects that do not commute (a scale before a
  rotation) depend on the stack order, as in Blender.
* An `ICopyModifier` is evaluated for the copies, not for the original form.

### 2. Domain — keyframes (when parameters animate)

* Expose animatable parameters through the same keyframe channel model as other
  replay modifier tracks (details TBD when replay modifier maps exist).
* Register `IKeyframeFactory` (or successor API) per animatable type if not
  already covered by generic float factories.

### 3. Client — editor

```text
MyModifierClientDescriptor implements IModifierClientDescriptor
  ├─ IKey labels, Icon, getMenuAccentColor(), getIncompatibilityTooltip()
  └─ wires UIMyModifierPanel (scope tree, component masks, formula fields)
```

* All user-visible strings: `IKey` / `UIKeys` + localization JSON.
* Reuse rig mini-tree patterns from architecture doc for LIMB scope; REPLAY
  bindings use the shared binding list chrome (not the limb tree).
* **Add modifier** picker: shared component with Modifiers timeline; category
  groups + `ColorfulContextAction`-style rows (see architecture doc).
* Register boolean keyframe factories for any animatable `ValueBoolean` fields.

Register: `ModifierClientRegistry.register(...)`

### 4. Client — rendering (only for effects that need a draw pass)

Most per-copy effects need no renderer code: they write the draw state
(`ICopyModifier`) and the shared `CopyRenderer` draws it. Only an effect that
needs its own pass (a shader, an offscreen step) asks for it with
`InstanceDrawState#addEffect`; the renderer that knows that effect runs it
(`FormRenderingContext#drawEffects`). Nothing is registered per type for this.

Follow Iris/shadow constraints (see 2.2 [rendering-iris](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/rendering-iris.md) until 3.0 documents its own pass).

### 5. Addons

Mirror Forms/Clips:

* Common: register `IModifierType` from `BBSAddon` (or 3.0 equivalent).
* Client: register descriptor + optional renderer from `BBSClientAddon`.
* Do not require mixins for standard modifiers.

---

## Timeline UI expectations (implementers)

When wiring tracks, respect the architecture doc:

* Stack order = track list order (**top → bottom** evaluation, as in Blender: index 0, the top row, runs first; "Move up" makes a modifier run earlier).
* Reorder: drag handle, context **move track up/down**, form editor list.
* Per track: hover-only **drag** handle; **fold chevron** for package vs nested tracks
  ([modifiers-track-fold-unify-blueprint.md](modifiers-track-fold-unify-blueprint.md)).
* Film Modifiers timeline has **workspace categories** (planned): **Replay
  modifiers** (per selected replay) vs **Clip modifiers** (film-owned stack).
  Form editor holds slots + static defaults (Properties = REPLAY scope).

* **The parent row is the `enabled` channel — for every modifier.** A modifier
  group on the timeline is a *column* per tick: the parent key (`enabled`, a
  stepped boolean) plus the child tracks from `IModifierType#getDopeTrackParams()`
  at that tick. Folded or expanded, the parent row is always `enabled`; it never
  stands in for a child track. Rules that follow:
  * **Never back the folded row with a child** (`amount`, `envelope`, …). A child
    key can be deleted on its own while the column still exists, and the folded
    row would lose it. There is deliberately no "compact param".
  * **A parent key with no children is valid** (e.g. only an on/off change).
    Parents are created for every child key (`ensureParentAt`) and are not
    cleaned up when their children go away.
  * **Deleting the parent key deletes the column** (all child keys at that tick
    and the shared scope / mask / target companions); deleting a child only
    removes that child. Moving the parent moves the column.
  * **Children keep their own interpolation.** The parent key is a boolean step,
    so its interpolation has no effect on `amount`, `speed`, `phase` or
    `envelope`.
  * **`envelope`** (every `Modifier` has one) goes **last** in
    `getDopeTrackParams()`: it is a normal child track, rarely edited, with its
    own interpolation. Shake is the reference (`amount`, `speed`, `phase`,
    `envelope`).
  * Editing a value from the inspector with the group folded writes the child
    key at the playhead (created on demand; Ctrl+click seeds the interpolated
    value at that tick). Nothing is written just by folding or unfolding.
* **What the side panel shows for a selected key.** With the group unfolded, a
  key of a child track (a member of `getDopeTrackParams()`) shows **only the
  editor of that key**; the full panel of the modifier is for the `enabled` key
  and for a folded group. The setting `modifiers.parent_inspector_on_tracks`
  (off by default) adds the full panel under the key editor for every child
  track of every modifier, so a new type needs nothing for it, but its panel
  has to hold a control for each of its `getDopeTrackParams()`. Tracks that
  are not parameters (masks, scopes, targets, replay, pose, texture and block
  tracks) are always editor-only, whatever the setting. Whether a group starts
  folded is decided in one place, `ModifierKeyframeSheetBuilder.foldedByDefault`
  (unfolded for types with pose, texture or action tracks): the rows and the
  side panel both read it, so never test the fold state with another default.
  When the full panel is up, the row of each control whose track holds the
  selected key is washed in the primary color, and a lighter wash follows the
  track under the mouse (`ModifierKeyMarkers`, through `isSelected` /
  `isHovered` of the sink). It works from the parameters a control registers
  (`wireAnimatableTrackpad`, `keyedParams`), so register every control that
  writes a track.

UI-only work does not change domain `evaluate()` semantics.

### Clip workspace note (Landed)

* Do not persist clip-modifier stacks on `Replay` — they belong on **Film**.
* Do not confuse CLIP overlays with `camera.clips.modifiers` CameraClip types
  (DollyZoom, etc.); those are a separate system unless a clip later exposes
  embed + numeric tracks as binding **targets** only.
* Delete clip → orphan red (no auto-scrub); copy/breakdown clears `Clip.uid`.

---

## Step-by-step checklist (PR-ready)

### Planning

- [ ] Feasibility block filled (tier, risks, blocked-on).
- [ ] Architecture doc read; scopes and stack examples written.
- [ ] Searched for existing helpers (`*Utils`, shake/math/outline precedents) — extend, do not duplicate.

### Domain

- [ ] `MyModifier` + `Value*` fields; serializes with form/replay data model.
- [ ] Each capability method respects `envelope` and `ModifierTargetFilter` (`enabled` and `muted` are asked by the walk, `ModifierGate`).
- [ ] Dope tracks list `envelope` last; the folded parent row is `enabled` (see *Timeline UI expectations*).
- [ ] Stack order documented with 2+ examples if non-commutative.
- [ ] `getDopeTrackParams()` overridden when `enabled` is in `getAnimatableParams()` (the package row must not also be a child row; Shake and Variables do it).
- [ ] An enum instance variable has a label for each option, `<name key>.<option>` in every language (the rule editor shows them; `ModifierTypeContractCheck` looks for them in `en_us.json`).
- [ ] Envelope decided: the type either honours `envelope` (`supportsEnvelope() == true`, listed as animatable and as a child row) or keeps the default `false`, and the inspector then shows no Envelope row. `ModifierTypeContractCheck` checks both.
- [ ] Order decided: time and frame before and after a generator, and no path that ignores the order (or the gap is listed in the notes).
- [ ] No forbidden imports in domain.

### Client

- [ ] `UIModifierPanel` (or embedded sub-panel) with `IKey` labels.
- [ ] Formula fields use correct parser profile (Modifier Math vs camera-only).
- [ ] Descriptor registered on client.

### Render (if the effect needs its own draw pass)

- [ ] Render layer role decided (`NONE`, `EFFECT`, `SOURCE`, `BOTH`) and the checklist of *Render layers* answered; the effect reads its filtered table per element.
- [ ] Renderer registered; tested shaders on/off.
- [ ] No mutable static render state; parameters via context/state objects.

### QA

- [ ] `./gradlew runClient` — form editor defaults + film replay keyframes.
- [ ] Reorder tracks; confirm visual/behavior change when order matters.
- [ ] Fold package vs unfolded multi-track for animatable params.
- [ ] Old film/replay without modifier: no behavior change.
- [ ] Export/preview if the modifier affects pixels (copy state or a draw effect).
- [ ] `Ctrl+Z` / `Ctrl+Y` after every action of the panel and of its tracks (see *One action, one undo step*).

---

## One action, one undo step (rule)

Whatever the user does in a modifier is **one step of undo and redo**, and undoing it leaves everything as it was before.

- A single write (button, toggle, choice) through `ModifierAnimatableSink` is already one step; a value of the modifier itself is changed with `preNotify` / `postNotify` (`BaseValue.edit`).
- **Several values written by one action** (the channels of a color, the three of a position) go between `beginEdit()` and `endEdit()`.
- **A drag** is one step from the press to the release: `wireAnimatableTrackpad` does it for trackpads, `UIColorPicker#gesture` for color pickers, `UIGradientBar#dragStarted` / `dragEnded` for gradients. A control of your own offers the same pair and also ends it if it is removed in the middle of a drag, or the edit is left open.
- Anything worked out from the film and kept (a cache) is dropped when the film notifies, which undo does too.

## A tip on every option (found with the Outline series)

Every option of a modifier panel (toggle, trackpad, color, circulate, button that changes a value) gets a **tooltip** (`.tooltip(IKey)`) that says what it does in one or two sentences, in the same change that adds the option. The only exceptions are the very obvious ones (a "Remove" button, a plain "Color" picker with nothing special about it).

- Keep the tips in a `KeyCollection` of `UIKeys` (`new KeyCollection("bbs.ui.forms.editors.modifiers.<type>.tip.^")`, used as `UIKeys.X_TIP.get("id")`), one entry per option id, so the option and its tip are found together.
- An option that **depends on the shader pack** (or on anything else that changes its result) has a leading `* ` in its label and the tip says what changes. This is the convention of the Enchant Glint.
- The tips are translated like any other string (see the localization rule of `AGENTS.md`).
- Review: `grep -L "\.tooltip(" UI*ModifierPanel.java` is not enough (a panel can have some tips and not all); compare the controls of the panel with its tips.

## Group the parameters of the panel (rule)

From now on, a type with several parameters that belong to **different categories or uses** shows them in **titled foldable groups**, never as one long column.

- Use `UIModifierSections.section("<type>.<group>", title, expanded, rows...)`: the shared look, with the open or closed state remembered per id.
- Group by what the user is doing (for example *Transition*, *Flash and glow*, *Wave origin*), not by the type of the control. Open the groups needed for first use; leave the optional ones closed.
- A single option, or what the type inherits from a simpler one, may stay outside the groups.
- Titles are localization keys in every language (`...<type>.section.<group>`).
- Rows that appear and disappear are rebuilt inside their section (a hidden row keeps its room), only when what they show changes, and then `relayoutInspectorKeepingScroll()`.
- Examples: `UIArrayModifierPanel`, `UITrailModifierPanel`, `UITransitionTextureModifierPanel`.

## Inspector widgets of a modifier panel (found with the inspector UI series)

The particle editor patterns adopted in [modifier-inspector-ui-blueprint.md](modifier-inspector-ui-blueprint.md); a new panel uses them from the start.

- **Short choices are icon strips.** A choice of up to four options, each with an icon that means it, is a `UIModifierChoiceStrip` (`option(Icon, IKey)`), in `UI.labelRow` like any value. It replaces a `UICirculate` as it is (same value and callback, the panel keeps its own write) and its `.tooltip(...)` becomes the description under every option. Long or abstract lists (blend modes, PBR formats) stay `UICirculate`.
- **Axes are colored.** Every X / Y / Z triple goes through `ModifierAxisFields.tint(x, y, z)` (red, green, blue). Do not set `textbox.setColor` by hand.
- **Rows follow the mode.** Keep a reference to each row and lay the section out with `ModifierModeRows` (one per panel): `layout(section, order, shown)` **leaves out** rows a **stored** mode does not use (it says whether anything changed; relayout only then), `dim(true, rows...)` greys the label of rows a **keyed** mode does not use, which stay editable and keep their place. A whole section goes through `showsTypeControl(UIElement)` and `remountTypeControls()`.
- **Sections stay short.** About seven rows at most; split by what the user is doing (see "Group the parameters of the panel").
- **Formulas are colored.** A keyed trackpad wired with `wireAnimatableTrackpad` already gets the `ModifierFormulaHighlighter`; a formula field is a `UIFormulaBox`. Nothing to add.
- **Say what each keyed control writes.** Trackpads wired with `wireAnimatableTrackpad` are known; every other keyed control (toggle, color, keyed choice, texture picker) is registered with `keyedParams(control, params...)`, so its section is marked when it has keys in a timeline. Do it in the helper that builds the control when there is one.

## Reference difficulty notes (catalog sketch)

Use as **starting labels**; revise when implementation proves otherwise.

| Modifier (from architecture doc) | Tier | Notes |
|---|---|---|
| Translate / Rotate / Scale | S–M | Scale semantics (add vs multiply) still open |
| Shake | S–M | Procedural noise; component mask |
| Math / Replace | M (implemented) | One formula (one to three values, x y z) added to or replacing the base values; see [math-replace-modifiers-blueprint.md](math-replace-modifiers-blueprint.md) |
| Sound | M (implemented) | Adds how loud the film sounds, for each axis; shares `AxisModifier` with Math and Replace. The loudness comes from the film variables of `ModifierEnv` |
| Sequencer / Stepped | M | Parser context + keyframe channels |
| Remapper | M | Curve UI; inspired by camera Remapper clip (that clip remaps **time**, not values: the modifier that sets values is Replace) |
| Outline | L | RENDER compositing |
| Array | L | Instance list; order vs Shake |
| Twisted | R | Deform beyond deltas |
| Custom Shaders | R | Blocked on render pipeline + Iris |
| Illusions (migration) | L | Migration from legacy track |

---

## Anti-patterns

* Putting Minecraft or OpenGL calls inside a capability method (the domain stays pure; drawing is the renderer's).
* Adding an `instanceof` of your modifier to a walk or an adapter instead of implementing the capability.
* Reading another modifier's output from the state instead of writing your own contribution.
* Assuming all modifiers run in a DATA-then-RENDER batch (breaks Blender-like order).
* Hardcoding English in timeline or panels.
* Raw fields without `Value` for persistent modifier parameters.
* New modifier that duplicates a **clip** or **form property** without stack benefit.
* Skipping feasibility tier — surprises maintainers at review time.
* Writing the state of the engine (the position or angles of an entity) every frame **whether or not the modifier acts**: it freezes the
  animations that read that movement (walking) and overwrites whoever else drives it (the player controlling an actor). Write only what
  the modifier is bound to, and nothing when it is bound to nothing (see the fix "replays stopped walking" in the Trail blueprint).

---

## Drawing a modifier that repaints a form (routes found with the Enchant Glint)

A modifier that adds a **pass over the form** (an outline, a glow, a glint) has three routes in the code today; choose by how the form is drawn, never with an `instanceof` in a renderer beyond the one call that hands it the table of the frame:

| The form is drawn by | Route | Example |
|---|---|---|
| BBS, with a program and a mesh it builds (models, billboards, extruded, framebuffer) | A second draw after the colour passes, with an own program (and the program of the game when a shader pack is active), restricted to limbs through `ModelPoseSnapshot` or the bone filter of the VAO | `GlintModelPass` |
| Vanilla, through the shared `CustomVertexConsumerProvider` (items, blocks, structures, mobs, text, the equipment of a model) | Replay the same draw with `setLayerSubstitute` replacing every layer by a layer of yours, and dropping the ones that are not geometry (the vanilla glint, the shadow, the name tag) | `GlintVanillaPass` |
| Queued by the soft or No-shading draws | The pass is part of the draw that is queued, so it replays with the snapshot of the table taken at submit | `ModelFormDrawPipeline#meshDraw` |

Rules learned: a **replay must run inside the scope that makes the vertices valid** (a mob's animation scope) and **after the first draw was flushed**; a layer drawn by the render system later reads its parameters from a **render-scoped holder** (`GlintContext`), never from a field of the form; a depth test of **equal** limits a replay to what the first draw wrote (the transparent texels of a skin write none), where less-or-equal needs a mask by alpha; and a redraw must be kept out of every capture that reads drawn buffers (`RenderLayerMixin` skips the outline while `GlintContext.isActive()`). The full account, with its limits per form and shader pack, is in [enchant-glint-modifier-blueprint.md](enchant-glint-modifier-blueprint.md).

## A modifier that changes the time of other modifiers or values (found with the Step Interpolation)

A modifier that does not draw or add anything but **changes the time something is read at** (the Step Interpolation snaps it to a grid) needs three decisions, in this order:

1. **Which time it changes.** The stack order is the contract: what comes after it in the stack reads the changed time, what comes before reads the real one. The walks that loop over a stack (`ModifierStackWalk`, which the pose and the tables use, `ModifierReplayOverlay`, `ModifierClipOverlay`, `CopyRenderer`, `OverlayActionsApplier`) ask one clock (`ModifierClock`) for the tick of each modifier, so a new walk over a stack has to do the same or it will disagree with the others. The modifier implements `ITimeModifier` (what it covers, the time it gives, how far behind it can be) and `ModifierTimeline` runs it with the others; whoever reads a value asks the timeline with a `TimeTarget` and never looks for a type.
2. **Where the value comes from.** A **keyed** source (a replay, a clip, an animation state) is read again at the new time (`FormProperties.ChannelTick`, `ReplayKeyframes.ChannelTime`, `ModifierClipOverlay#trackTick`: the previous value is pinned to the current one so the render does not lerp it). A **live** source (a transformed player, an entity with a form, physics) has nothing to read again: hold the drawn value and refresh it when the changed time changes (`StepLiveHold`, state on the form renderer like the Trail's), swapping entity fields only for the draw and restoring them in a `finally`.
3. **What it targets without a scope per kind.** A union of groups (keyed switches), bindings (single channels, shown in every scope with `IModifierType#alwaysShowsBindings`, gated in one place by `ModifierBindingChrome`), and the bones or body parts of the Limb scope. The entity channels (`bodyYaw`, `x`...) are offered next to the form properties in the form editor with `IModifierType#getEntityChannelCandidates`. The whole account, with its limits, is in [step-interpolation-modifier-blueprint.md](step-interpolation-modifier-blueprint.md).

## Form parity rule: a modifier does the same on every form type (found with the mob forms)

**Rule.** A modifier must behave the same on every type of form (model, mob, billboard, extruded, block, structure, item, label): the same effect, the same holds of the Step Interpolation, the same Trail copies, the same opacity. The only accepted differences are **limitations of the system**, and each one is written in the table of limits of that modifier (its blueprint) with its reason. A renderer never gets its own version of the logic of a modifier: it calls the shared layer, and a missing piece is a gap to fill, not a feature of that form.

**Why.** The mob forms repeated, one after another, bugs the model forms had already fixed: no glint, no colour, the walk cycle and the head not held by a Step, the copies of a Trail without effects or without the stepped time. Every one came from a renderer that drew the form by its own route and did not ask the shared layer.

**Checklist for a modifier and for a new form renderer** (answer each in the PR; "not supported" is an answer only when it is in the table of limits):

1. **The table of the frame.** The renderer reads the effect table from the playback frame of the form for this draw (`GlintModifierPlans#tableOf`, `ColorModifierPlans#planOf`), never from a field, and a draw that is **queued** takes the table at submit.
2. **Every draw path.** The effect is drawn on each path the form has: opaque, translucent (sorted and depth first), queued (soft and No shading), the copies of a Trail, and it is **left out of picking** and of the shadow pass.
3. **Opacity.** The effect is faded by the opacity the form is drawn with, so a translucent copy shows a faded effect and an invisible one nothing.
4. **Trail copies.** A copy reads its own frame (`CopyAdapters.ShiftedFrames`) and its own baked state; it is generated at the time the stack of Steps gives (the film and the live path agree: `lead - delay`, not stepped again per copy).
5. **Holds of the Step.** Whatever a form reads from the entity at render time (position, angles, age, limb swing, the partial tick) is read from the entity **at the moment of the draw**, where `StepLiveHold` and `StepFilmHold` put the held values, and not from a copy made once per tick (a mob form copies the entity of the form into its own mob: `MobFormRenderer#syncHeldMotion`). A value that has no clock to step (a glint on the wall clock) is documented as not held, on every form alike.
6. **Spaces.** Where an effect needs the space of the form (a mapping, a mask), a form drawn by vanilla through vertex consumers gives it by the same means everywhere (`GlintFormUvConsumer`, the own program of the glint with `GlintAtlasPass`), and a form drawn from a VAO by the means of its own VAO; the box a mask is measured against is declared by the renderer (`VanillaFormColorPass.BLOCK`, `mobBounds`).
7. **Shader packs.** The limit is the same for all: the own programs do not run in the world with a pack, and the effects are left out or fall back to the layer of vanilla; each fall back is documented once.
8. **Editor.** A property an effect reads (a colour) is in the form and in its panel, so the modifier has something to act on.

**When you find a gap.** Fix it in the renderer that lacks it by the route the others use, add the row to the table of limits if it cannot be fixed, and add the case to the verification list of the modifier blueprint (a mob form, a billboard, a block and a structure with the modifier, alone and under a Step and a Trail).

## A form that cannot show a modifier: advise, do not block (found with the particle form)

**Rule.** A form that does not show a type of modifier does not stop it from being added: the modifier may act on a **body part** of that form that does support it (the Limb scope reaches it, and some types reach the subtree in the Form scope). So `evaluateCompatibility` (the picker gate) stays for what truly makes no sense for any scope, and the question "does the form itself show this?" is `IModifierType#evaluateFormSupport(FormCapabilities)`, **advisory**: the inspector (`UIModifierPanel`) shows a notice that depends on the scope and on the form. A type whose Form scope also reaches the body parts (an Outline covers the subtree, a Trail copies them with Include body parts) says so with `reachesBodyPartsInFormScope(Modifier)`, and the notice then says the modifier still applies to them.

**Checklist for a type that some form cannot show.**
1. Override `evaluateFormSupport` with `ModifierCompatibility.rejectFormType(form, <form type id>)` (the id is `Form#getFormId()`, for example `FormCapabilities.PARTICLE_FORM_TYPE_ID`).
2. Override `reachesBodyPartsInFormScope` if the Form scope also acts on the children.
3. The notice strings are generic sentences (no placeholders) in the 22 languages; do not join translated fragments.
4. Write the case in the table of limits of the blueprint of the type, as the form parity rule asks.

**A form made of points of colour (no texture or geometry of its own).** The particle form shows what the parity rule asks of it by other means, all in `particle-modifiers-blueprint.md`: colour effects run on the CPU per particle (`ColorStepMath` is a port of the shader maths: keep both in step), a mask is read at the centre of the particle or, without a shader pack, inside it by a program of ours, a Glint redraws the particles with the world as its space, and a Step holds a copy of the particles between steps. Its limits are in that blueprint.

## Render layers: decide which elements a modifier reaches and where it lives (design: render-layers-blueprint.md)

> **Status:** implemented (RL1 to RL8, none of it seen in game yet). This section is the contract to design and implement against.

**Rule.** A modifier that draws or repaints something decides, with the design of the type, its **render layer role** and answers the checklist below. The base form is always in render layer `0`. A render layer is a **free integer** (0 to 255, no registry): a modifier stores an **included** list (and, if it draws something of its own, an **output** list), a new modifier starts with included `{0}` and output `{0}`, and an effect reaches an **element** that shares a layer with its **included list**. There is no excluded list: leaving a layer out of the included list is the same. The default behaves exactly as before, so **no new modifier changes existing forms or films**.

**Words.** Always say **render layer**, never "layer" alone (`GlintLayer`, `OutlineGeometryLayer`, the nesting layer of the outline table and the vanilla `RenderLayer` already exist). In code: `RenderLayerSet`, `RenderLayerReach`, `ValueRenderLayers`.

**Role of a type** (`IModifierType#getRenderLayerRole()`):

| Role | Meaning | Shows | Example |
|---|---|---|---|
| `NONE` (default) | Nothing is drawn or repainted | No section | Shake, Step, Overlays, Variables, Trail, Array |
| `EFFECT` | It acts on elements already drawn | One list, "Capas incluidas" | Glint, tint, paint, grade, glow, alpha, colour masks |
| `SOURCE` | It produces an element that effects can reach | One list, "Capa del contorno" (stored as `included`: the layers the element belongs to) | Outline (Geometry) |
| `BOTH` | It acts on elements and draws something of its own | Two lists: "Capas que contornea" (`included`) and "Capa del contorno" (`output`) | Outline (Visual) |

**Checklist for a new type that draws or repaints** (answer each in the PR):

1. **Role.** `EFFECT`, `SOURCE` or `BOTH`, and why. A type that draws nothing of its own and changes no pixels stays `NONE`.
2. **Where the effect is applied.** Which draws of which renderer run the effect, and which **element** each one draws (the base `{0}`, a shell, the recorded hulls). The effect reads its **filtered table** for that element (`forElement`), never the whole table, so a new draw path cannot forget the rule. A draw that is **queued** (soft, No shading) takes the filtered view at submit, as it takes the table.
3. **Body and shells.** A draw path reads the **body** views (`VanillaFormColorPass#planOf`, `GlintModifierPlans#bodyTableOf`, the alpha of the body) and never the whole tables; the shells of an Outline (Geometry) are drawn **once per group** by the render layers they belong to (`ShellGroupPasses#each` for a family of shells, `GlintElementViews` and `ColorElementPlans` in the model draw), with the whole tables read only there. With every effect in layer 0 a draw must keep its single pass.
3b. **Every route.** Form parity applies: the render layers must work the same on every form type, and each form that cannot is a row of the table of limits of the type (see the form parity rule above).
4. **Defaults.** Created with included `{0}` and output `{0}`; the stored data **omits** the field while it is the default (an old build reads the new data and an old file reads as the default).
5. **Not a variable, not animatable (for now).** Render layers are structural, like the scope button. `check_modifier_type_contract.py` has an explicit exemption; do not add a variable or a keyframe track for them.
6. **Panel.** The section is `UIModifierSections.section("renderlayers", ...)` and it is the **first section of the inspector**, right under the title (name, id and the "?" icon) and before every other section, in the types that show it. It has two lists of numbers, an add icon and a remove icon per list, a numeric chooser that **suggests** the numbers already used in the same stack, a tip on every control and a small notice when the included list is empty. The number fields accept **plain integers only**: no variable and no written formula (an exception among the trackpads of the modifier timeline).
7. **Strings.** Every label, tip and notice in the 22 languages, reviewed in each language (the localization rule of `AGENTS.md`).
8. **Where it reaches.** The reach travels with the contribution: a modifier of a parent with Limb scope that reaches a body part fills the table of the child with its reach, and the child checks it against its own elements. A body part is `{0}` for its base form (the membership of a body part in another render layer is out of the first prototype and kept as future research, RL9). A copy of a Trail or Array is the whole form again, with its own tables, and has no section.
9. **Verification list.** Add the cases of section 10 of the blueprint (the combinations of an effect with a shell, an old form, a Soft form, a shader pack) to the verification list of the type.

**Cost.** A render layer only decides **where** an effect is drawn; moving an effect from `{0}` to another number must not cost more than drawing it on that smaller area. A path where an effect that ran once now runs once per element is a row of the table of limits.

**Colour masks.** A mask has its own lists; where the mask does not reach an element that its effect does reach, the mask does not restrict there and the effect is drawn in full.

**The output layer (D-OL4).** A modifier that **draws something of its own that other effects can reach** (an outline, and any future visual effect with an output) has, besides the list of what it acts on, a list for **the layer of what it draws** ("Capa del contorno", `ValueRenderLayers#output`), so an effect such as a Color Alpha can fade the body without fading the contour: the contour takes the opacity of the element in its output layer, and with the default `{0}` it follows what it surrounds, as always. Give such a type the role `BOTH`, read `renderLayers.output` when it contributes to its table, and a body with no opacity must not hide it (a form with shells to show is drawn without the body, see the blueprint). A modifier that only acts on what exists keeps one list. The Excluded list is gone. See [render-layers-output-layer-blueprint.md](render-layers-output-layer-blueprint.md).

**Anti-patterns.** Reading the included list of another modifier from an effect (it only reads the **filtered table**); a renderer that decides a render layer rule on its own; giving a type the section with a role that does nothing (an output list on a type that draws nothing of its own); a draw path that reads the whole table "because it is the same today" (it will break the day a layer is set).

## Related

| Doc | Use |
|---|---|
| [render-layers-blueprint.md](render-layers-blueprint.md) | Render layers: signed-off decisions, the rule, the phases and the difficulty of each for an implementing agent |
| [bbs-3.0-modifiers-and-variables.md](bbs-3.0-modifiers-and-variables.md) | Full system design |
| [modifiers-instances-variables-trail-blueprint.md](modifiers-instances-variables-trail-blueprint.md) | Instance context, exposed variables, Variables modifier, Trail (F0–D0) |
| [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) | Trail, Variables, rules and exposed variables guide |
| [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md) | Replay / Properties scope operator guide |
| [how-to-modifier-motion-lines.md](how-to-modifier-motion-lines.md) | Motion Lines operator guide |
| [modifiers-replay-properties-scope-blueprint.md](modifiers-replay-properties-scope-blueprint.md) | Replay/Properties design + R0–R6 |
| [code-organization.md](code-organization.md) | Domain vs adapter layout in 3.0 |
| [iris-sodium-alignment-plan.md](iris-sodium-alignment-plan.md) | Render-pass constraints |
| 2.2 [values-and-registration](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/values-and-registration.md) | Value system patterns |
| 2.2 [ui-localization](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/ui-localization.md) | `IKey` / UIKeys |
| 2.2 [ADDONS.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md) | Addon registration style (until 3.0 addon doc exists) |

---

## Modifiers and generators: what each side of a Trail sees

**Direction.** The stack is evaluated **from the top row to the bottom row**, as in Blender: each modifier works on the result of the
ones above it. (Older notes said "bottom → top"; that was wrong, "Move up" has always moved a modifier earlier in the evaluation.)

**Words.** "Before the Trail" and "after the Trail" mean the **evaluation order**, so a modifier *before* the Trail is in a row **above**
it in the panel and one *after* it is **below** it. "Above" and "below" are used for the same thing in the Trail notes.

A Trail splits the stack. Both sides reach every copy; the order decides *when* and *where*, as in Blender, where a modifier after an
Array acts on the whole generated result (every copy) and one before it is part of what is copied:

| | Before the Trail (the source) | After the Trail (the result) |
|---|---|---|
| **Time** | the **time of each copy** | the **current tick** (unless the Trail asks for "later modifiers use the copy's time") |
| **Frame** | inside the copy: it turns and scales with it | the **group**: outside the rotation and scale of each copy |
| **Look** | each copy carries its own moment (a Shake moves each copy on its own) | the original and every copy get the **same** value (a Shake moves them in unison) |

**What is implemented.**

| Modifier / path | Time per side | Frame / sameness per side |
|---|---|---|
| Any modifier (`CopyTiming#modifierTicks`) | ✅ | |
| Shake, Form scope (root transform) | ✅ | ✅ group frame (`CopyPhases`, `CopyRenderer#applyGroupPose`) |
| Shake, Limb scope and Replay pose bindings | ✅ | ✅ applied on top of the final pose of the original and every copy (`CopyLimbDeltas#fromPose`, never baked; G2 of [the Trail blueprint](modifiers-instances-variables-trail-blueprint.md)) |
| Shake, Replay form-value bindings and entity channels | ✅ per-modifier ticks (G3), Variables rules see the copy (R0 / R1); the head of a baked copy is corrected when the body yaw differs (H0 / H1) | ✅ the same offset in the original and every copy (position and angles: the copies keep their delayed places); a binding aimed at the `pose` property is still baked |
| Outline | ✅ | not applicable (no matrices); it reaches the copies from either side, only its time differs |
| Shake, body-part transform | ✅ | not applicable to the group (it is local to the part) |

## Decide the order when you design the modifier

A modifier is order-sensitive the moment it can sit next to a generator (the Trail today, an Array later), and the order is part of its
contract. **Before writing code**, answer these in the proposal (the "Order" line of the checklist):

1. **What does it do before and after a generator?** Write both stacks (`[Mine, Trail]` and `[Trail, Mine]`, in evaluation order) and
   what the user sees in each. If both look the same, say why.
2. **Which time does each side use?** The walks take the tick of each modifier from `ModifierPlaybackFrame#getModifierTicks`
   (`CopyTiming`); a modifier that reads the tick of the frame instead ignores the order. Do not read the time of the copy from
   anywhere else.
3. **Which frame does each side use?** If it writes a matrix or a pose, decide whether the result side acts on the group (the
   Blender reading) or stays local, and how: a Form transform goes through `ModifierPosePlayback` with the `CopyPhases` filter and
   `CopyRenderer#applyGroupPose`.
4. **Is there a path that does not walk the ordered stack?** A copy reads **baked** poses (the original records them after the pose
   modifiers), and some overlays write straight into form values or into the entity (Replay form-value bindings and entity
   channels) with one tick. Anything recorded or written outside the walk ignores the order: either route it through the walk with
   the filter, or list the gap in the notes and the blueprint. This is the usual place for an order bug.
5. **Does it run for the copies of a generator?** Then the Variables rules it reads must be prepared with `ModifierRuleHost#prepareForInstance`
   (you hold the time the copy shows) or `#prepareAtPresent` (you hold the present), never with the time of the copy as if it were the present:
   `var.tick` is the present and the same for every copy, `var.copy.time` is the time the copy shows. The overload that took an instance and a
   bare tick no longer exists, so the wrong call does not compile.
6. **How do two modifiers of its own type compose?** (Same question as in *Decide the variables*, item 5.)
7. **Test both orders.** A pure check that the result side is what the order says (as `check_array_modifier.py` does for the order of the generators), and in game the two
   stacks with the Trail in "freeze", time and distance spacing, playing from the start and after pausing.

## Values that reach a Trail copy by two routes

A copy of a Trail gets what it shows from two places: the **draw** (the render matrix, the form values and the entity, read again for the
copy, so they can use the time of the copy, the present and the rules of its instance) and the **baked pose** (what the animator, the IK
and the physics produced when the original was drawn, fixed to that moment and read back without being solved again). A value is
consistent on a copy when it enters through **one** route. When the **same value enters through both**, the copy shows a mismatch (the
case that was found: `bodyYaw` turns the matrix *and* the baked head, which holds `headYaw - bodyYaw`) and needs a **compensation**.

Before adding a modifier that writes an entity channel or a form value, say which route it takes, and if it is both, how the copy is
corrected. What the film modifiers add to the angles of the entity is kept with the bake (`EntityAngleOffsets`) and the head of a copy is
corrected by the difference (`HeadYawCompensation`, only for an animator that turns the head from the yaw, `IAnimator#drivesHeadFromYaw`).

| Replay target | Route | On a copy |
|---|---|---|
| `x`, `y`, `z` | matrix | follows the present and the rules of the copy (an IK or physics anchored to the world is not checked) |
| `bodyYaw`, `headYaw`, `pitch` | matrix (`bodyYaw`) and the baked head | follow the rules of the copy; the head is corrected by the difference |
| `yaw` | neither the matrix nor the vanilla animator reads it | no visible effect |
| sticks, `sneaking`, `fall`, `damage`, velocity | the baked pose | not written to copies: the baked value |
| pose bindings | the pose walk, as a delta on top of the final pose | consistent (G2) |
| form-value bindings | the draw, except the properties the solve reads (`pose` and its layers, IK targets) | consistent for the draw ones; the others are baked |

## Decide the variables when you design the modifier

Every new modifier must consider, **before writing code**, what a rule of the Variables modifier could want from it, and say so in
the proposal (the "Rules and variables" line of the checklist). The questions, in order:

1. **Which parameters are animatable?** Everything in `getAnimatableParams()` is keyed in the timeline **and** is a target of the
   Variables rules (floats, ints and booleans; the stored value is the default, then the keys, then the rule). Choose them with
   both uses in mind; a value that is not a number or a boolean (a color, a set) needs its own channels or a declared variable.
2. **Is it a generator?** Only then do per-instance variables make sense (`index`, `count`, a value per copy). A modifier that is
   not a generator has one value per modifier and frame; a rule cannot make it differ by limb, so one modifier per limb is the
   way to differ (the Outline), unless there is a real per-limb need like the per-copy limb transforms of the Trail.
3. **Which variables to declare?** Declare an instance variable for what cannot be a parameter, and context variables for facts
   the type provides; each needs a name and a description in the 22 languages, so do not declare one for a mere convenience of
   one write. List them in `getExposedVariables()` so they appear in the "?" catalog; a type with none says so in its notes.
4. **Does a rule reach everything the scope promises?** A Limb scope must read its limb set through `ModifierTargetWeights#resolve`,
   so the limb target of a rule and the keyed per-limb weights work; reading the stored set directly ignores them.
5. **How does it compose?** Decide what happens when two modifiers of the type touch the same thing. The Outline takes the last
   modifier on a limb as a whole style (no field-by-field merge), so the one a rule drives goes after the one that does not.
6. **Where do rules apply?** Only where the host passes keyframe maps (films and animation states); in the form editor and for
   live entities there are no maps and no rule is evaluated. Document it if the modifier is useful there.

## Turning a form property into a modifier (migration pattern)

The Outline modifier replaced six properties of `ModelForm`; its migration is the reference
([outline-modifier-blueprint.md](outline-modifier-blueprint.md) section 6, `OutlineMigration`). Steps for another property:

1. **Keep the old keys readable, not declared.** Remove the `Value`s from the form, but read the raw data of the form in
   `Form#fromData` (after the `FormPropertyAliases` step, which only renames) and call your migration with it.
2. **Static values:** build the modifier from what the data holds (old defaults for what is missing) with a **fixed instance id**
   (`legacy_<name>`), keep the found keys in `Form#legacy`, and add the modifier only when the property was active and no modifier
   with that id exists yet (idempotent).
3. **Keyed tracks:** the holders of tracks (`Replay`, `AnimationState`) call the migration with their `FormProperties` and
   `ModifierKeyframeMaps`; the path of a track is the chain of body part indices plus the property id. Move each keyframe (tick,
   value, interpolation, curves) to the keyed parameter of the modifier of the form it belonged to, creating the modifier disabled
   when only the tracks existed, regenerate the instance id when two forms of one holder would share it, and remove the old track.
   A color has no keyed source in the modifier system: give the modifier four float channels (`<name>_r/g/b/a`).
4. **Nothing is written back:** the old keys and tracks are gone from memory, so the next save drops them. Never fail a load for
   a track that cannot be mapped: log it and drop it.
5. **Test with the old data as fixtures** (pure functions that take the raw map and the channels, so the check runs without the
   game), and check in game an old form, a model block and a film with keyed tracks on the root and on a body part.
6. **Strings:** reuse the already translated texts of the old section for the new keys instead of writing new translations, and
   delete the old keys.

## Overlay modifiers: additive layers that live in a film replay (found with the Transform Overlay and Pose)

**Rule.** A type of the category Overlay (`ModifierUiCategory.OVERLAY`) only lives in the stack of a **film replay** or of an **animation state** (`ModifierStackKind#hostsOverlays`). It says so with `IModifierType#supportsStack(ModifierStackKind)` (`REPLAY` and `STATE`); the Add menu of every other host leaves it out and the stack itself (`ModifierStack#accepts`, on add and on load) refuses it, so no paste, drag, "Add to form base" or body-part move can leave one in a form, an animation state or the clip workspace. Any operation that moves a modifier between owners checks `accepts` **before** it removes the modifier from its source.

**Maths.** An overlay never replaces a base value. It adds with `OverlayMath`, the rules of the overlay tracks of a replay (translation and pivot add, the scale adds what is above or below 1, rotations add; for a bone also the texture, `fix`, colour and lighting), so a track and a modifier with the same values give the same result. A new overlay type reuses it and does not write its own.

**Order.** Overlays are `IPoseModifier`s: they take part in the ordered pose walk, with the Trail filter and the group frame, and need nothing in the renderers. Before a Trail the overlay is part of what is copied; after it, it acts on the group and a rule that reads `index` or `t` gives each copy its own value (section "Modifiers and generators"). After a Trail an Pose Overlay carries only translate, rotate and scale of each bone to the copies.

**Keys.** A type made of tracks per bone returns `hasPoseTracks()`: its group opens by default and `ModifierPoseTrackSheets` lists the tracks. They are channels of the factory of a replay pose track under `…/pose/<LimbTarget id>`, edited with the factory alone; they never join the column sync of the float parameters.

**An overlay that is not a pose (the Action Overlay).** It is not an `IPoseModifier`: it changes the **actions** of a model form (slot to animation and its settings). `ModelFormRenderer#ensureAnimator` merges the overlays of the context stack over the model and the form's actions track, in stack order (`OverlayActionsApplier`), only for a frame armed with keys, and **returns early while a copy of a generator is drawn** (the live and preview renderers hold the frame, the film renderer arms the copy's instance: `isCopyFrame`), so a copy never reconfigures the one animator of the form. A copy replays the baked pose of the original, so an overlay before or after a Trail is read at the time of the original; a copy whose rules read its instance gets an animator of its own (`CopyAnimatorVariants`). Details and limits: [action-overlay-modifier-blueprint.md](action-overlay-modifier-blueprint.md).

**An overlay that changes textures (Texture Overlay and Texture Transition).** It lays on a `ValueLink` instead of a pose: `OverlayTextureApplier` gives each texture a layer (`ValueLink#putLayer`) and the mix is made when the texture is read, so nothing is written to the value. A type like these returns `hasTextureTracks()`. Anything that needs the film at another tick or the whole tree of forms is worked out in the property pass, never while a texture is read (that happens in the middle of draws). Operator guide: [how-to-modifier-texture.md](how-to-modifier-texture.md).

**Variables.** Declare every parameter as an exposed variable. A value per bone is a **variable family** (`limb.<bone>.<channel>`) that the rule picker lists under *Limbs*; a type whose Limb list holds no bones says `listsBones() == false` in its panel, and one whose targets are tracks names the scope and the first row in its panel (`limbScopeLabel`, `limbSelfLabel`).

## A modifier that sets a value instead of adding to it (found with Math and Replace)

**Rule.** Everything that adds (the Shake, the overlays, Math) can be summed in any order; a modifier that **sets or mixes** (Replace) cannot, so every walk that used to sum deltas now **folds the value through the stack in stack order**: the numeric replay tracks (`ModifierReplayOverlay#resolveNumericTrackValue`, and the entity, which folds the value it has: position and its previous tick, angles, velocity, fall, hurt timer, sticks), the clip channels (`ModifierClipOverlay#resolveValue`), and the pose walk, which was always ordered. A new capability that returns a delta keeps working (`applyReplayTrack` / `applyClipTrack` default to `value + delta`); one that sets the value overrides them. A replace after an addition hides it; an addition after a replace adds to the replaced value.

**The base.** A formula that replaces can read the value it replaces as `var.value` (an addition reads 0). It is the base of the component being written (degrees for a rotation); after a **Trail** there is no base (the modifiers after a generator are walked onto an empty pose and reduced to deltas), so a Replace there sets the value *relative to the identity* and `var.value` reads the identity; to replace exactly, put the Replace before the Trail.

**One formula, up to three values.** The text is split on its top-level commas into `x, y, z` (one value applies to every axis); a track `x`, `y` or `z` and the channels of a vector read the first, second and third, any other channel the first. The formula is evaluated **once per target** and asked for each axis. The keys of the formula are a text track (`FORMULA` factory) that **blends** from one formula to the next when the interpolation of the key is not constant (both are evaluated at the tick), and steps otherwise.

**Rules and variables.** The formula is text: no rule can write it (the exemption of the contract check, as the actions of the Action Overlay). The envelope, the switch, the scope weights and the weight of each component are normal targets, so a rule can fade a Replace per copy. A formula reads the variables of **published** Variables (`var.<name>`), the timeline variables and the instance (`var.index`, `var.count`, `var.t`, `var.tick`, `var.copy.time`...), so each copy of a Trail or an Array evaluates its own value.

**Editor.** The formula field marks itself red while the text does not parse or names a variable the host cannot read, and commits on losing focus (`UIFormulaBox`); the folded package key edits the formula key at its tick through the sink, the unfolded child key through `UIFormulaKeyframeFactory`.

**Checks.** `check_formula.py` (evaluation, blend), `check_math_pose.py` and `check_replace_pose.py` (the pose walk), `check_formula_bindings.py` (tracks, properties, pose bindings, clips, the fold), `check_formula_column.py` (the column and the red mark), `check_formula_variables.py` (rules and copies). Details, limits and the verification list: [math-replace-modifiers-blueprint.md](math-replace-modifiers-blueprint.md).

## A custom gradient shared by two outlines (found with the Outline (Visual) gradient)

**Rule.** When two modifiers need the same piece of UI and data, move it to a shared package instead of copying it: the colors of the gradient are `OutlineGradientStops` (ids `gradient_<i>_r/g/b/a/pos`, count, defaults, remap, read at a tick) and `OutlineGradient` in `modifiers.outlinegradient`, and the editor is `UIOutlineGradientColors` with a small `Host` each panel implements. What differs stays in the type: Geometry lays the gradient in the space of the form (a 3D transform), Visual on the **screen** (angle, offset, cycles).

**Mode.** A stored `color_mode` chooses the gradient; the rainbow of the Visual outline stays its keyed switch, and the panel shows both as one selector. A gradient style carries its gradient in `OutlineStyle`, empty for a plain style so equal styles still merge.

**Render.** A post-process that colors from a style per pixel cannot carry many colors in the mask: send them by style id in a small float texture (`OutlineGradientRows`) and mark the style in a channel that already exists (speed -2). Keep a text check that the layout Java writes is the one the shader reads. Details and limits: [outline-visual-gradient-blueprint.md](outline-visual-gradient-blueprint.md).

## Companion tracks belong to the key that made them (found with Math and Replace)

**Rule.** A companion track (`targets/*`, `mask/*`, `scope/*`, `replay/*`) is created **only by the user**: ticking a limb in the tree, or keying a weight by hand. Duplicating, pasting or inserting a key never creates one; `ModifierKeyframeCompanionCopy` copies a key into a companion that is **already keyed** and skips the rest.

**A limb ticked at one key is ticked at that key only.** A track with one key is a constant, so writing a lone key `1` would tick the limb in every parent key. `ModifierTimelineAnimatableSink` therefore pins the other parent keys with the state the limb has there before it writes (`pinTargetSiblings`), and unticking writes `0` at that key (`untickTarget`) and drops the track only when no key has the limb ticked. The form editor has no keys: it stores one set.

## A track that is not a float still belongs to the column (found with the Action Overlay)

**The bug it prevents.** The Action Overlay first drew its track as a sheet of its own, under the path `…/actions`, and left it out of `getDopeTrackParams()`. The timeline then did not know it was a child of the package row: moving the child key created a **new** parent key and left the one at the old tick, moving the parent column did not move the child, deleting the parent left the child, and a child key opened the panel of the whole modifier below its own editor (a second *Enabled* toggle). A track must never be built outside the column.

**Rule.** The package row (`enabled`) is the parent key and every **child row** is a track that shares its ticks. The column is kept together by `ModifierKeyframeColumnSync` (domain) and the handlers of `UIModifiersTimelineView` that call it (move, coalesce, delete, insert, the key panels `isExpandedPackageSheet` / `isExpandedDopeChildSheet`). They find the child rows **only** through `IModifierType#getDopeTrackParams()`, and they seed, copy and bake a child through `Modifier#get(paramId)`, which must be a `BaseKeyframeFactoryValue`. So a track of **any** factory (a pose, a set of action overrides, a text...) follows the column if and only if:

1. its id is in `getAnimatableParams()` and in `getDopeTrackParams()` (never `enabled`, which is the package row);
2. the modifier has a keyable value with that id (a `BaseKeyframeFactoryValue` of the factory of the track, added with `this.add(...)` in the constructor), which is also the default a new key starts from;
3. the channel lives at `ModifierKeyframePaths.path(instanceId, paramId)` (a plain param path), not under a reserved segment (`pose/`, `mask/`, `scope/`, `targets/`, `replay/`, `var/`). The tracks under those segments are companions on purpose (`isModifierDopeSheet` leaves them out of the sync); a child row is not.

A type whose sheet needs something the generic loop cannot give (the Action Overlay needs the owner form in its key editor) builds the sheet itself and says `showsDopeParam(modifier, id) == false`, so the generic loop does not build a second one. It is still a child row for the sync and the panels.

**The folded parent key shows its children.** With the chevron **folded** the child rows are not on screen, so the key panel of the package key (the inspector with the *Enabled* toggle) is where the other types show their parameters (a Shake shows its amount and speed there). **Unfolded**, each child has its own row and key panel and the package key shows the common chrome only (`createModifierKeyframeSidePanel` has the two branches). A type with a child that is not a trackpad adds the editor of the child **key at the same tick** under the inspector of the **folded** package key, mounted with `UIModifierInspectorFrame#addCompanion` (not added beside the frame: the "?" of the header swaps the content of the frame for the catalog of variables, and anything outside it would stay on screen under the catalog) (`UIModifiersTimelineView#appendActionsChild` is the model), editing the key itself with `preNotify` / `postNotify` so undo works. The key panel of a child key is **only** the editor of the factory (`isExpandedDopeChildSheet`), with no modifier inspector and no second *Enabled* toggle.

**Copy, never share.** A step factory (`interpolate` returns the key before) hands out the object of that key. `ModifierKeyframeColumnSync` now inserts `factory.copy(value)` when it seeds a key, so two keys never hold one object; any new code that inserts a value it read from a channel must copy it too.

**Check.** Run the column against the real type, as `ActionOverlayCheck#checkColumn` does: a child key seeds its parent; a parent key seeds a child that holds a **copy**; moving the parent column moves the child; a parent with no child left at its tick is dropped and the destination has one; deleting the parent deletes the child. A new type with a track that is not a float adds the same five lines. `ModifierTypeContractCheck` already requires every animatable id to be a keyable value; a track that no rule can write (the actions) is the one exemption of "declared variable".

## The time a modifier reads its own keys at (found with the Transform and Pose Overlays)

**Rule.** A type that reads keyed values of its own (tracks, keyed parameters, envelope) gets the universal rule target **`time`** for free: `IModifierType#readsOwnTime()` is `true` by default and `ExposedVariableRegistry#variablesOf` appends it, so the catalog, the rule picker and the contract check see it. A Variables rule (Set, Add, Min, Max, Multiply) then replaces or shifts the tick the modifier is evaluated at. Return `false` only for a type that reads no keys (Variables) or that sets the time itself (the Trail).

**Where it is read.** In one place, `ModifierClock`, in this order: the Trail shift (`ticks`), then the rule (`ModifierOwnTime#resolveHost`), then the modifiers that change the time, such as the Step (`ModifierTimeline`). A new walk over a stack makes a clock and takes the `ModifierEnv` of each modifier from it (`envOf`), and never works the tick out by itself, or two paths will disagree; `check_rule_time.py` compares the walks. `time` moves the modifier's own keys only, never the pose, properties or animation of the form (that is the Step and the Trail's "Later modifiers use the copy time").

**Not a formula value.** There is no `var.time`: a formula reads the present (`var.tick`) and the instance (`var.copy.time`), so a rule never reads the time it writes. The age of a copy is `var.tick - var.copy.time`.

**Hosts.** Film replays and animation states (they have keyframe maps). Not the form editor preview or live forms, like every rule.

## Presets of modifiers: what a type has to keep so it travels (found with the modifier presets)

A preset ([modifier-presets-blueprint.md](modifier-presets-blueprint.md)) saves the data of some modifiers, their keys, expressions, folders and the fold of their tracks, and applies them somewhere else with **new instance ids**. A type is preset-safe when:

* **Everything it keeps is a `Value` of the modifier** (it goes through `toData` / `fromData`). A field outside the values is lost.
* **Its channels live under `instances/<instanceId>/…`** (`ModifierKeyframePaths`) and its fold keys are the instance id or `instanceId/<suffix>` (`ModifiersConstants`): that is what the apply renames. A key or a fold named in another way stays behind.
* **It does not point at another modifier by id**, except through `runs_before` / `runs_after` (those are followed or let go). A new reference by id needs a rename hook in `ModifierPreset.apply` first (open point 1 of the blueprint).
* **What it points at outside itself is checkable** if it can be: limbs (`targetFilter.targets`), variables (field expressions and the rules of a Variables modifier) and the properties a Replay / Properties binding reads are told after an apply by `ModifierPresetGaps`. A new kind of reference (a replay by uid, a texture, a clip) should be added there, next to its red mark in the panel, so the warning and the mark say the same.
* **`supportsStack(kind)` is the filter**: a preset applied in a stack that does not take the type skips it and lists it, so declare it truthfully.

* **A new foldable group of tracks asks the layout with its role**: `layout.isModifierTrackFolded(foldKey, ModifierFoldRoles.role(typeId, suffix), default)` (or `ModifierFoldRoles.folded(...)` for a subgroup), not the two-argument form, so the folds a film layout preset carries reach it.

Check it with `tools/check_modifier_preset.py` (`ModifierPresetCheck`): capture, apply twice, renamed paths, folders, folds, the filter and the gaps.

## Particles of a modifier: emit from a seed, never from the world (found with Particle effects)

A modifier that makes vanilla particles (Particle effects, Fishing line) must not use the world's random or its particle manager. Describe the emitter in pure Java (`ParticleEmitterSpec`), make each tick from a seed (`ParticleSeeds`, `ParticleEmission`), play it in a `SeededParticleSet` drawn apart from the world, and make the ticks before a jump again in film only. A capture that records what the game made must say what it keeps (so the POV capture does not record it twice), never lower a particle count when it merges, and tell the author when a limit is reached. Details and the check list are in [particle-effects-modifier-blueprint.md](particle-effects-modifier-blueprint.md).

### A preset of particles is data, not code (found with the particle presets)

A way of giving particles off that the game does at an event (the hearts of a fed animal, a totem, a torch) is a **JSON preset**, not a class: the emitters with the values of a Particle group and, if it changes in time, **tracks** with ticks counted from the start of the preset (`ParticlePreset`, `ParticlePresetCodecs`, pure Java). The base set is in `assets/bbs/particle_presets`; the user's own is `presets/particles` in the settings, and it adds to the base by id. A modifier takes the **first** emitter of a preset (it is one emitter), a group takes all. **Record event** writes a preset back from a modifier or a group: the values at the playhead, or the selected keys as tracks. To add a preset, add a file and its name and category in the language files; to change what a preset can say, change the codec and run `tools/check_particle_emission.py`. Plan and notes: `particle-presets-and-streams-blueprint.md`.

## Constraints: what is different from a modifier (design: constraint-modifiers-blueprint.md)

A constraint is a modifier of another family (`ModifierFamily.CONSTRAINT`). It is saved in the same stack, with the same tracks, folders, presets and
variables, and it has a tab and a category of the timeline of its own. The Variables modifier is of both: each one is of the family it was added to
(`IModifierType#getUiCategory(ModifierFamily)`, `Modifier#setFamily`). A modifier changes the form; a constraint **ties what it is on to something else**.
Almost all of this guide applies to both. This is what does not:

| | Modifier | Constraint |
|---|---|---|
| When it acts | While the form is posed or drawn | After it, when the scene is known. A replay: `AnchorResolver`, after the anchor and the links. A body part: when its matrix is worked out. A bone: after the IK, before the rotation limits |
| What it does with a parameter | Applies it (`applyPose`...) or writes it in a table of the form | Only **asks**: `contributeConstraint` tells a `ConstraintSink`, which is the `ConstraintTable` for a replay and `LimbConstraints` for its parts and bones |
| Who applies it | The walk or the renderer | `ConstraintResolver` (replay), `BodyPartConstraints` and `BoneConstraintApplier`, the same for all the types |
| Order | Against the other modifiers | Only among the constraints: each one starts from what the one before it left. Against the modifiers, and against a Trail, it says nothing |
| Strength | Envelope | The same value, shown as **Influence** |
| Switch | "Enable modifiers" | "Enable constraints" |

**To add a type:**

1. Extend `ConstraintModifier`. It already has the target (`target_replay`, the uid of a replay, and `target_member`, a part of it) and the influence.
2. Write its maths as a `ConstraintGoal`: from where it is (`ConstraintPose`) and where its target is, what **all** of the constraint would do. It must not
   read the influence: the resolver mixes. Return `null` when it cannot be known. Keep it pure: replays, body parts and bones use the same one, each in its own axes.
3. `places()` says whether it moves the actor, so its shadow does not stay under its movement.
4. Extend `ConstraintModifierType` and register it with the other types; the descriptor and the panel are the ones of any modifier. Its category is `TRACKING`
   (it turns or bends towards a target), `CONSTRAINT_TRANSFORM` (it copies or limits a place, a turn or a size) or `RELATIONSHIP` (it depends on something else in the scene).
5. Say with `needsPath` whether the target has to be a path. The panel extends `UIConstraintPanel` with the picker that goes with it: `UIPathTarget`, or
   `UIMemberTarget` for a replay, a bone or a body part.
6. If it reads what something does by itself, and not only where it is, say `readsSpace` in the goal and use the `ConstraintSpace` (World and Local). With an offset, `getKept` gives
   the one that leaves everything in place, for the button.
7. One without a target, as Limit Rotation, extends `Modifier` and implements `IConstraintModifier`, and its goal says so with `needsTarget`.
8. Add its cases to `ConstraintCheck` (`bbs-tools check constraints`).

**What comes for free:** `Form#getHold` carries the requests, so the camera trackers, the shadow, the first person, the Trail, the Smear Frames, the Motion
Lines and whatever is anchored to the actor see the constraint, at any tick. Do not add a second way to move an actor.

**On a body part or a bone:**

- Nothing has to be done in the type: the scopes, the weight of each limb and who applies it are the same for all of them.
- The axes are the ones of **what the root of the tree hangs from** (the actor). `MatrixCache#place` and `FormRenderingContext#place` give where a walk or a draw is in
  them, and `null` when there are no constraints to apply. A new way of drawing a form has to go through `FormRenderer#bodyPartTransform` with that place.
- A target is never looked for in the middle of a draw, as that poses models that other forms share. It is in `ConstraintTargets` by then.
- What is not one pose (a chain over a path) has a goal of its own that gives no pose, says with `getChain` how many bones it moves, and has its own stage:
  `SplineIkGoal` and `SplineIkApplier`, with the IK. Everything else (target, tracks, cycles, panel) is the same.
- A target of the same form has an empty replay, and its member goes from the form whose stack the constraint is in (`ConstraintMember#toRoot`).

**Rules:**

- **A replay is kept by its uid**, never by its index: ordering or deleting replays does not change who it is.
- **What depends on itself does nothing**, and the panel says why (`ConstraintResolver#check`). Two actors can look at each other: each one sees the other
  without its constraints. What hangs from the constrained actor cannot be its target.
- **A bone that looks at another one of its model** reads it where the bones are posed (`BoneConstraintApplier#isInside`), which poses nothing twice. The other goals ask `OwnConstraintTargets`,
  which poses the tree before. The mod gives the faces with this, from the presets of the IK (`RigLooks`).
- **A target steps** from one keyframe to the next. To go from one to another little by little, two constraints cross their influence.
- **A form without constraints pays nothing**: `ConstraintTable.of` only looks at its lists.
- **Older versions:** only Limit Rotation has something like it in 3.0. With the setting *Save as compatible* a film is saved also with that (`CompatibleLimits`).

**Example, a cart on rails (Follow Path):** draw a path, add **Follow Path** to the cart in Constraints, pick the path and press **Go along the path**. With
*Advance by: Distance* its speed does not change when the path gets longer. *Offset* lifts it over the rail, and a wagon is the same with less distance. To
change rails, put a keyframe in the track of the path, or use two Follow Path and cross their influence.

**Example, a head that follows somebody (Look At):** in Constraints add **Look At**, change the scope to **Limb** and pick the head. Choose the replay to look at and
raise the *Offset* in Y about 1.6, so it looks at the eyes and not at the feet. A *Largest turn* of 70 keeps the neck in one piece.

**Example, two eyes that look (Look At):** in the model editor check the pupils in *Create eye and face controls*, and in the IK tab press **Turn on the controls** if the model has a preset. By hand: a
**Look At** for each pupil with *How it turns: Sliding*, *From the rest* on, and `controller_look` as the target. Move `controller_look`, or put a **Copy Location** on it to follow somebody.

**Example, a knee that does not bend forward (Limit Rotation):** in Constraints add **Limit Rotation**, pick the two knees, turn on the limit of X and set its two angles. Put it under the other constraints
of the same bone, so it holds what they do too. **Limits of the model** takes the ones saved with the model, with their bones.

**Example, a second arm that does the same (Copy Rotation):** in Constraints add **Copy Rotation**, change the scope to **Limb** and pick the arm. Choose the other arm as the target, and set both
*Target space* and *Own space* to **Local**: it repeats the pose of the other one. Invert Y and Z to have it as in a mirror.

**Example, an object that goes with an actor from some moment (Copy Location):** add **Copy Location** to the object, pick the actor and press **Keep it where it is**: it does not jump, and it moves
with the actor from there. Keyframes in the influence pick it up and leave it.

**Example, a hand along a rope:** add a Path as a body part of the model and draw it. In Constraints add **Follow Path**, change the scope to **Limb**, pick the bone
and choose the path. In a film, choosing the replay itself gives the paths of its own form. The path cannot hang from the hand, nor from a bone over it.

**Example, a tail in three steps (Spline IK):** in Constraints add **Spline IK** and pick the last bone of the tail; set the *Chain length* until the panel names
all its bones; press **Create curve**. The tail does not move, and now it follows the points of the path, each with its own track.

## Changelog (doc only)

| Date | Change |
|---|---|
| 2026-12-23 | What the core answers (order, time, switch, strength, tables), from the stack core series; names that were out of date (`Trail...` classes that are `Copy...` now); design in `modifiers-stack-core-blueprint.md` |
| 2026-04-03 | Initial prototype: feasibility tiers, checklist, expected API layers |
| 2026-04-04 | Boolean hold keyframes, form-type picker disabling, camera-style menus |
| 2026-04-04 | Keyframe context rules (film vs state); FormCapabilities compatibility matrix |
| 2026-04-04 | Mirrored empty modifier tracks; limb bone vs geometry requirements |
| 2026-04-04 | Film path: replay modifier keys only (option B); pre-implementation status section |
| 2026-10-13 | Link Replay/Properties how-to; scopes include opt-in REPLAY |
| 2026-10-29 | Form parity rule and checklist (found with the mob forms) |
| 2026-10-24 | Authoring contract item 12: every parameter, per-target value, mask component and scope weight is a declared variable (checked by `ModifierTypeContractCheck`) |
| 2026-10-19 | Authoring contract item 12: exposed variables (context / instance), "?" catalog, three levels of variables |
| 2026-10-19 | Trail / Variables operator and author guide linked (D0) |
| 2026-10-22 | Migration pattern: how a form property becomes a modifier (Outline as the reference) |
| 2026-10-22 | Design step: decide the variables a rule could want (parameters, instance and context variables, limb set) |
| 2026-10-22 | What each side of a Trail sees (time and frame) |
| 2026-10-22 | Order direction corrected: the stack runs top → bottom (was documented bottom → top); "before / after the Trail" wording, what is implemented per path, and the design step "Decide the order" |
| 2026-10-22 | Checklist: dope track params must exclude the package row "enabled" |
| 2026-10-22 | `ModifierTypeContractCheck` (`tools/check_modifier_type_contract.py`) walks every built-in type (`BuiltInModifierTypes`); contract item 8 and the `getDopeTrackParams` javadoc warn about the package row |
| 2026-10-22 | Envelope: a type honours it or hides the control (plan E0 / E1) |
| 2026-12-11 | Side panel of a selected child key: editor only by default, `modifiers.parent_inspector_on_tracks` adds the full panel; one default fold for rows and panel (`foldedByDefault`) |
| 2026-12-12 | Presets of modifiers: what a type keeps so it travels (values, channel paths and fold keys under the instance id, references by id, checkable dependencies, `supportsStack` as the filter) |
| 2026-10-22 | Rule value field adapted to the type of the target; enum options need labels |
| 2026-12-18 | Particle presets are JSON data with tracks, and Record event writes them back (particle presets series) |
| 2026-10-22 | Plan R0 / R1: Variables rules per copy on the Replay entity channels (audit of the Replay-scope paths in the Trail blueprint) |
| 2026-10-22 | Values that reach a copy by two routes (draw and bake) and the table of the Replay targets |
| 2026-10-25 | Draw routes of a modifier that repaints a form (own program, layer replacement, queued draws) from the Enchant Glint |
| 2026-10-27 | A modifier that changes the time of other modifiers or values (stack order, resample or hold, targets without a scope per kind) from the Step Interpolation |
| 2026-11-01 | The time a modifier reads its own keys at: the universal `time` rule target (`readsOwnTime`), where the walks read it, order against the Step; Overlays also live in animation states |
| 2026-12-03 | Inspector widgets of a modifier panel: icon strips, axis colors, rows by mode, short sections, colored formulas, key markers (modifier inspector UI series) |

## The clock of a live form

The effects of a live form (a player wearing a form, an entity with a form) read `LiveModifierClock#now`, which the morph renderer sets to the age of the entity that wears the form plus the partial tick for the length of the draw; the Step and the Trail of a live form read the same age. The plans that used the age of the **player** (`ColorModifierPlans#clientTick`, `FormRenderer#clientTick`, `OutlineModifiers`) disagreed with them by the difference of the two ages on any entity that is not the player: a Trail copy of a glint was delayed by the gap, and the Step stepped the effects on a different grid than the hold. A new live effect reads `LiveModifierClock#now`, never `client.player.age`.

## An effect on the wall clock and the Step Interpolation

An effect that runs on the **wall clock** (the non-deterministic glint) follows a Step only through a delay: the clock is put back by how far the time of its modifier is behind the real time (the contributor of the Glint in `ModifierCapabilities`), so it advances with the step while the time of the form moves. Rules: the order of the stack decides (a Step after the effect does not hold it); the real time it compares with is the **clock of the form** (the tick of the frame in a film, `LiveModifierClock#now` in a live form, never the age of the player); the same code serves every form type; and it does not pause or scrub with the film (that is the deterministic mode's job, which reads the tick of the modifier). A new effect with a wall-clock mode documents it in its table of limits.
| 2026-11-06 | Rule: a tip on every option, and a leading `*` for what depends on the shader pack (OG7a) |
| 2026-11-15 | Render layers: the Excluded list is removed and the output layer ("Capa del contorno", role `BOTH`) is documented (OL1–OL5; design in `render-layers-output-layer-blueprint.md`) |
| 2026-11-14 | Render layers (implemented, RL1–RL8): the role of a type, the rule (included / excluded integers, the base form is `0`), the checklist and the anti-patterns; design in `render-layers-blueprint.md` |
