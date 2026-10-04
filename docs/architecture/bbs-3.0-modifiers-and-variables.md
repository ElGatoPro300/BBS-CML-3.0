# BBS 3.0 — Modifiers and Variables Timelines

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
* Modifiers never rewrite base keyframes during normal playback. They act as an
  additive runtime overlay, similar in spirit to pose overlay tracks.
* Forms can define modifier slots and static default values outside the film
  editor (form editor subsection).
* Modifier keyframes / timeline animation remain **per replay**.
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
2. Evaluate global and local variable tracks for the current film tick.
3. Resolve each form's modifier stack: form defaults + replay-local keyframes.
4. Evaluate modifiers bottom-to-top as an additive overlay.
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

## Modifier Ownership Model (Hybrid)

### Form owns slots and static defaults

Each `Form` contains a `ModifierStack`: an ordered list of modifier instances
with static parameter values (defaults). This is editable from a dedicated
**Modifiers** subsection in the form editor, with or without a film open.

These defaults behave like other form properties: they travel with the form
asset and can be configured offline.

### Replay owns modifier keyframes

When a form belongs to a replay, the **Modifiers timeline** exposes that form's
modifier stack for animation. Keyframe tracks that animate modifier parameters
are stored on the **replay** (same idea as form-property keyframe channels on
replays today).

```mermaid
flowchart TD
    subgraph Form["Form (slots + defaults)"]
        MS["ModifierStack"]
        M1["ShakeModifier defaults"]
        M2["OutlineModifier defaults"]
        MS --> M1
        MS --> M2
    end

    subgraph Replay["Replay (animation context)"]
        TL["Modifier Timeline"]
        KF1["Shake parameter keyframes"]
        KF2["Outline parameter keyframes"]
        TL --> KF1
        TL --> KF2
    end

    M1 -.->|"defaults + exposed params"| KF1
    M2 -.->|"defaults + exposed params"| KF2
```

### Two editing surfaces

| Surface | When it is used | What it allows |
|---|---|---|
| **Form Editor → Modifiers** | Editing a form directly (no replay required) | Add/remove modifiers, configure scope, set static defaults, reorder stack |
| **Modifier Timeline** | Inside a film with a replay selected | Animate parameters with keyframes, reorder stack (drag handle / move up-down menu), compact/expanded track display, temporal envelopes |

### Copy / reuse behavior

* Copying a form into another replay copies **modifier slots and static defaults**.
* The destination replay starts **without** modifier keyframes until the user
  animates them in that replay's Modifiers timeline.
* This keeps form portability without forcing shared animation curves across
  every replay that uses the same form.

### Advantages

* Offline configuration of modifiers as form-level tools.
* Per-replay independence for animated modifier curves.
* Consistency with existing BBS patterns (form properties + replay keyframe
  channels).
* Timeline remains a view/animation layer, not the sole owner of modifier
  definitions.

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

* `FORM`
* `LIMB`
* `BODY_PART`

**Not supported as a modifier scope:** Replay/entity root world position.

Replay-root motion stays on existing replay position/rotation tracks. If a user
needs to remap or override form XYZ via modifiers, use:

* a **Math** modifier on form transform components, and/or
* a future **Remapper** modifier (inspired by the camera Remapper clip).

### One scope per modifier track

A modifier with scope **Limb** can select **multiple limbs** (e.g. `left_arm` +
`right_arm`), but it cannot mix Limb with Form in the same track.

> **Rule**: If you want the same effect on the whole Form AND on a specific
> limb with different parameters, use **two separate modifier tracks**.

### Visual rig mini-tree for selection

Instead of only flat checkboxes, the UI shows a visual outline of the model's
rig where the user can select and deselect elements:

```
┌─ Modifier: Shake ──────────────────────────────┐
│  Scope: [Limb ▾]                                │
│  ┌─ Rig Selection ──────────────────────────┐   │
│  │  Mode: [● Whitelist  ○ Blacklist]        │   │
│  │   root                                   │   │
│  │    ├─ body                               │   │
│  │    │   ├─ head             ☐             │   │
│  │    │   ├─ left_arm         ☑             │   │
│  │    │   ├─ right_arm        ☑             │   │
│  │    │   └─ ...                            │   │
│  │    └─ [Body Parts]                       │   │
│  │  [Select All] [Clear All] [Invert]       │   │
│  └──────────────────────────────────────────┘   │
└─────────────────────────────────────────────────┘
```

Tree behavior:

