# Overlay modifiers (Transform, Pose) — blueprint

> **Status:** **blueprint only, no phase started.** Decisions signed off in conversation (section 3); the open points are settled by OV0 (section 5). Phases **OV0–OV7**.
> Related: [how-to-modifier.md](how-to-modifier.md) (authoring contract, order, variables, form parity), [how-to-modifier-trail-variables.md](how-to-modifier-trail-variables.md) (Trail, Variables, per-copy variables), [how-to-modifier-limb-scope.md](how-to-modifier-limb-scope.md), [how-to-modifier-replay-properties.md](how-to-modifier-replay-properties.md) (the pose bindings of the Shake), [modifiers-nested-body-part-tracks-blueprint.md](modifiers-nested-body-part-tracks-blueprint.md), [modifiers-limb-form-tree-selector-blueprint.md](modifiers-limb-form-tree-selector-blueprint.md), [outline-modifier-blueprint.md](outline-modifier-blueprint.md) (the model of a blueprint with a migration and a closure).

## 1. Problem

Two needs came out of the Trail work:

- Change the **transform of a form** or **the pose of its bones** over time *as a layer on top of what the form already does*, with the same tools as any other modifier (stack order, scopes, keyframes in the modifier timeline, Variables rules). Today the only modifier that moves things is the **Shake**, an oscillation; a steady or keyed offset is a replay track, which has no stack order, no Limb scope and cannot be driven by a rule.
- Let the copies of a Trail drift (rise, spread, rotate) as they age.

Adding "animated offset" options to the Trail would crowd it. The proposal is a new **category of modifiers, Overlay**: modifiers that behave like the overlay tracks of a replay (always **additive**, never replacing a base value) but live in the modifier stack.

## 2. Idea

A category **Overlay** in the Add modifier menu with two types for now (more can follow):

- **Overlay Transform:** an additive delta on the **base transform** of a form (the one of the *Transform* track of every form), in the Form scope for the form that owns the modifier, in the Limb scope for the base transforms of the form and of its body parts (not the bones of a body part).
- **Overlay Pose:** an additive delta on the **pose** of a form, as a set of keyed tracks per bone in the modifier timeline. The Form scope shows the tracks of all the bones of the form (plus the parent track of the pose, as the pose tracks of a replay do); the Limb scope (labelled **Tracks** for this type) shows a selector of body parts and bones, and only the tracks of the ticked bones.

Both are film-only, compose in stack order like the other modifiers (Blender rule) and are targets of the **Variables** modifier. Variables rules also get a better target picker (OV4).

## 3. Decisions

