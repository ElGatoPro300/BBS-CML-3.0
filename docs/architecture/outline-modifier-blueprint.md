# Outline modifier — blueprint

> **Status:** **O0 ✅ (read-only, section 9), O1 ✅ (section 10), O2 ✅ (section 11), O3 ✅ (section 12), O4 ✅ (section 13), O5 ✅ (section 14). All phases implemented; in-game verification of O2 to O4 pending (checklist in sections 8 and 13). **O6-0 ✅, O6-1 ✅ (section 15). In-game verification of the rules pending.**: Variables rules on the Outline.** Decisions of composition and migration signed off in conversation; D-O6 and D-O7 settled by O0. Phases **O0–O5**.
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
| D-O3 | **Composition (signed off; superseded by D-OG11, see [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) section 20: several outlines on one limb now all draw, in layers, the one lower in the stack on top):** the masks **add** (a limb is in the outline if any Outline modifier reaches it) and, per limb, the style (color, thickness, rainbow) is the one of the **last modifier in stack order that touches it**. The renderer keeps one group per distinct style (it already supports several, `OutlineView#addGroup`). |
| D-O4 | **Migration (signed off):** forms, model blocks, films and states saved with the old properties are converted when they load, and the pattern is written down as the **reference for the migration of any other property into a modifier** (section 6). |
| D-O5 | **Plumbing:** a new capability on the modifier (working name `IOutlineModifier`) that writes into a per-frame table (bone to style); the table travels in the render context of the form as an optional field, `null` when no Outline modifier is in the stack. It shares its carrier with the Draw Order table (a small per-form "render hints" holder), so a new render modifier does not add a field to `FormRenderingContext` each time. |
| D-O6 | **Propagation (settled in O0):** a FORM-scope Outline covers the whole subtree of its form (body parts of any kind), as the root style does today; a descendant form that has its own Outline modifier takes over **its** subtree (nearest owner wins), which today is impossible because the root swallows it. No `propagate` option. |
| D-O8 | **Color keyframes (found in O1):** the modifier parameter system keys only floats, booleans, ints and enums; a color can be overridden by a Variables rule (`ModifierParamResolver#resolveColor`) but has **no keyed source**. The old `outline_color` track is a keyed color, so O2 adds the keyed color to the modifier: four float channels (`color/r`, `color/g`, `color/b`, `color/a`) read by a keyed `resolveColor` and edited from the color picker of the panel, and O4 maps the old color track onto them. Until then the color of the modifier is the stored value. |
| D-O7 | **Trail copies (settled in O0):** copies keep the outline of the form (each copy draws through the normal form path), with its alpha multiplied by the opacity of the copy, and a copy that is hidden has none; today they outline at full alpha whatever the opacity of the copy. The table is copied with the context (`TrailCopies#copyOf`). |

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
| **O0** ✅ | **Low** | Read-only: the exact saved formats (form data, replay property tracks, model block, animation state), how `ModelOutlineRenderer`, `OutlineView` and `OutlineTargets` use the scope and the groups, what the picking, shadow and offscreen paths do, how the Trail copies draw, what 2.2 has (functional spec), and the user of the properties in `UICreatorPropertiesPanel`. Settle D-O6 and D-O7. | The open decisions are closed in this file. |
| **O1** ✅ | **Medium** | Domain: `OutlineStyle`, `OutlineTable`, the merge policy and its check; `OutlineModifier` + type (data only, registered, serializable, no UI, no render). | The check passes and a modifier can be created and saved. |
| **O2** ✅ | **High** | Capability, walk and render hints in the context; `ModelOutlineRenderer` reads the table; FORM scope draws as the property did; the panel, descriptor and strings (22 languages). Both the property and the modifier work during this phase, so the output can be compared. | An Outline modifier on a form draws what the property drew. |
| **O3** ✅ | **High** | LIMB scope: restricted mask for cubic models (several styles per limb) and for BOBJ (bone filter); compatibility for mob forms; per-limb composition (D-O3). | An outline on one limb, and two outlines with different styles on different limbs. |
| **O4** ✅ | **High** | Migration (section 6) and removal: the six properties, their tracks, `UIModelOutlineOptions`, the creator section and the old strings. | A form, a model block and a film saved with the property open with the modifier and look the same. |
| **O5** ✅ | **Low** | Closure: checklist below, docs rows, how-to note ("how a property becomes a modifier"). | Checklist verified. |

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

