# BBS 3.0 modifiers and variables timelines

This document captures an early conceptual design for two BBS 3.0
timeline systems to be implemented in this greenfield repository:

* **Modifiers timeline**: a replay-local, keyframe-based overlay system that
  adds procedural or authored changes on top of already evaluated replay/form
  keyframes.
* **Variables timeline**: a set of named numeric tracks, either global to the
  film or local to the selected replay, that can drive formulas and modifier
  values from one central place.

The goal is to preserve the behavior of the existing camera, action, and replay
timelines while adding a new layer for non-destructive animation control.

## Design Goals

* Existing timelines stay unchanged. Camera clips, action clips, and replay
  keyframes remain the base animation data.
* Modifiers never rewrite base keyframes during normal playback. They act as an
  additive runtime overlay, similar in spirit to pose overlay tracks.
* The modifiers timeline is local to the selected replay. Selecting another
  replay shows that replay's modifier tracks.
* Variables can be either replay-local or film-global.
* Math formulas should be powerful enough to reproduce Blockbench-style limb
  formulas when used in form/limb modifiers.
* The system should be generic enough to target any keyframeable/editable value,
  while each modifier type can restrict which targets and components it supports.
* The document should remain extensible as new modifier ideas are discovered.

## High-Level Evaluation Model

The proposed runtime evaluation order is:

1. Evaluate the existing base timeline data.
2. Evaluate global and local variable tracks for the current film tick.
3. Evaluate replay-local modifier tracks.
4. Apply modifier results as an additive overlay.
5. Send the final runtime state to forms, actors, renderers, and export.

```mermaid
flowchart LR
    baseTimelines["Base Timelines"] --> baseState["Base Runtime State"]
    variableTracks["Variable Tracks"] --> variableScope["Variable Scope"]
    baseState --> modifierStack["Modifier Stack"]
    variableScope --> modifierStack
    modifierStack --> finalState["Final Runtime State"]
    finalState --> renderers["Renderers / Export"]
```

Modifiers should not mutate the stored keyframes from the existing timelines.
They should only affect the final evaluated value for the current tick/frame.

## Modifiers Timeline

The modifiers timeline is a new timeline panel shown alongside the existing
timeline group. It should be listed in the future 3.0 window/layout visibility
system, so users can show or hide it like other editor panels.

Each replay owns its own modifiers. When a replay is selected, the modifiers
timeline displays only the modifier tracks belonging to that replay.

### Track Order And Stack Order

Modifier tracks are applied in visual stack order:

* Lower tracks are applied first.
* Higher tracks are applied last.
* Reordering tracks in the left track list changes the modifier stack order.

This gives users a predictable way to resolve cases where multiple modifiers
affect the same target.

### Additive Overlay Rule

The initial rule is that modifiers are additive overlays:

* Transform modifiers add translation, rotation, scale offsets, shake, or other
  deltas on top of the base value.
* Numeric modifiers add or otherwise contribute to the base value according to
  their modifier semantics.
* Root values should not be overwritten by default.
* Stored base keyframes are not edited unless a future explicit bake feature is
  added.

If a future modifier needs non-additive behavior, it should be documented as a
separate mode and treated carefully. The default mental model should remain:

```text
finalValue = baseValue + modifierOverlay
```

## Modifier Targets

Modifiers should be applicable to nearly any value that is editable or
keyframeable. This includes, but is not limited to:

* Replay/root transforms.
* Form properties.
* Pose/limb transform components.
* Shape key values.
* Lighting or glow-related values.
* Other numeric or typed values exposed by forms or replay state.

Because different values support different operations, targets should expose
metadata. A modifier should be able to ask:

* What type is this target?
* Which components can be modified?
* Which modifier types are compatible with this target?
* What unit or semantic does each component use?
* Is the target scalar, vector, transform-like, color-like, or custom typed?

A target/component model is preferable to hardcoding special cases into each UI
panel.

### Component Selection

Component selection should combine an adaptable UI with an efficient internal
representation:

* The UI displays checkboxes generated from the selected target.
* Internally, the enabled components may be stored as compact flags, masks, or
  stable component IDs.

Examples:

* Limb translation exposes `x`, `y`, `z`.
* Limb rotation exposes `x`, `y`, `z`.
* A shape key exposes `value`.
* A light property may expose `intensity` or other light-specific components.

This is similar in spirit to the current camera shake component mask, but it
should be generalized for arbitrary target types.