* Built dynamically from the model/rig assigned to the form.
* Only shows interactive checkboxes for elements relevant to the current scope.
* **Whitelist** (default): only selected elements receive the effect.
* **Blacklist**: all elements receive the effect except selected ones.
* Scope **Form**: applies to the whole form root, with an optional
  "Include child body parts" toggle.

### Target filter data model

```java
public enum ModifierScope
{
    FORM,
    LIMB,
    BODY_PART
}

/**
 * Domain-pure filter determining which elements within a scope
 * are affected by the parent modifier.
 * Serializes via the Value system. No Minecraft imports.
 */
public class ModifierTargetFilter extends ValueGroup
{
    public final ValueEnum<ModifierScope> scope;
    public final ValueBoolean useBlacklist;       /* false = whitelist (default) */
    public final ValueStringList selectedIds;     /* limb names or body part IDs */
    public final ValueBoolean inheritChildren;    /* Form scope: propagate to child BPs */

    public boolean matches(String elementId)
    {
        boolean listed = this.selectedIds.contains(elementId);

        return this.useBlacklist.get() ? !listed : listed;
    }
}
```

### Component selection

Within a chosen scope, modifiers may still select numeric/transform components
(`x` / `y` / `z`, rotation axes, shape-key value, etc.):

* UI checkboxes generated from the target metadata.
* Efficient internal representation (flags / stable component IDs).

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
| **Move track up** | Swaps this track with the one above (toward the top of the list / later in evaluation). Disabled when the track is already at the top. |
| **Move track down** | Swaps with the track below (toward the bottom / earlier in evaluation). Disabled when already at the bottom. |

Other standard timeline actions (copy/paste keyframes, remove modifier, etc.)
remain on the same menu as implemented for other timelines.

**Drag reorder (track header)**

* Each modifier track row exposes a **drag handle** icon at the **far left** of
  the track title zone, visually consistent with existing timeline toolbar drag
  grips (`bbs.ui.timeline_toolbar.drag` pattern).
* Press-drag on the handle reorders the track in the list; release commits the
  new stack order (same data model as move up/down).
* Dragging should not steal focus from keyframe editing on the right side of the
  panel when the gesture starts on the handle only.

**Consistency**

* Context menu moves and drag reorder must produce the same stack indices as
  reordering in **Form Editor → Modifiers** when both surfaces edit the same
  stack.
* Form editor may use a simpler list UI, but stack order semantics stay identical.

### Track header controls (hover icons)

The left **track title** strip for each modifier row has two optional icons,
shown only while the pointer hovers that track's title area (not the keyframe
lane on the right):

```
┌─ Modifiers timeline — track title strip (hover) ─────────────┐
│  [::] [≡]  ☑ Shake · Limb · …                    (keyframes) │
│   ^    ^                                                     │
│ drag  compact/expanded                                       │
└──────────────────────────────────────────────────────────────┘
```

| Control | Placement | Interaction |
|---|---|---|
| **Drag handle** | Leftmost in the title strip | Reorder stack (see above). |
| **Compact / expanded mode** | Immediately to the right of the drag handle, still left-aligned before the track title | **Icon button** (not a toggle switch). Clicks cycle or flip between compact and expanded display for that modifier only. |

**Visibility and color**

* Both icons are **hidden by default**.
* They appear when the cursor hovers the **individual track row** in the
  left-hand title/name region.
* Default icon tint: **muted white-gray** (timeline chrome secondary color).
* On hover over the icon itself: **full white** (primary interactive affordance).

**Compact vs expanded modes**

| Mode | Behavior |
|---|---|
| **Compact** (default) | One track / keyframe package holding all animatable parameters of that modifier together |
| **Expanded** | Parent track with nested child tracks, one per animatable parameter |

The mode icon should reflect the current state (two distinct glyphs or one icon
with a subtle expanded-state variant — exact art TBD). Behavior matches the
Image camera clip pattern: single bundled keyframe package vs per-property
channels.

Expanded-mode parent track:

* Remains the modifier header (enable, reorder, scope summary).
* Child tracks indent under the parent in the track list.
* Parent may still expose shared controls (`enabled`, `envelope`) when useful;
  animatable parameters live on child tracks.

Persistence: compact vs expanded is **per modifier instance** on the replay
timeline (or form defaults where applicable), stored in modifier/timeline UI
state without changing evaluation semantics.

### Additive overlay rule

Default mental model:

```text
finalValue = baseValue + modifierOverlay
```

* Transform/data modifiers contribute deltas (or documented scale semantics).
* Root form values are not overwritten by default.
* Stored base keyframes are not edited unless a future explicit bake feature is
  added.
* Non-additive modes, if ever needed, must be explicit per modifier.