## 9. O0 findings ✅

Read-only; no code changed.

**Saved formats**
1. **Form data.** `ModelForm` declares the six values (`outline`, `outline_color`, `outline_thickness`, `outline_rainbow`, `outline_rainbow_speed`, `outline_rainbow_scale`); a saved form holds them as keys of its map. `Form#fromData` already has a migration step before `super.fromData`: the key renames of `FormPropertyAliases` (old name to canonical name) and the old body-part layout. That registry only renames, so the structural conversion (properties to a modifier) is a **second legacy reader at the same place**, which is where the reusable pattern of section 6 plugs in. The model block keeps four forms (`form`, `formThirdPerson`, `formInventory`, `formFirstPerson`) and reads each through `FormUtils.fromData`, so it is covered by the same hook.
2. **Replay tracks.** A film keeps the keyed form properties in `Replay#properties` (`FormProperties`): channels in a map by the **path string** of the property (`FormUtils.getPropertyPath`), so `outline_thickness` on the root form and a prefixed path for a body part. The keys of modifiers live in `Replay#modifierKeyframes` (`ModifierKeyframeMaps`) under `instances/<instanceId>/<bank>/<param>` (banks `compact` and `expanded`, see `ModifierKeyframePaths`); film-only modifiers are in `Replay#contextModifiers`; `AnimationState` also has its `ModifierKeyframeMaps`. The `Replay` owns its form, so a replay can migrate the form and its tracks together: build the modifier on `form.modifiers`, move each old channel into `modifierKeyframes` under the new instance id. The bank to use is the one `ModifierKeyframeBankSeeder` picks for a new modifier (to confirm when writing O4, with a fixture).
3. **2.2 data.** In 2.2 `outline` and `outline_color` belong to **every** form (`Form`, traced by `FormOutlineRenderer`, default color yellow `1, 0.85, 0, 1`), not only to model forms, with no thickness or rainbow. 3.0 declares them only on `ModelForm` (default white). Data from 2.2 with `outline` on another form type is ignored today and stays ignored (the modifier is for model forms in v1); on a model form the reader maps `outline` and `outline_color` and leaves the other values at their defaults.

**Renderer**
4. **Scope and propagation.** `FormRenderer#render` opens `ModelOutlineRenderer#begin(form, ui, picking)` around `render3D` and the body parts. `begin` returns no group for picking and for the Iris shadow pass, and **if a group is already active for the same offscreen state it returns the existing one without reading the form**: everything drawn inside an outlined root (any body part, including item and mob forms, through `captureLayer`) joins the root's mask and the style of a descendant is ignored. That is the origin of D-O6.
5. **Groups.** `OutlineView#addGroup(thickness, jitteredScene)` already gives each style an id (`OutlineStyle` uniform: id, thickness, speed, scale) and the world view, the preview views and the offscreen views are separate, so several styles in one frame need no renderer change beyond opening one group per distinct style. One group per root per frame today.
6. **Capture.** `ModelFormDrawPipeline#renderGeometry` calls `captureModel` right after the mesh is submitted, **immediately** (not through the soft queue), so a form drawn later by the soft queue still gets its mask, and the pose of the armature or the groups is the one of the moment: the restricted per-limb mask can use the live state. `captureModel` redraws the model with `BBSPrograms::getOutlineMask` through `ModelInstance#render` (cubic and BOBJ alike); `captureLayer` (from `RenderLayerMixin`) copies the buffers of the vanilla layers, which is how mobs, armor and held items reach the mask and why they have no limb scope.
7. **UI.** `UIModelOutlineOptions` is used only by `UIModelFormPanel`; the `MODEL_OUTLINE_THICKNESS` label in `UICreatorPropertiesPanel` is a reused string for the shapes of the creator, not a user of the form properties. `ModelFormUiPreview` calls `begin(form, true, false)` for the editor preview (its own view from the pool).
8. **Trail copies.** The film, live and preview adapters call `FormUtilsClient.render(form, copyContext)` per copy, which goes through `FormRenderer#render` and `begin` again: each copy opens its own group with the **form's** color (alpha included), independent of the opacity of the copy, hence D-O7. `TrailFormRenderer` has an unrelated `outlineSize` for the debug box.