## Modifier Types

The initial documented catalog should include both core modifiers and future
modifier concepts.

### Translate Modifier

Adds a positional offset to compatible transform targets.

Typical targets:

* Replay/root position.
* Form transform.
* Limb translation.
* Other vector-like position values.

The UI should expose only the available position components for the selected
target.

### Rotate Modifier

Adds a rotational offset to compatible transform targets.

Typical targets:

* Replay/root rotation.
* Form rotation.
* Limb rotation.
* Limb secondary rotation, if supported by the target.

Rotation units and axis conventions should match the target's native animation
system. For Blockbench-like limb formulas, the modifier should use the same
semantic conventions as imported `.bbs.json` animation formulas wherever
possible.

### Scale Modifier

Adds or multiplies scale-like offsets for compatible transform targets.

Scale needs a precise semantic decision in implementation:

* Additive scale delta, for example `baseScale + delta`.
* Multiplicative factor, for example `baseScale * factor`.
* Offset-from-identity, for example `baseScale * (1 + amount)`.

The conceptual intent is to behave like a non-destructive scale overlay.

### Shake Modifier

Adds procedural oscillation/noise to selected components.

Typical controls:

* Amount/intensity.
* Speed/frequency.
* Phase/seed.
* Component selection.
* Optional falloff or envelope.

This is conceptually similar to the existing camera shake modifier, but it
should support arbitrary compatible targets instead of only camera components.

### Math Modifier

Evaluates a formula and applies the result to selected target components.

For form/limb targets, the formula system should be able to reproduce
Blockbench-style formulas used in imported `.bbs.json` animations. This means
supporting math functions, Blockbench/MoLang-style queries where appropriate,
and BBS variable timeline values.

Example variable namespaces:

```text
bbs.local.arm_wave
bbs.global.intensity
```

The Math modifier should be able to read:

* Current base value.
* Current target component value.
* Modifier time/progress.
* Film/replay time.
* BBS local/global variables.
* Blockbench-style queries for form/limb contexts.

### Sequencer Modifier

The Sequencer modifier contains internal keyframe channels generated from the
selected target and enabled components.

Examples:

* Target is limb translation with X and Z enabled: internal `x` and `z` channels
  are shown.
* Target is a shape key: a single `value` channel is shown.
* Target is a light value: light-specific channels are shown.

The Sequencer result is evaluated at modifier-local time and then added as an
overlay to the base target value.

This gives users a way to build reusable or nested animation blocks without
editing the base replay keyframes.

### Stepped Modifier

Applies stepped or quantized transitions to a compatible value.

Possible uses:

* Step an otherwise smooth value.
* Create stepped animation like a Blender interpolation/modifier workflow.
* Quantize motion for stylized animation.

This modifier needs careful semantics because it may modify time, value, or both.
The first design should specify whether it:

* Quantizes the evaluated value.
* Quantizes the modifier's local time.
* Remaps interpolation between keyframes.

### Twisted Modifier

The Twisted modifier is a future transform-focused modifier for limbs and/or
replay/form targets. Conceptually, it applies progressive rotational influence
from a configured direction or vector.

Possible controls:

* Direction/vector.
* Intensity.
* Falloff.
* Affected limb set.
* Mirror toggle for limbs that support mirrored movement/rotation.
* Limb blacklist to exclude specific bones from the effect.

This modifier is most useful when applied to a group of limbs or a structured
form rig. It depends on reliable metadata about bone hierarchy, mirror pairs,
and per-limb transform capabilities.

### Array Modifier

The Array modifier is a future visual duplication modifier inspired by Blender's
array modifier.

It would create visual replicas of selected limbs, forms, or compatible targets
using configurable offsets.

Possible controls:

* Count.
* Translation offset.
* Rotation offset.
* Scale offset.
* Per-copy falloff.
* Whether copies inherit child limbs/forms.

This should be treated as a visual/runtime effect unless a future bake feature
is explicitly added.

### Custom Shaders Modifier

The Custom Shaders modifier is a future research feature. It would allow
specific forms or limbs to use custom shader code, such as portal-like effects,
texture distortion, geometry distortion, or other stylized material effects.

The design inspiration is Photon 2, which provides in-game VFX editing,
timeline-controlled effects, shader graphs, post-processing, and animatable
material data. Photon is useful as a reference for authoring workflows and
shader-driven effects, but BBS should design its own architecture around the
form/limb/timeline model.

Future research should answer:

* Whether custom shaders are file-based, graph-based, or both.
* How shader parameters are declared and exposed to the UI.
* How local/global BBS variables are passed into shader uniforms.
* How this interacts with Iris, Sodium, shadow passes, transparency, and export.
* Whether custom shaders apply per form, per limb, per material, or per render
  pass.

This modifier should not be part of the initial implementation until the render
pipeline can support it safely.

## Variables Timeline

The variables timeline is a new timeline panel shown alongside the existing
timeline group. It owns named numeric tracks that can be referenced by
modifiers, formulas, and selected future systems.

Variables are split into two scopes:

* **Local variables**: stored on the selected replay.
* **Global variables**: stored on the film and shared by all replays.

The variables timeline should provide UI icons or toggles for switching between
local and global variables:

* Local mode shows variables for the selected replay.
* Global mode shows variables shared by the whole film.

When no replay is selected, local variables may be hidden or disabled, while
global variables remain available.

### Variable Names

Variables should use explicit namespaces:

```text
bbs.local.name
bbs.global.name
```

This avoids ambiguous resolution rules and makes formulas easier to understand.

Recommended naming rules:

* Names should be stable identifiers, not localized display names.
* Names should reject spaces and unsupported characters.
* UI labels can be prettier than stored IDs.
* Renaming a variable should update references or warn about broken references.

### Variable Track Type

The first version should treat variables as numeric float/double tracks.

Each variable track should support:

* Keyframes.
* Interpolation.
* Optional color/display metadata.
* Optional description or tooltip.
* Local or global scope.

Additional variable types can be researched later, but numeric variables cover
the most important modifier and formula use cases.

## Formula Parser Profiles

The formula system should prefer one shared engine with multiple capability
profiles instead of fully separate parsers.

This avoids duplicating math parsing and function behavior while still allowing
different systems to restrict what formulas can access.

### Modifier Math Profile

Used by the Math modifier.

Allowed:

* `math.*` functions.
* BBS variables: `bbs.local.*`, `bbs.global.*`.
* Current value and target component values.
* Modifier time/progress.
* Film/replay time.
* Blockbench/MoLang-style form and limb queries, when the target context
  supports them.

This profile is intended to reproduce formulas from `.bbs.json` animation data
as closely as possible when applied to compatible form/limb targets.

### Camera Math Clip Profile

Used by the camera Math clip.

Allowed:

* Existing camera math variables.
* `math.*` functions.
* Film/global time variables.
* BBS global variables.

Not allowed:

* Blockbench form/limb queries such as `q.anim_time` when they only make sense
  in a form animation context.

This keeps camera math powerful without mixing form-specific concepts into
camera clips.

## Compatibility

Old films should load without behavior changes.

If a film does not contain modifiers or variables, the runtime should behave as
if both systems are empty. New serialized blocks such as `modifiers` or
`variables` should only be written once the user actually creates data for them.

This keeps existing files clean and avoids unnecessary migration noise.

## UI Notes

The 3.0 UI may later redesign timeline tabs to use icon-only tabs for horizontal
space. That redesign is separate from this feature and should not be required
for modifiers or variables.

For the first conceptual UI:

* Use visible timeline tabs or panels named `Modifiers` and `Variables`.
* Add them to the same timeline group as the existing timelines.
* Include both panels in the window/layout visibility menu.
* The modifiers timeline follows selected replay context.
* The variables timeline can toggle between local and global scopes.

## Open Design Questions

The following questions can be answered later without changing the core idea:

* Should scale be additive, multiplicative, or offset-from-identity?
* How should modifier tracks expose grouping, folders, or bulk enable/disable?
* Should modifiers have envelopes/fade in/out by default?
* Should there be an explicit future bake command that writes modifier output
  into real keyframes?
* How should variable renaming update formulas safely?
* How should broken formula references be displayed in the UI?
* How much of Photon-style shader authoring should be file-based versus
  graph-based?

## Summary

The modifiers and variables timelines are viable for BBS 3.0 and fit naturally
with a greenfield architecture. The safest design is a non-destructive runtime
overlay:

* Existing timelines produce the base animation.
* Variables provide centralized numeric control.
* Modifiers apply replay-local additive changes.
* Form/limb math can use Blockbench-style formulas.
* Camera math can use BBS/global variables without importing form-only queries.

The result would give users a more procedural, reusable, and centralized way to
control animation while preserving compatibility with existing timeline
concepts.
