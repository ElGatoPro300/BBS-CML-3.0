# Limb scope for mob forms

Master added poses for the bones of mob forms. This plan gives the modifiers that have a Limb scope (colour, glint, outline, Step, Shake, Trail) the same scope on a `MobForm`:
the user picks bones of the mob and the modifier acts on those bones only.

## Decisions (signed off)

* **Each bone is its own target**, as in the `ModelForm` tree: picking an arm does not pick its hand. The tree only lists the children under their parent.
* **Layers follow their bone:** wool, armor and saddle (which are separate models) are drawn or left out with the bone of the same name.
* **Translucent mobs are included from the first phase.** The filter sits before the cuboids are recorded for sorting (`MobQuadSorter`, `MobCapture`), so a sorted mob only queues what the filter lets through.
* Order: M1 tree and filter, M2 colour and mask, M3 glint and outline, M4 Step and Shake, M5 Trail. One phase per request.

## Phases

* ✅ **M1 — Tree of bones and filter of parts.**
  * The bone ids of a mob are `limb/<name>`, with the names of `MobSkeleton` (a nested part is `parent.child`). `ModifierLimbTreeFiller` lists them as a tree
    (`mobBonesOf`, `emitMobBones`) and counts them as resolved (`collectResolved`), so none is shown as lost; `FormCapabilitiesBuilder` gives a mob form a bone rig,
    so the "no limbs" notice does not show for it.
  * `MobLimbFilter` (`only` / `except` / `during`) restricts a draw of the mob to some bones. `ModelPartMixin` skips the cuboids of a part the filter does not reach
    and still draws its children. `MobPoseRenderContext#boneOf` gives the bone of a part: its own name, or for a part of a layer the bone of the same name
    (`MobSkeleton#nameOf`); a part that is no bone is `null` (left out by `only`, kept by `except`).
  * **Not run in game and no modifier uses the filter yet:** M1 can be checked in the tree only (pick a mob form, Limb scope, the bones are listed and can be ticked); the filter
    is exercised in M2.
  * **Known gaps:** items held or worn as items (hand, head) are drawn by item renderers, not by `ModelPart`, so the filter does not reach them; they follow the whole mob for now.
    The hidden-bones eye of the tree does nothing for mobs.
* ✅ **M2 — Colour and Mask.**
  * `MobFormRenderer` keeps the colour plan with the effects that name bones (`VanillaFormColorPass#limbEffectsOf`, none with a shader pack as before). `MobColorLimbs`
    (the counterpart of `ColorLimbDraw`) draws the mob once per group of bones with the same effects: the bones no effect names take the plan of the whole form
    (a `MobLimbFilter.except`), each named bone takes that plus its own, restricted with `MobLimbFilter.only`; the masks that name other bones are silenced by `ColorPassPlan#forLimb`,
    so a Color Mask in the Limb scope cuts its effects to its bones.
  * **Translucent mobs:** the capture of the sorted pieces now records the bone of every cuboid (`MobCapture#boneOf`, taken in `ModelPartMixin`), and each queued piece is
    replayed with the plan of its bone (`MobColorLimbs#planOfBone`), so no filter is needed at replay and the sorting is untouched. The unsorted translucent path draws its
    depth first for the whole mob and then the colour group by group.
  * Compiled, not run in game. **Known gaps:** an Alpha modifier in the Limb scope still has no effect on a mob (the opacity is set for the whole mob); items held or worn as items
    are not reached by the filter (M1); under a shader pack the effects are not drawn, as before.
* ✅ **M3 — Glint and Outline.**
  * `GlintVanillaPass.render` and `GlintAtlasPass.renderOwn` take an optional runner for the limbs and go through the layers of the table (they used to take only the styles of the whole
    form): a layer that names limbs is drawn with a `MobLimbFilter.only` of its bones (`MobFormRenderer#limited`), in stack order with the others. Forms that cannot tell their limbs apart
    pass none and keep leaving those layers out.
  * **Translucent mobs:** a piece (one cuboid of one bone) takes the glints of the whole form plus the ones that name its bone (`GlintTable#forLimb`, `MobFormRenderer#glintOf`), which then reach the
    whole piece.
  * **Outline:** a mob is outlined through the layer hook (`RenderLayerMixin` sends every layer drawn inside an outline scope to `ModelOutlineRenderer#captureLayer`), which only knew the one style that covers the
    form. The styles that name bones now work: `MobColorLimbs` also splits the draw by the bones the outline names (`ModelOutlineRenderer#namedLimbs`) so that a group is never cut by a style
    (`reachSignature`), and `ModelOutlineRenderer#route` makes each group send its layers to every style that reaches its bones; the draw is split like the colour passes, so the picture does not change.
    A mob with no limb style is drawn as before.
  * Compiled, not run in game. **Known gap:** a translucent mob drawn by pieces is queued and replayed after its outline scope closed, so (as before) it captures no outline at all.
* ◐ **M4 — Shake done, Step partly.**
  * **Shake:** `ModelFormRenderer` applied the modifiers to the pose of a model (`applyModifiersToPose` → `ModifierPosePlayback#applyToPose`) but `MobFormRenderer` never did, so a Shake (or any pose modifier)
    did nothing on a mob. `MobFormRenderer#posedByModifiers` now does the same on a copy of the pose of the form: every bone of the mob gets an entry, the armed frame of the form says the context and the tick,
    and the result is the pose the draw uses (also for the queued translucent draw). A mob with no modifier takes the pose as it was, with no copy. The Limb scope picks bones by `limb/<bone>`, the key of the pose.
  * **Step, the keyed pose tracks of a bone:** `StepProperties` already steps a pose property by its bone (`StepTimeline#propertyTime` with `reachesPose`), so a Step in the Limb scope should step the keyed bones of a mob
    with the ids of M1. Not run in game.
  * **Step, the procedural animation (walk cycle, head, age) bone by bone: not done.** The mob animates through the vanilla `setAngles` of the whole entity from one set of values (the limb swing, the age, the angles
    of the head), which the Step holds for the whole draw (`StepFilmHold`, `syncHeldMotion`). Stepping some bones only means drawing the mob twice with two sets of values and the bone filter (the live one for the
    bones the Step does not reach, the held one for the others), which needs the live values kept apart from the held ones. It is a phase of its own if it is wanted.
  * Compiled, not run in game.
* ⬜ **M5 — Trail.**