**Consequences for the plan.** No new open decision. O1 and O2 stay as written. O2 adds that `begin` takes its style from the modifier table (nearest owner wins, D-O6), and the copy alpha rule (D-O7). O4 starts from the formats above: a legacy reader beside the alias step in `Form#fromData`, and the per-replay conversion of channels into `modifierKeyframes`; the fixtures are an old form, a model block, an old film with keyed `outline_*` tracks (root and body part) and data from 2.2.

## 10. O1 implementation notes ✅

- **Package `modifiers/outline` (main, zero `net.minecraft`):**
  - `OutlineStyle` (record: ARGB color, thickness, rainbow flag, speed, scale) with `OutlineStyle.of`, which brings every number into the range the renderer accepts (thickness 0 to 16, speed 0 to 10, scale 0.1 to 10, a non-finite number falls back to its default), `DEFAULT` (white, 2 px, rainbow off, 1, 1: what the old properties defaulted to) and `isVisible` (not fully transparent and not zero thick).
  - `OutlineTable`: the merge of D-O3. `contribute(style, limbs, form)`: a style that draws nothing contributes nothing; a **form** contribution clears the table and sets the form style (it touches every limb); a **limb** contribution sets the style of each of its limbs (last wins, masks add). `styleOf(limb)` returns the limb's own style, else the form's, else `null`; also `coversForm`, `formStyle`, `limbs`, `distinctStyles` (one renderer group per distinct style) and `targetsOf(style)`; `clear` makes it reusable per frame.
  - `OutlineModifier` (`color`, `thickness`, `rainbow`, `rainbow_speed`, `rainbow_scale`, plus what every modifier has: `enabled`, scope, targets) with `style(keyContext, maps, tick)`: the keyed values (floats and boolean, with the Variables overrides) or the stored ones, and the color with its overrides.
  - `OutlineModifierType` (id `bbs:outline`, category Appearance, scopes Form and Limb, keyable parameters `thickness`, `rainbow`, `rainbow_speed`, `rainbow_scale`, `enabled`), registered in `BBSMod` after the Trail.
- **Not in this phase:** the panel, its descriptor and strings, the walk, the render hints and the renderer (O2), the limb mask (O3), the migration and the removal of the properties (O4). Exposed variables: none, as the type is not an instance generator (the default of `IModifierType`); revisit if a rule should drive the outline of one limb.
- **Visible side effect.** The type is registered, so the Add modifier menu lists it (with the generic label and icon, since it has no client descriptor yet) and adding it stores an Outline modifier that does nothing until O2.
- **Check:** `tools/check_outline.py` (needs the full class path, run after `./gradlew compileClientJava`): clamping, non-finite numbers, visibility, the empty table, masks adding, the last style per limb, a form modifier replacing the earlier ones, a later limb modifier over a form style, invisible styles ignored, distinct styles and their targets, `clear`, the type and its scopes, the default style of a new modifier and a save and load round trip. It passes; the project compiles.

## 11. O2 implementation notes ✅