### Stack order and modifier interactions (Blender-like)

The modifiers timeline is intentionally **order-dependent**, similar to Blender's
modifier stack: moving a track up or down changes the final result when modifiers
compose or fork the same target.

**Visual ↔ evaluation mapping**

* The track list order is the **stack order**.
* **Bottom track = applied first** (index 0 in `ModifierStack`).
* **Top track = applied last** (closest to the final result the user sees).
* Reordering tracks in the Modifiers timeline (or in the form editor stack list)
  must change evaluation order 1:1.

**Single pass, bottom → top**

Evaluation walks the resolved stack **once**, in list order. Each enabled modifier
calls `evaluate(ModifierContext ctx)` (and, for render-integrated types, may
also register hooks on `RenderModifierState`). Pipeline category (`DATA` vs
`RENDER`) describes *what* a modifier writes, not a separate global phase that
ignores stack position.

```text
base state
  → modifier[0] (bottom)
  → modifier[1]
  → …
  → modifier[n-1] (top)
  → final numeric state + final render graph / instances
```

This is required so pairs such as **Shake + Array** vs **Array + Shake** can
differ visually.

**Same-target DATA stacking**

When multiple **DATA** modifiers affect the same scoped target/components:

* They run in stack order; each sees the context produced by modifiers below.
* Default composition remains **additive** on the shared `deltaBuffer` unless a
  modifier documents a different mode (for example explicit multiply-scale).
* Later modifiers may read `getFinalValue()` / prior deltas when evaluating
  formulas (Math, Sequencer).

**Order-dependent pairs (examples)**

| Stack (bottom → top) | Typical visual outcome |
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
[how-to-modifier.md](how-to-modifier.md). Each new `IModifierType` should
document stack behavior, pipeline writes, instance awareness, and 2–3
order-dependent examples before registration. This file stays the architecture
reference; the how-to is the living implementation guide.

---

## Modifier Categories (Pipeline + UI)

Modifiers use **two independent category axes**.

### Pipeline category (architecture)

Determines how the modifier integrates with evaluation and rendering:

```java
public enum ModifierPipelineCategory
{
    /** Writes numeric deltas into ModifierContext (transform, shake, math, etc.) */
    DATA,

    /** Produces RenderModifierState consumed by client adapters (outline, array, shaders) */
    RENDER,

    /** Future catch-all that does not fit cleanly into DATA or RENDER */
    EXTRA
}
```

Rules:

* **DATA** modifiers write additive deltas (or documented numeric ops) through
  `ModifierContext`.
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

    Modifier createInstance();
}
```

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
    /** Bottom-to-top evaluation (index 0 applied first). */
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
* Scale overlay semantics TBD (additive delta vs multiply vs offset-from-identity).

### Shake Modifier

* Pipeline: **DATA**
* UI: **Transform**
* Procedural oscillation/noise on selected components (amount, speed, phase,
  component mask, optional envelope).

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
* Result contributes as an additive overlay.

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

    loop Each enabled modifier in stack order (bottom → top)
        Stack->>Stack: Filter by scope/selection
        alt DATA modifier
            Stack->>Stack: evaluate() updates deltaBuffer / context
        else RENDER / instance modifier
            Stack->>Stack: evaluate() updates RenderModifierState / instances
            Stack->>Render: optional beforeRender hooks
        end
    end

    Stack->>Stack: Resolve final numeric values from context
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
  maps) are written only when the user creates data for them.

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
```

Window/layout visibility should include both Modifiers and Variables panels.
Icon-only timeline tab redesign remains a separate 3.0 UI task.

---

## Open Design Questions

* Per-instance evaluation API on `ModifierContext` (index, count, seed) for
  Array + procedural modifiers.
* Exact scale overlay semantics (add / multiply / offset-from-identity).
* Compact/expanded icon glyphs and whether click toggles vs cycles modes.
* Whether expanded parent track always binds to `envelope` or `enabled`.
* Keybind shortcuts for move track up/down (optional; context menu + drag are v1).
* Remapper modifier details (value remap curve UI, target binding).
* Whether Illusions migration is a hard goal for modifiers v1 or later.
* Variable rename propagation UX.
* Custom shader authoring model (files vs graphs) and Iris interaction.

---

## Summary

The Modifiers and Variables systems for BBS 3.0 are a non-destructive runtime
overlay with a hybrid ownership model:

* Forms own modifier slots and static defaults (editable outside the film).
* Replays own modifier keyframe animation (Modifiers timeline).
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

This keeps the original intent (procedural, reusable, centralized control) while
remaining compatible with existing timelines and 3.0 architecture rules.
