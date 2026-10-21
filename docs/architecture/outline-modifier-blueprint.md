# Outline modifier — blueprint

> **Status:** **Blueprint, decisions of composition and migration signed off in conversation; nothing implemented.** Phases **O0–O5**.
> Related: [modifier-effects-architecture-blueprint.md](modifier-effects-architecture-blueprint.md) (capabilities, draw effects), [how-to-modifier.md](how-to-modifier.md), [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md), [draw-order-modifier-blueprint.md](draw-order-modifier-blueprint.md) (the other modifier that feeds a per-limb table to the renderer), [bobj-soft-transparency-blueprint.md](bobj-soft-transparency-blueprint.md) (bone filter over BOBJ draws).

## 1. Problem

The outline of a model form is six properties of `ModelForm` (`outline`, `outline_color`, `outline_thickness`, `outline_rainbow`, `outline_rainbow_speed`, `outline_rainbow_scale`), read by `ModelOutlineRenderer`:

- It applies to the **whole form** (and, through the scope of the root, to the forms attached to it); a single limb cannot have an outline, or a different one.
- Every model form and body part carries the six tracks in the replay timeline, used or not, which saturates it.
- It only exists on model forms.

An outline is an overlay on how something is drawn, stackable and per target: what the modifier system is for.

## 2. Idea

A modifier **Outline** (same name, category Appearance) with the same parameters, scopes **FORM** and **LIMB**, keyframed in the modifier timeline. The six form properties, their tracks and their editor section go away, and every form already saved with an outline is **migrated** into the modifier when it loads.

## 3. Decisions

| # | Decision |
|---|---|
| D-O1 | **Name and parameters:** Outline; `color` (with alpha), `thickness` (pixels, 0 to 16), `rainbow` (boolean, held between keys), `rainbow_speed`, `rainbow_scale`; the modifier's own `enabled`/mute replaces the old `outline` boolean. Defaults as today (white, 2 px, rainbow off, speed 1, scale 1). All numeric parameters keyframeable. |
| D-O2 | **Scopes:** FORM (the owner form, as the property did) and LIMB (the Limb selector: bones of the model, `self`, nested body parts). Compatibility: model forms for FORM; LIMB needs `BONE_TRANSFORM` with geometry (`LIMB_WITH_GEOMETRY`) and is **not offered for mob forms** in v1 (their parts are drawn by the vanilla renderer). Billboard, item and other forms: out of scope of v1. |
| D-O3 | **Composition (signed off):** the masks **add** (a limb is in the outline if any Outline modifier reaches it) and, per limb, the style (color, thickness, rainbow) is the one of the **last modifier in stack order that touches it**. The renderer keeps one group per distinct style (it already supports several, `OutlineView#addGroup`). |
| D-O4 | **Migration (signed off):** forms, model blocks, films and states saved with the old properties are converted when they load, and the pattern is written down as the **reference for the migration of any other property into a modifier** (section 6). |
| D-O5 | **Plumbing:** a new capability on the modifier (working name `IOutlineModifier`) that writes into a per-frame table (bone to style); the table travels in the render context of the form as an optional field, `null` when no Outline modifier is in the stack. It shares its carrier with the Draw Order table (a small per-form "render hints" holder), so a new render modifier does not add a field to `FormRenderingContext` each time. |
| D-O6 | **Propagation:** a FORM-scope Outline reaches the body parts of the form, as the root style does today through the scope of `ModelOutlineRenderer`; whether this stays a rule or becomes a `propagate` option like the Trail's is settled in O0. |
| D-O7 | **Trail copies:** to be settled in O0 (candidates: copies carry the outline of the form, or the outline is only drawn for the original). The copy context is built by `TrailCopies#copyOf`, so the table would have to be copied with it. |

## 4. Design

**Domain (main source set, zero `net.minecraft`).**
- `OutlineStyle` (record: color ARGB, thickness, rainbow flag, speed, scale) with the clamping the renderer does today (`finite`, 0 to 16, 0.1 to 10, 0 to 10).
- `OutlineTable`: bone key (or the form itself) to style; `add(target, style)` replaces the style of that target (last wins) and the set of keys is the mask; reusable, no allocation per frame. Pure functions that merge the contributions of several modifiers in stack order; covered by `tools/check_outline.py` (the last style wins per limb, masks add, an empty table is the identity, alpha 0 or thickness 0 contributes nothing).
- `OutlineModifier` and `OutlineModifierType` (registered in `BBSMod` next to Shake, Variables and Trail) with the target filter of the Limb scope, exposed variables (instance, writable: `color`, `thickness`, `rainbow_speed`; the rules of the Variables modifier could drive them) and the "?" catalog entry required by `how-to-modifier.md`.

**Capability and walk.** `IOutlineModifier#contributeOutline(OutlineTable, ModifierEnv)` runs where the pose walk runs, with the modifier's own tick, after the muted, enabled and envelope checks; the result is put in the render context as the render hints of the form.

**Renderer (client).** `ModelOutlineRenderer#begin(Form, ...)` stops reading the six properties of `ModelForm`: it takes the table of the context and opens one `Group` per distinct style. `captureModel` (and `captureLayer`, for what the vanilla layers draw) draw the mask of the model with the matching group.
- **FORM scope:** the mask is the whole model, as today.
- **LIMB scope, cubic models:** the mask draws only the groups of the table, with the same snapshot-and-restrict machinery as the soft limbs (`ModelPoseSnapshot#restrictVisible`); a limb with several styles draws once per style.
- **LIMB scope, BOBJ:** the mask draws the bone ranges of the table through the bone filter of `BOBJModelVAO` (`setBoneFilter`); vertices shared by two bones belong to the bone with the most weight on them.
- **Mob forms:** FORM scope only (the layers of the vanilla renderer go through `captureLayer`).