| # | Decision |
|---|---|
| D-V1 | **Category.** New `ModifierUiCategory.OVERLAY` (tab in the Add menu, icon, name and tooltip in the 22 languages). It is independent from the pipeline: the category groups types in the menu, and the rules below are properties of the types (D-V2, D-V3). |
| D-V2 | **Film only.** An Overlay type is offered in the modifier timeline of a **film** (replay modifiers) and never in `form.modifiers` (form editor, mob preview, model blocks) nor in animation states in v1. One capability gate on the type (`IModifierType#supportsFormModifiers`, default `true`, `false` for Overlays) is read by the picker and by **every path that can put a modifier in a form stack** (paste, drag, "add as film" and body-part promotion, ownership transfer), so none of them can leave an Overlay in a form; a pure check proves it. Existing flows that move modifiers from forms to contexts are unaffected. |
| D-V3 | **Always additive.** An Overlay never replaces a base value. Per field: translate, rotate, rotate2 add; **scale** multiplies (`base × delta`, neutral 1), as the overlay tracks of a replay already do (confirmed by OV0); pivot adds; `fix` adds and clamps to 0..1; `lighting` adds; `color` multiplies. The `texture` link of a pose bone is **not** part of an Overlay (a link has no interpolation or addition; limit L-V3). The neutral value of each field means "no change". |
| D-V4 | **Shake compatibility.** Shake and Overlays are separate types that take part in the same pose walk (`IPoseModifier`, stack order, sequential local-frame compose) and can sit anywhere relative to each other. An Overlay is a steady, keyed offset; a Shake stays the oscillation. No existing Shake behaviour changes. |
| D-V5 | **Overlay Transform reaches base transforms only.** Form scope: the transform of the form that owns the modifier. Limb scope: the base transform of the owner form and of its body parts (nested ones included, as a flat or grouped list), **never the bones** of a body part. The Limb selector for this type therefore lists forms and body parts only; its first node is "Transform base" (today's `self`). |
| D-V6 | **Overlay Pose is tracks per bone.** One keyed track set per bone (the channels the pose tracks of a replay have) plus the **parent track of the pose** (the whole pose). Form scope: the tracks of every bone of the form, plus the parent. Limb scope (label **Tracks**, D-V7): a selector of body parts and, for each, a bone tree; only the tracks of the ticked bones show. In the bone tree the first node is **"Pose base"** (not "Transform base"): ticking it shows or hides the parent track of the pose. Tracks of nested body parts go in **subgroups per body part**, so the tracks of one form never mix with the ones of another. |
| D-V7 | **"Tracks" is a label, not a new scope.** The stored scope stays `LIMB`; the inspector shows the word "Tracks" instead of "Limbs" when the modifier is an Overlay Pose (a key of its own in the 22 languages, chosen by the type, not by an `if` in the panel). No new `ModifierScope` value, no migration. |
| D-V8 | **Order (Blender rule, signed off).** Evaluation top to bottom. An Overlay before a Trail is part of what is copied (each copy carries its own moment: keyed values are read at the time of the copy). An Overlay after a Trail acts on the group/result, and with a Variables rule that reads the copy it can differ per copy. Both stacks are written and tested (section 7). The details that depend on how the copies are rendered are settled in OV0 and written in the table of section 6. |
| D-V9 | **Variables.** Every animatable parameter of Overlay Transform, and every bone track of Overlay Pose, is a target of the Variables rules (default → keys → rules). Pose tracks are exposed as targets per bone without listing each one as a flat target (D-V10). Each type also has an **intensity** (0..1, animatable, "envelope" semantics) so a rule can fade a whole overlay without touching keys. |
| D-V10 | **Target picker by modifier.** The picker of the Variables rules lists the **modifiers** of the stack as collapsible `UISection`s; opening one shows its targets, and targets that have nested targets (a bone with its channels, a binding, a limb set) collapse too. It replaces the flat list for every modifier, not only for Overlays. |
| D-V11 | **Eye of hidden bones in pose tracks.** Every pose track of a replay (the pose tracks and overlays of the replay timeline; **not** the Overlay Pose modifier, which has its own tree) gets a header icon, like the drag, enable and lock icons, that toggles whether the tracks of the **hidden bones** of the form show. The state is a boolean stored with the track in the film. |
| D-V12 | **No live forms.** Overlays are part of film playback (including the film preview and video export); the form editor, the mob preview and live forms do not evaluate them (same limit as Variables rules: no keyframe maps there). Said in the "?" catalog and in the table of limits. |
| D-V13 | **Forms without bones.** Overlay Pose on a form that has no pose is added, and a notice in the keyframe UI of the modifier says it has nothing to move (advisory, per the rule "advise, do not block"; `evaluateFormSupport`). Overlay Transform works on every form. |

## 4. Design

**Domain (`src/main`, no `net.minecraft`).**
- `OverlayTransformModifier` / `OverlayTransformModifierType` and `OverlayPoseModifier` / `OverlayPoseModifierType` (registered in `BuiltInModifierTypes`, so `ModifierTypeContractCheck` covers them). Parameters as keyed child values (`translate_x`…, per-bone channels as `ModifierKeyframePaths` entries), `intensity` as `envelope`.
- Pure addition rules in one class (`OverlayMath`: per field add / multiply / clamp, neutral values, composition of N overlays on one target) with a check script (`tools/check_overlay.py` in the style of `tools/check_outline.py`).
- Both implement `IPoseModifier#applyPose(PoseTarget, ModifierEnv)`: the pose walk (`ModifierPosePlayback`) already dispatches form transform, body-part transform and bone pose targets in stack order, with the Trail filter (`accept`) and the group frame (`TrailPhases`). No new walk.
- `IModifierType#supportsFormModifiers()` (D-V2) next to `supportsClipModifiers()`.

**Client.**
- Descriptors and panels like `ShakeModifierClientDescriptor` / `UIShakeModifierPanel` (`modifiers/types/overlay/…`), the tracks in the timeline through `ModifierKeyframeSheetBuilder` and the pose-track sheet builders the replay already has (reuse, no second pose-track editor).
- The Limb selector (`UIModifierLimbSelector`, `ModifierLimbTreeFiller`) gets a mode for the Overlay Transform (forms and body parts only, node "Transform base") and for the Overlay Pose (node "Pose base", subgroups per body part). The eye of hidden bones is the one the selector already has.
- Category tab: `UIModifierPickerMenu#iconFor` and `UIKeys.C_MODIFIER_CATEGORY`.
- Variables target picker: `UIVariableRuleBlock#pickTarget` and `ModifierRuleTargets` (D-V10).

**Strings.** Every new key (category, type names and descriptions, parameters, "?" catalog entries, notices, "Tracks", "Pose base", the eye tooltip) in the **22 languages**, real translations reviewed per language; `python tools/organize_lang.py --parity` and `python tools/organize_imports.py` on every phase.

## 5. Phases

One phase per request. "Level" is the reasoning and effort the phase needs (Low: mechanical; Medium: touches several known places; High: new behaviour across the walk, the renderers or the timeline; Very high: new data model plus UI plus several render paths).

| Phase | Level | Content | Done when |
|---|---|---|---|
| **OV0** | **Medium** (read-only, wide) | Settle the open points by reading: (1) how the overlay tracks of a replay add each `PoseTransform` field today (confirms D-V3, scale as multiply, `fix` and `lighting`); (2) what a modifier **after** a Trail sees of the copy in the pose walk and whether a Variables rule can give a different value to each copy (`prepareForInstance`, `TrailLimbDeltas`), including the form-transform path (group frame); (3) the exact shape of the pose tracks (channel paths, parent track, bone groups, hidden bones) and of the nested body-part tracks, to reuse the sheet builders; (4) every path that can put a modifier in a form stack (D-V2); (5) how to tell a film host from an animation-state host in the picker; (6) where a per-track boolean can be stored (D-V11); (7) the cost of the pose walk per copy. | Each question has an answer written in this file, and the table of limits (section 8) is filled. |
| **OV1** | **Medium** | Category and gate: `ModifierUiCategory.OVERLAY`, tab and strings (22 languages), `supportsFormModifiers`, the single gate used by the picker and by the paths found in OV0, and a check that no path leaves an Overlay in a form. No type yet (the tab shows the empty-category placeholder). | The tab appears in the film modifier timeline only, and the check passes. |
| **OV2** | **High** | **Overlay Transform:** domain (type, parameters, `OverlayMath` and its check), `IPoseModifier` for form and body-part targets, Form and Limb scopes (base transforms only), keyed parameters, `intensity`, panel, "?" catalog, strings, and the order against Shake and Trail (both stacks). | An Overlay Transform moves the form and a body part, adds to the base, composes with a Shake in both orders and behaves as D-V8 says around a Trail. |
| **OV3** | **High** | **Variables over Overlay Transform:** its parameters as rule targets, exposed variables, the per-copy case after a Trail (the example below). Fix in the walk what OV0 found if a rule cannot differ per copy. | The rising copies example works with an Overlay Transform after the Trail, and the two stacks are checked in game. |
| **OV4** | **Medium** | **Target picker** by modifier in sections with collapsible nested targets (D-V10), for all modifiers; no change to what a rule can target. | Every target that was reachable before still is, in fewer rows, and the state of the sections persists. |
| **OV5** | **Very high** | **Overlay Pose:** data (per-bone keyed tracks, parent track, `intensity`), pose walk for bone targets, Form scope and Limb scope with the **Tracks** label (D-V7), "Pose base" node, subgroups per body part, additive rules for `fix`, `lighting`, `color` (D-V3), mob forms (bone tree of `MobBoneTree`), forms without bones (D-V13), Variables targets per bone (uses OV4), strings, order against Shake and Trail. | A pose overlay moves bones of a model form and of a mob form, per bone and for the whole pose, composes with Shake and with the pose of the form, and works as a Variables target. |
| **OV6** | **Medium** | **Eye of hidden bones** on the pose tracks of a replay (D-V11): the icon, the persisted boolean, the filter of the track list. Not on the Overlay Pose. | The state survives saving and reloading the film, and the tracks of hidden bones show only when it is on. |
| **OV7** | **Low** | Closure: verification checklist (section 7), rows in `how-to-modifier.md` (new "Overlay" rule and the order note), README line, the table of limits. | Checklist verified. |

## 6. Order and variables (the contract lines the how-to asks for)

**Order line.**

| Stack (evaluation order) | What the user sees |
|---|---|
| `[Overlay Transform, Trail]` | each copy carries the overlay at its own time (keyed values at the copy's time); it turns and scales with the copy. |
| `[Trail, Overlay Transform]` | the overlay acts on the result, in the frame of the group; with a rule that reads `index` / `t` / `copy.time` the offset differs per copy (OV0 and OV3 confirm and, if needed, fix the instance context the rule sees). |
| `[Overlay Pose, Trail]` | bones moved before copying; the copies are baked from the final pose, so each copy has the pose of its moment. |
| `[Trail, Overlay Pose]` | applied on top of the final pose of the original and every copy (never baked), as the limb deltas of the Shake and of the Trail are (`TrailLimbDeltas`). |

**Rules and variables line.** Animatable parameters: the translate / rotate / rotate2 / scale / pivot channels (Transform), the channels of each bone track and of the parent track (Pose) and `intensity`. Not a generator: one value per modifier and frame; to differ per limb the user uses the tracks of the limbs or one modifier per target. Exposed variables: none beyond the parameters in v1 (the "?" catalog says so). Limb scope reads its set through `ModifierTargetWeights#resolve`. Two Overlays on the same target add (translate, rotate), multiply (scale, colour) and clamp (`fix`) in stack order. Rules apply only where the host gives keyframe maps (films), which is the only place Overlays exist.

## 7. Verification list

1. Overlay Transform on a model form, a mob form, a billboard, a block and a structure form: Form scope and Limb scope with a body part; additive over a transform track of the same form.
2. Overlay Transform with a Shake, both orders; with a Trail, both orders, in freeze, time and distance spacing, playing from the start and after pausing.
3. The rising copies example: Trail with 8 copies, an Overlay Transform **after** it, a rule on its `translate_y` with mode "curve over `t`".
4. Overlay Pose on a model form and a mob form: one bone, the parent track, a nested body part (subgroup), "Pose base" hidden and shown; Tracks label shown only for this type.
5. Overlay Pose on a form without bones: the notice shows and nothing breaks.
6. Overlay Pose with the Shake, with a pose track of the replay, and with the pose of the form; `fix`, `lighting` and `color` additive rules.
7. An Overlay can not be added to a form stack by the picker, paste, drag, "add as film" or body-part promotion; a film saved with Overlays loads with them.
8. Variables rules on a pose bone track and on the parameters of the transform, with the new picker (sections, nested targets collapsed and expanded).
9. The eye icon on pose tracks of a replay: on / off, saved and reloaded, hidden bones listed only when on.
10. Video export of a film with Overlays and a Trail.
11. Language switch for every new string.

## 8. Risks, overlaps and limits

**Overlaps found while writing this blueprint (read before OV2):**

- **The Trail already exposes per-copy transform variables.** `transform.translate_y` (and the rest, plus `limb.<bone>.transform.*` per bone) are writable per copy, and a Variables rule can target them. The example "copies rise as they age" **already works today** with a rule on the Trail (`translate_y`, mode curve over `t`). The Overlays are therefore justified by what the Trail cannot do — transform / pose layers on the form itself and on body parts, keyed in the stack, in stack order and with Limb scope — and the example stays as an acceptance test (OV3), not as the reason.
- **The Shake already has Form and Limb scopes, a pose walk and Replay pose bindings.** The Overlay Transform differs by being a steady keyed offset; the Shake keeps the oscillation. Both live in the same walk, so there is no second pose pipeline.
- **Replay overlay tracks and Overlay Pose both edit bone deltas.** The Overlay Pose is a *layer in the stack* (order, Limb scope, Variables), not a replacement for the replay tracks; OV5 documents which to use for what.

| # | Limit / risk | Note |
|---|---|---|
| L-V1 | Animation states and live forms do not evaluate Overlays. | D-V2 and D-V12. |
| L-V2 | A pose bone has no meaningful "add" for a link. | `texture` is left out of the Overlay Pose (D-V3). |
| L-V3 | Many tracks in one modifier. | An Overlay Pose on a rig with many bones can have dozens of tracks; the Limb scope ("Tracks") and the collapsible groups exist for that. The cost of evaluating them per copy is measured in OV0. |
| L-V4 | The order against baked copies is the usual place for bugs. | OV0 item 2, and the two stacks in the checklist (how-to: "Decide the order"). |
| L-V5 | Mob rigs have dotted bone names. | Overlay Pose reuses `MobBoneTree` / the bone list of the mob renderer, as the Limb scope of mobs does. |
| L-V6 | One phase touches data and UI. | OV5 is the largest: if it grows, split the data model (bone tracks, walk) from the Limb scope UI. |