- **Color as four float channels (D-O8).** `OutlineModifier` no longer has a `ValueColor`: it has `color_r`, `color_g`, `color_b`, `color_a` (0 to 1), all in the keyable list of the type, so the modifier timeline shows them and the keyed values come out of the usual `ModifierParamResolver#resolveFloatHost`; `getColor`/`setColor` pack and unpack ARGB. `style(...)` packs the keyed channels and then lets a Variables rule override the packed color as a whole (`resolveColor`). The check was updated.
- **Capability and walk.** `IOutlineModifier#contributeOutline(OutlineTarget, ModifierEnv)` (new, `modifiers/effects`; `OutlineTarget` = form, table, body-part prefix) and `OutlinePlayback#collect` (`modifiers/runtime`): the same stacks in the same order as the pose walk (ancestors outermost first, the form's own, then the context stack), each modifier at its own tick, with the Variables rules prepared once; it returns before any of that when no stack holds an Outline modifier, so a form without one pays a scan of its stacks. `OutlineModifier#contributeOutline` checks muted and the keyed `enabled`, and then: FORM scope contributes to the owner form only (what hangs from it follows its group); LIMB scope keeps the targets under the prefix of the form being drawn, relative to it (`limb/<bone>`; `self` means the whole form; the limbs of forms below are left to those forms). Covered by `check_outline.py`.
- **Renderer.** `ModelOutlineRenderer#begin` asks `OutlineModifiers` (client, reads the armed playback frame or the form defaults like the pose does) for the style the modifiers give the form. A form with its own modifier style **takes over its subtree even inside an outlined root** (nearest owner wins, D-O6): it opens a nested group on the same view. Without one, it inherits the group of the root as before. When the form has no modifier style the outline properties of a model form still apply, so the property and the modifier coexist until O4; the modifier wins if both are present. `Group` is built from an `OutlineStyle` now (the properties go through `OutlineStyle.of`, so the clamping is the one of the modifier). Picking and the Iris shadow pass skip outlines as before.
- **Panel and descriptor.** `UIOutlineModifierPanel` (color picker with alpha, thickness, rainbow, speed, scale; in a film or state the values go through the animatable sink, in the form editor they are stored on the modifier) and `OutlineModifierClientDescriptor` (icon `Icons.OUTLINE`, accent color, labels for the animatable parameters), registered in `ModifierClientDescriptors`.
- **Strings, 22 languages, none of them new translations.** Every new key copies, per language, a text that already existed and was already translated: the old outline section (`model.outline.title`, `color`, `thickness`, `rainbow`, `speed`, `scale`) and the color channels of the snowstorm editor (`red`, `green`, `blue`, `alpha`). Keys: `modifiers.types.bbs:outline`, `modifiers.outline.section`, `.color`, `.color_r`, `.color_g`, `.color_b`, `.color_a`, `.thickness`, `.rainbow`, `.rainbow_speed`, `.rainbow_scale`. `organize_lang.py` sorted the files; the parity check reports nothing for them. The wording of the old keys is not revisited here.
- **Not in this phase:** a LIMB-scope modifier is accepted and its table is built, but the renderer only draws FORM entries (the limb mask is O3); the migration and the removal of the properties and their editor section (O4); D-O7 is in: `begin(form, ui, picking, opacity)` takes the opacity the form is drawn with (the alpha of the color of the render context, which a fading Trail copy carries) and `OutlineStyle#withOpacity` scales the alpha of the outline by it, so a copy fades its outline and a hidden copy has none. Not verified in game.

## 12. O3 implementation notes ✅

- **`OutlinePart` and `OutlineTable#parts(opacity)` (domain).** The renderer draws one part per distinct style that still shows after the opacity: the part of the style that covers the form is "everything except the limbs that have a different style of their own" (`except`, `null` when none) and also owns the vanilla layers; every other style is "only these limbs" (`only`). A limb with the same style as the form is not left out. `OutlinePart#reaches(limb)` answers for one limb. Covered by `check_outline.py` (the form style with an override, a limb style, the same style on a limb, limbs without the form, hidden opacity).
- **Renderer.** `ModelOutlineRenderer#begin` now builds the entries from the whole table (not only the form style) and opens one group id per entry on the view (several ids per frame were already supported). `captureModel` draws the mask once per entry, restricted to the limbs of the entry **when the model is the one of the form that owns the group** (identity with `ModelFormRenderer.getModel(form)`):
  - **cubic models:** `ModelPoseSnapshot.capture(groups).restrictVisible(...)` hides the groups the entry does not reach for the mask draw and puts them back (the same machinery as the soft limbs); a group is matched as `LimbTarget.boneId(group.id)`, which is how the table keys its limbs;
  - **BOBJ models:** a bone filter over the draw (`BOBJModelVAO#setBoneFilter`, shared with the per-bone textures and the inside-the-limb pass), so a vertex belongs to the bone with the most weight on it;
  - any other model kind with no limbs: only the entry that covers the form draws it.
  A model that is not the owner's (the model of a body part attached below) joins the entry that covers the form, whole, and is not drawn by limb-only entries. `captureLayer` (armor, held items, mobs) goes to the entry that covers the form and is skipped when no entry does, so a limb-only outline never outlines the armor.
- **Composition (D-O3) in practice.** Two Outline modifiers on different limbs give two groups; a later modifier on the same limb replaces its style; a Form-scope modifier after limb ones replaces them all, and before them it is overridden limb by limb.
- **Limits.** (1) A limb scope on a mob form draws nothing: its parts are drawn by the vanilla renderer and only reach the mask through `captureLayer`, which belongs to the form entry; the scope button still offers LIMB there (the picker has no per-scope gate by form type, only a per-type one). (2) In a BOBJ model, vertices that no bone weights are not drawn by the entries that are restricted to bones (or "except" some bones). (3) A limb that is a group without geometry outlines nothing. (4) The owner is recognised by model identity, so a body part that uses the same model as its owner would also be restricted. Not verified in game.

## 13. O4 implementation notes ✅

- **`OutlineMigration` (main, `modifiers` package)** is the reference of section 6:
  - `fromLegacy(legacy, enabled)` builds the modifier from the old static values (the missing ones take the old defaults; the color is read through a `ValueColor`, so the old stored format is not guessed), with the fixed instance id `legacy_outline`.
  - `migrateForm(form, data)` is called by `Form#fromData` with the raw data after the property aliases (model forms only): it keeps what it finds in the new transient `Form#legacy` and, when `outline` was true, adds the modifier to `form.modifiers` unless one with that id is already there (**idempotent**: loading the same data twice, or already migrated data, never adds a second one). It also converts the tracks of every animation state of the form (`AnimationState#properties` and `modifierKeyframes`).
  - `migrateTracks(root, properties, maps)` is called by the new `Replay#fromData` (after the form and the tracks are loaded) and by `migrateForm` for the states. It finds the tracks whose property is one of the six (the path is the chain of body part indices plus the property id), resolves the form each one belonged to, takes its migrated modifier (or creates one, **disabled**, from `Form#legacy` when only the tracks existed), and moves the keyframes (tick, value, interpolation and curves) to the keyed parameters of the active bank: `outline` to `enabled`, `outline_thickness`, `outline_rainbow`, `outline_rainbow_speed`, `outline_rainbow_scale` to their parameters, `outline_color` to `color_r`, `color_g`, `color_b`, `color_a`. Two forms of one holder get different instance ids (the second one is regenerated), so their keys never mix. The old tracks are removed from memory, so the next save drops them; a track whose form is not a model form or whose path does not resolve is logged and dropped, never fails the load.
  - Data of 2.2 with `outline` on a form that is not a model form stays ignored, as before.
- **Removed:** the six values of `ModelForm`, `UIModelOutlineOptions` and the Outline section of the model form editor, the fallback of `ModelOutlineRenderer` that read the properties, the `MODEL_OUTLINE_*` keys that nothing uses any more (`MODEL_OUTLINE_THICKNESS` stays: the creator uses the label for its own thickness) and their texts in the 22 language files (132 lines). The renderer now reads only the table of the modifiers.
- **Check:** `tools/check_outline_migration.py` runs `OutlineMigrationCheck` with the old data as fixtures: the static values of an old form (all keys, only some keys, the toggle off), the paths of the tracks and their body part chains, and the conversion of a float track, the toggle track and the color track into the keyed channels (ticks and values kept). It passes. The glue that needs a real form (`Form#fromData`, `Replay#fromData`, the body part resolution, the states) cannot run without the game (a model form needs the settings of the mod to be built), so it is compile-verified only: **load an old form, an old model block and an old film in game** (checklist below).
- **Checklist additions for O5.** A form saved with the outline on (all values changed), a model block with an outline, a film with keyed `outline_thickness` and `outline_color` tracks on the root form and on a body part: each opens with an Outline modifier that draws the same; save and reload: still one modifier and no old tracks; a film whose form had the toggle keyed but the static value off gets a disabled modifier whose `enabled` follows the old track.

## 14. O5 closure ✅

All phases are implemented. Checks that pass after `./gradlew compileClientJava`: `tools/check_outline.py` (styles, the table, the parts, the modifier, the contribution by scope, the opacity), `tools/check_outline_migration.py` (the old data as fixtures), plus the soft transparency checks that share code with the limb mask (`check_soft_opacity.py`, `check_bobj_soft.py`); the language parity reports nothing for the outline keys.

**Behavior, as shipped**
- An **Outline** modifier (Appearance, scopes Form and Limb) has color with alpha, thickness, animated rainbow, speed and scale, all keyframeable (the color as four channels) in the modifier timeline; the six properties of the model form, their tracks and their editor section no longer exist.
- Composition: masks add, and per limb the style of the last modifier that touches it wins; a Form-scope modifier replaces what came before it. A form with its own Outline modifier takes over its subtree; a Trail copy fades its outline with its own opacity and a hidden copy has none.
- Form scope outlines the whole form (the vanilla layers included); Limb scope draws a mask restricted to the limbs: groups of a cubic model, the bones of a BOBJ model (dominant bone of each vertex).
- Forms saved with the old properties, model blocks, films and animation states open with the equivalent modifier (fixed id `legacy_outline`), the old tracks become keyed channels, and nothing is written back until the next save.

**Known limits.** A Limb scope on a mob form draws nothing (mobs only have the form entry); in a BOBJ model vertices that no bone weights are left out of the restricted entries; the owner of a group is recognised by model identity; the Limb scope is offered on every form (the picker has a per-type gate, not a per-scope one); the migration glue that needs real forms is compile-verified only; Outline on forms that are not model forms is not offered.

**In-game checklist.** The nine points of section 8 and the additions of section 13, with and without a shader pack.

## 15. O6 plan: Variables rules on the Outline (the minimal fix)

> **Status:** planned, nothing implemented. Signed off in conversation: the **minimal** version, variables of the whole modifier, not per limb.

**What the code already allows (found while planning).** `ModifierRuleTargets#list` offers a Variables rule *the animatable numeric and boolean parameters of every modifier of the host* plus the writable instance variables of their types, and `OutlineModifier#style` already reads each parameter through `ModifierParamResolver` with the overrides of the evaluation (and the color through `resolveColor`). Since O2 lists `thickness`, `rainbow`, `rainbow_speed`, `rainbow_scale`, `enabled` and the four color channels as animatable, **a rule should already be able to drive them without declaring any exposed variable**. The earlier statement that the type had to declare variables for rules to see it was incomplete: declaring them is for the "?" catalog and for the values that are not parameters, not a precondition. O6 therefore starts by checking that, and only adds what is missing.

**Decisions**

| # | Decision |
|---|---|
| D-V1 | **Granularity:** the whole modifier. An override of a rule applies to the style of that modifier, which then takes part in the composition of the table as any other. Different styles on different limbs are made with one Outline modifier per limb (each with its own rules), as agreed; no per-limb variables (unlike the Trail, whose per-limb variables are per copy and have no equivalent here, since the Outline has no instances). |
| D-V2 | **Composition with rules:** unchanged (D-O3). Two modifiers on the same limb: the last in the stack wins as a whole style (no merge field by field); the one a rule drives must come after the other, or touch other limbs. Documented in the how-to of the modifier. |
| D-V3 | **Color (settled in O6-0):** no packed `color` variable. The four channels (`color_r`, `color_g`, `color_b`, `color_a`) are already targetable and need no declaration, and a declared variable would add texts to translate in 22 languages for a convenience (one rule write instead of three or four). It can be added later without breaking anything (`resolveColor` already reads an override with the parameter id `color`). |
| D-V4 | **Where rules apply:** wherever the host passes keyframe maps with evaluation overrides (films and animation states), as for every modifier. In the form editor and live entities (`maps == null`) there are no overrides, so no rule applies there: documented, not changed. |

**Phases**

| Phase | Level | Content | Done when |
|---|---|---|---|
| **O6-0** ✅ | **Low** | Read-only, then in game: confirm that `ModifierRuleTargets#list` returns the nine parameters of the Outline; that `ModifierRuleHost#prepare` (called by `OutlinePlayback#collect` before the walk) leaves the overrides on the maps when `OutlineModifier#style` reads them, for the film and the state; how the "?" catalog decides what to show for parameters that are not instance variables; settle D-V3. | The findings are recorded here and the list of what is missing (possibly nothing) is closed. |
| **O6-1** ✅ | **Medium** | What O6-0 found missing: (a) the **limb set** of the Outline goes through `ModifierTargetWeights#resolve` (see the findings), so the "limbs" target of a rule and the keyed `targets/<limb>` weights have an effect; (b) a pure check with an overrides fixture: a rule value for `thickness` and for `color_r` reaches `OutlineModifier#style`, a rule can switch a limb in or out, a muted or disabled modifier ignores it; (c) the how-to note on the composition of D-V2. | The check passes and a rule changes the outline, and the limbs it reaches, in a film. |

**Verification (in game).** A film with an Outline modifier on the whole form and a rule `thickness = 2 + sin(tick * 0.2)`: the outline pulses. A rule on `color_r` / `color_g` / `color_b`: the color changes. Two Outline modifiers on two limbs, a rule on the first one's color: only that limb changes, the other keeps its thickness and properties. Both on the same limb: the later one wins as a whole. Muting the modifier ignores the rule.

### O6-0 findings ✅

Read-only; no code changed.

1. **Rules reach the parameters with no declaration.** `ModifierRuleTargets#list` returns, for every modifier of the host except Variables, each id of `type.getAnimatableParams()` whose value is a boolean, int or float (`typeOf`), plus the limb set (below), plus the writable declared instance variables. The Outline lists nine animatable parameters (`color_r`, `color_g`, `color_b`, `color_a`, `thickness`, `rainbow`, `rainbow_speed`, `rainbow_scale`, `enabled`), all float or boolean, so **all nine are rule targets already**. The rule UI describes them with the label of `OutlineModifierClientDescriptor#getAnimatableParamLabel`, which O2 provides.
2. **The style reads them.** `OutlineModifier#style` goes through `resolveFloatHost` and `resolveBooleanHost`, which apply the overrides left on the maps by the evaluation (`overrides.apply(instanceId, paramId, ...)`), and `contributeOutline` reads `enabled` the same way. `OutlinePlayback#collect` calls `ModifierRuleHost#prepare` (which stores the evaluated rules on the maps) before it walks the stacks. So a rule on a parameter reaches the style at the same point a keyed value does.
3. **Where it applies.** `ModifierRuleHost#prepare` returns at once when `maps == null`: with no keyframe maps (the form editor and live entities) no rule is evaluated for any modifier. Films and animation states, which pass maps, are the only hosts (D-V4 confirmed).
4. **A gap: the limb set.** `ModifierRuleTargets#list` adds a `targets` target of type SET to every type that supports the Limb scope, and the rule applies it through `ModifierTargetWeights#resolve` (`applyMembership`, with the keyed `targets/<limb>` weight as the base and 0.5 as the threshold). The Trail (`TrailLimbFilter`) and the Shake call that method; **`OutlineModifier#contributeOutline` reads `targetFilter.targets` directly**, so the Outline offers a rule target that has no effect, and keyed per-limb weights do nothing either. O6-1 (a) closes it: evaluate each candidate limb (`collectCandidatePaths` of the stored targets, the keyed channels and the rule members) through `resolve` and contribute those whose weight reaches the threshold.
5. **The "?" catalog is another list.** `UIModifierVariablesCatalog` shows `ExposedVariableRegistry#variablesOf(type)`, that is, declared variables only; the animatable parameters do not appear there even though rules can write them. For the Outline the catalog stays empty by decision (D-V3 and the how-to rule 12 below): its variables are its parameters, which the rule editor lists.
6. **Unchanged:** composition (D-V2) and the fact that overrides are per modifier, never per limb.

### O6-1 closure ✅

- `OutlineModifier#contributeOutline` (Limb scope) evaluates each candidate limb (stored targets, keyed `targets/<limb>` channels, members of the rule sets from `ModifierOverrides#setMembers`) through `ModifierTargetWeights#resolve` and keeps those that reach `ON_THRESHOLD`.
- `tools/checks/OutlineCheck.java` has an overrides fixture: a rule drives `thickness` and `color_r`, does not touch another modifier, brings a limb in and takes it out, and `enabled` set to 0 switches the modifier off.
- Composition stays D-V2: the last modifier that touches a limb wins as a whole style, so the one a rule drives goes after the other.
- Pending in game: the verification paragraph of section 15.

## 16. Around the form or around every cube (December 2026)

**What.** The same parameter as the Outline (Geometry) has (`per_cube`, section 53 of [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md)): 0 only around the form (the default, what it always was), 1 around every cube, and in between the lines between the cubes have that opacity. The value (`OutlinePerCube`) and the control (`UIOutlinePerCube`) are shared; the drawing cannot be, since the Geometry outline only stops cutting the shells it already has, and this one is made on the image, where a form is one id with nothing inside.

**VC1 ✅ models.** Not verified in game. The programs were run in an off-screen OpenGL context: around the form they give the same image as before on random masks.
- *Marks.* The mask has a third target with the mark of the cube of every pixel and the opacity of the lines. It is made the first time an outline goes around the cubes, and is not drawn into in a view where none does. `OutlineCubeMarking` says the mark while a model is drawn into the mask: a limb goes in one draw per mark.
- *What is one cube* (`ModelCubeMarks`). The layers of a skin have the mark of the cube they cover, in relief too (many equal small cubes), and so do the fillers of the joints of a model that bends. A line would otherwise go around every pixel of a skin in relief.
- *What the user can ask for* (`OutlineCubeLines`; stored, not keyed, off by default). `cube_layers` gives each outer layer a mark of its own (the voxels of a limb together, not one by one), and `cube_fillers` each filler of a joint. They are two because in the bundled models both are in the bone of the cube they belong to, so choosing the limbs cannot tell them apart. The Geometry outline has no such exceptions and does not need them.
- *Meshes.* A model with weights (BOBJ) is marked by bone, the meshes of a limb are one cube, and a model built on the CPU is marked by limb.
- *The line* (`cubeLine` in `outline_composite`) lies half on each cube and does not compare their depths, so two cubes on one plane (an arm and the torso from the front) have a steady line too. **The Geometry outline has none there**: signed off by the user.
- *Same plane.* The marks move the depth of the mask by up to 21 steps of the buffer, so two layers on one plane do not mix their marks.
- *Body parts* that are models are marked apart from their owner, so the joint has a line. What has no mark (a billboard, a shell of the Geometry outline) has no line around it inside the silhouette.

**VC2 ✅ mobs, blocks, items and structures.** Not verified in game. The cubes were found right in 17 models of the game (posed, some with armor, wool or a charge) and in made-up meshes, and the program of the mask was run in an off-screen OpenGL context.
- *Finding the cubes* (`QuadCubes`). What the game draws comes as the quads of a buffer, with nothing that says which cube each one is of, and the faces of a block are not even together. Two quads that share an edge and are square to each other are of one box when both go from the edge to behind the other; at the corner between a box and the one it stands on they do not. The class comment has the other rules (bent armor, planes and overlays, flat items as one piece).
- *Marks* (`CubeBoxes`, one per outline and form). A box that is drawn again, in another pass or layer, has the mark it had. A layer (the same box, evenly larger: armor, wool, a slime, a charge) has the mark of what it covers, unless `cube_layers` is on. `cube_fillers` does nothing here.
- *To the mask.* `OutlineLayerCapture` sends a mark for every vertex in the slot of the overlay. Texts have no normals, so they have no marks.
- *Armor and held items of a model form* come the same way, so they have marks of their own and a line where they meet the model.
- *Structures.* Every block is a cube, and so is every box of a stair or a fence. The marks are kept with the baked structure (`withMesh`); with a reveal or a clip they are looked for in every frame (about 4 ms for 10 000 quads, in plain Java).
- *Fixed on the way.* An opaque structure without a shader pack had **no Visual outline at all**: it is drawn from a buffer of the GPU, which the capture does not see. With an outline it is now drawn from the CPU with the same layers.
- *Limits.* Armor that bends less than one degree can have lines between its strips. Billboards, labels and the shells of the Geometry outline have no marks.