**UI.** The modifier panel (`UIOutlineModifierPanel`, the client descriptor and the Limbs selector, as for Shake) replaces `UIModelOutlineOptions`; the outline section of the model form editor and of the creator properties panel (`UICreatorPropertiesPanel`) is removed. Strings (`bbs.ui.forms.editors.modifiers.outline.*`) in the **22 languages**, real translations reviewed per language; the old `bbs.ui.forms.editors.model.outline.*` keys are removed.

## 5. Phases

One phase per request.

| Phase | Level | Content | Done when |
|---|---|---|---|
| **O0** | **Low** | Read-only: the exact saved formats (form data, replay property tracks, model block, animation state), how `ModelOutlineRenderer`, `OutlineView` and `OutlineTargets` use the scope and the groups, what the picking, shadow and offscreen paths do, how the Trail copies draw, what 2.2 has (functional spec), and the user of the properties in `UICreatorPropertiesPanel`. Settle D-O6 and D-O7. | The open decisions are closed in this file. |
| **O1** | **Medium** | Domain: `OutlineStyle`, `OutlineTable`, the merge policy and its check; `OutlineModifier` + type (data only, registered, serializable, no UI, no render). | The check passes and a modifier can be created and saved. |
| **O2** | **High** | Capability, walk and render hints in the context; `ModelOutlineRenderer` reads the table; FORM scope draws as the property did; the panel, descriptor and strings (22 languages). Both the property and the modifier work during this phase, so the output can be compared. | An Outline modifier on a form draws what the property drew. |
| **O3** | **High** | LIMB scope: restricted mask for cubic models (several styles per limb) and for BOBJ (bone filter); compatibility for mob forms; per-limb composition (D-O3). | An outline on one limb, and two outlines with different styles on different limbs. |
| **O4** | **High** | Migration (section 6) and removal: the six properties, their tracks, `UIModelOutlineOptions`, the creator section and the old strings. | A form, a model block and a film saved with the property open with the modifier and look the same. |
| **O5** | **Low** | Closure: checklist below, docs rows, how-to note ("how a property becomes a modifier"). | Checklist verified. |

## 6. Migration (reference pattern)

Goal: whatever was saved with the old property keeps working without the user doing anything, and the next save writes only the new data.

1. **Where.** On load, in the form data reader (`Form#fromData` and the data of a form inside a film, a model block or an animation state), before the values are applied: a **legacy reader** looks for the old keys in the map (`outline`, `outline_color`, ...). If `outline` is true it builds an Outline modifier from them (`color`, `thickness`, the rainbow values) with scope FORM, appends it to the form's modifier stack when no Outline modifier with that origin exists yet (**idempotent**: loading the same data twice, or data that already has the modifier, does not add a second one), and then ignores the old keys. Nothing is written back by the load: the first save drops them.
2. **Keyframes.** A film or state may key the old properties as replay tracks (a property path ending in `outline_*`, on the root form or on a body part path). The same legacy reader converts each track into the keyed parameter of the modifier it created (same ticks, values and interpolation; the boolean `outline` track becomes the keyed `enabled` of the modifier). The exact format of those tracks and of the keyed modifier channels (by instance id) is confirmed in O0. A track that cannot be mapped is kept in a log line and dropped, never crashes the load.
3. **Body parts.** The conversion runs per form, so a model form inside a body part gets its own modifier on its own stack.
4. **Undo and the editor.** The conversion happens at load, so it is not an undo step. The editor shows the modifier like any other.
5. **A test per format,** with the old data as fixtures: an old form, an old film with keyed outline tracks, a model block, data that has both, and a second load.
6. **Reuse.** The legacy reader is a small registry of `property keys -> modifier factory + track mapping`, in the modifiers package, so another property that becomes a modifier registers one entry; it is documented in `how-to-modifier.md` in O5.

## 7. Risks and limits

- **Keyed property tracks** are the part most likely to hide a surprise (the path format, body-part prefixes, tracks of copies of a film); that is why O0 reads them before any code.
- **Mask by dominant bone (BOBJ):** a vertex shared by two bones goes to one of them, so the edge of a limb outline follows the weights, like the per-bone textures do.
- **Soft queue and picking:** the mask is captured while the model draws; a form drawn later by the soft queue must still capture (O0 checks how `captureModel` behaves for the deferred draws of cubic and BOBJ models); picking and the shadow pass keep skipping outlines.
- **Cost:** one mask draw per distinct style per frame; the common case (one style) costs what it costs today.
- **Mobs** have no limb scope in v1; billboard, item and other forms are a later step.

## 8. Verification (O5 checklist)

1. An Outline modifier with FORM scope on a model form looks like the old property (color, thickness, rainbow, alpha) in the world, in the editor preview and offscreen.
2. LIMB scope on one limb of a cubic model: only that limb outlines; two modifiers with different colors on different limbs; a limb in two modifiers takes the last one.
3. The same on a BOBJ (emoticon) model.
4. Keyframes: the thickness and the color animate on the modifier timeline; the rainbow switches at the key.
5. A form, a model block and a film saved before the change open with the modifier and look the same; saving and reloading does not add a second modifier.
6. The six old tracks no longer appear in the timeline; the timeline of a form with no outline is lighter.
7. Mob form: FORM scope works, LIMB is not offered.
8. Trail copies, picking, the shadow pass and a shader pack behave as decided in O0.
9. The strings in several languages.
