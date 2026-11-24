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
* ✅ **M5 — Trail.**
  * The copies of a Trail in the Limb scope showed the bones of a model by editing its pose (`TrailLimbFilter#apply`: hidden bones, the weight as opacity). That cannot work for a mob: a hidden `ModelPart`
    hides its children too, and the pose of a mob has no opacity per bone. So `TrailLimbFilter#weights` now answers for a mob form as well (the weight of each bone of the stack at the time of the copy), and
    `CopyRenderer#configure(..., weights)` turns them into the bones the copy shows (`TrailLimbFilter#reached`: a weight above zero) in `FormRenderingContext#limbBones`; the three renderers of copies (film, live,
    preview) pass their weights. `MobFormRenderer` keeps the filter in the draw (`MobDraw#limbs`) and applies it with `MobLimbFilter` in `drawMob`, in the capture of a translucent mob by pieces too, so a
    queued draw keeps it.
  * `MobLimbFilter#during` now narrows an open filter instead of replacing it, so the bones of a copy and the groups of the colour passes and the outline of M2 and M3 combine.
  * **Known gaps:** a mob has no opacity per bone, so a bone is either in the copy or out of it (a weight between 0 and 1 counts as in); the copies of body parts of the mob are not filtered ("owner-level bones
    only", as for a model). Compiled, not run in game.
* ✅ **M6 — Step on the procedural animation, bone by bone (extra phase).** M6a, M6b and M6c below.

## M6 plan: Step, procedural animation bone by bone

**Why it is separate.** A model animates its bones from poses and physics that the Step can read bone by bone (`StepTimeline#proceduralTime(prefix, bone)`, `physicsTime`). A mob animates through the vanilla
`setAngles` of the whole entity from one set of values (limb swing, age, angles of the head and body), which the Step holds for the whole draw (`StepFilmHold`, `StepLiveHold`, `MobFormRenderer#syncHeldMotion`).
To step only some bones the mob must be drawn with **two or more sets of values**, each restricted to its bones with `MobLimbFilter`, which M1-M5 now allow.

**Design.**
1. *Which bones, at which time.* `StepTimeline` gets a function that, for a mob stack, returns the bones the Procedural group reaches and the stepped time of each (Steps of different size give different times):
   the bones are grouped by that time (the same idea as `MobColorLimbs`). The bones no Step reaches keep the live time. `reachesPose` already answers per bone for the Limb scope.
2. *The values of a time.* The held values for a stepped time already exist in the film path (`StepFilmHold` computes the age shift and the limb swing of the stub entity at the step, `LIMBS`); the change is to ask for
   them **per group** and to keep the live values apart, instead of pinning the entity once for the whole draw. Head and body angles follow the same rule (they are part of the Movement group, not of the
   Procedural one: only the swing and the age are per bone here).
3. *The draw.* `MobFormRenderer` draws one group at a time: it sets the entity values of the group (as `syncHeldMotion` does), opens `MobLimbFilter.only(bones)` for the group and the `except` filter for the rest, and
   restores the values after. It combines with the groups of the colour passes and the outline (the groups of M2 and M3 are inside each of these draws), and a translucent mob by pieces is captured once
   per group with its values, since a replay has no entity to pose.
4. *The other paths.* The live path (`StepLiveHold`, the mob that is not an actor of a film) and the copies of a Trail (baked `MobAnimationState`) read the held values elsewhere and need the same split.

**M6a findings (read in the code).**
* *Film.* `StepFilmHold#begin` reads one time for the whole form (`FilmModifierPlayback#poseTime`, bone `null`) and pins the entity once: the age (`setAge(age - (tick - heldTick))`), the limb swing, the
  animation tick and transition of the context, and the shift of `StepAgeShift`. The held limb swing is **not computed for a past time**: it is a snapshot of the live values taken when the step began, kept in
  `LIMBS` (one entry per entity, replaced when the stepped time changes). So a group needs its own snapshot per stepped time: `LIMBS` becomes a map from time to values per entity, pruned when a time is no
  longer asked for.
* *Live.* `StepLiveHold#plan` does the same with `proceduralTime(..., "", null, clock)` and the fields `limbPos`, `limbSpeed`, `limbPrevSpeed`, `motionTime` of its `State`: the same split by time is needed there.
* *Mob.* `MobFormRenderer#syncHeldMotion` copies the (already pinned) values of the entity of the form onto the vanilla mob right before the draw and puts them back after: a group draw calls it once per group
  with the values of that group. A Trail copy does not read the entity: it replays a baked `MobAnimationState`.
* *Per bone.* `StepTimeline#proceduralTime(prefix, bone)` already answers per bone (it is what `ModelPhysicsRuntime` uses for the physics), through `reachesPose`, which looks at the Limb scope.

**M6a, done: `StepTimeline#proceduralSplit(stack, context, maps, bones, tick)`** returns the time of the whole form and the bones that show another one, grouped by time (`ProceduralSplit#isUniform` when there are none). It
only wraps `proceduralTime`, changes no render and nothing calls it yet; M6b is the first user. Compiled, not run in game.

**Sub-phases (one per request).**
* ✅ **M6a — Research and API:** confirm in the code how the film, live and copy paths hold the values; add the per-bone query to `StepTimeline` and test it on the model forms it already serves. No render change.
* ✅ **M6b — Film path.** `StepFilmHold#begin` asks `FilmModifierPlayback#proceduralSplit` (the new `StepTimeline#proceduralSplit` on the Step stack of the replay) for a mob form and builds one `MobStepGroup`
  (bones + `MobMotion`: age, limb swing, partial tick) per stepped time other than the one of the whole mob, **before** it pins the entity. The age is the one of the entity at that time (`age - (tick - floor(t))`); the swing is the
  snapshot the entity had when that step began, kept in `GROUP_LIMBS` (entity → time → values, emptied of the times no longer asked for), or the live values when the group's time is the current one. The groups travel in
  `FilmControllerContext#stepGroups` → `FormRenderingContext#stepGroups` (cleared by `Pin#restore`). `MobFormRenderer#render3D` draws the mob once for the bones no group names (`MobLimbFilter.except`, the values already pinned on the
  entity) and once per group (`MobLimbFilter.only`, `MobDraw#motion` → `applyMotion` over `syncHeldMotion`, partial tick of its time), each draw a whole `MobDraw`, so the colour groups of M2, the outline of M3, the translucent queue and
  the capture by pieces apply inside each of them. A mob whose Steps do not use the Limb scope on the Procedural group has no groups and is drawn as before. Compiled, not run in game.
  **Known gaps:** only the film path (M6c: live and Trail copies); the head and body angles belong to the Movement group and stay with the whole mob; an animation that is not a function of age and swing (a creeper swelling, a sheep
  eating) follows the group of the whole mob.
* **M6b (previous text, kept for the design) — Film path:** the group draw for a mob in a film, opaque first, then translucent by pieces.
* ✅ **M6c — Live path and Trail copies.**
  * *Live (a mob form on a player or an entity, `MorphRenderer`).* `StepLiveHold#plan` builds the groups before the entity is held (`groupsOf`): the age is the floor of the stepped time, the partial tick its fraction, the swing the
    snapshot taken when that step began (`State#groupLimbs`, emptied of the times no longer asked for) or the live one when the group is not stepped now. `Plan#stepGroups` goes into the context of the draw
    (`FormRenderingContext#stepGroups(...)`) at the two draw sites of `MorphRenderer`; the draw is the one of M6b.
  * *Copies of a Trail.* A copy replays a baked `MobAnimationState`, so its groups carry the state of their own time (`MobStepGroup#baked`) instead of entity values: the film (`TrailFilmRenderer#copyGroups`, split read at `now`) and the
    live copies (`TrailLiveRenderer#draw`, `StepLiveHold.Plan#split` at the time the Trail asks the pose for) read `TrailCopies#mobStateAt(form, time of the copy + how far the group is from the whole form)`; a group whose time has
    no baked state is left with the rest of the copy. `MobFormRenderer` draws a group with its own baked state and the partial tick of that state.
  * **Known gaps:** the preview of a Trail in the form editor has no Step plan and is not split; the head and body angles (Movement group) and animations that are not a function of age and swing stay with the whole mob.
    Compiled, not run in game.

**Risks.** Two or more full draws of the entity per frame when several groups exist (the same cost as the colour passes by bone); vanilla animators that read the previous frame (`prevX`, the previous limb swing) must be
set for each group; mobs whose animation is not a function of those values only (a creeper swelling, a sheep eating) animate their bones from state that is not per bone and will follow the live group.

## A: Color Alpha in the Limb scope on mobs

Models already give a bone its own opacity (`ColorLimbAlpha`, `alphaOfLimb`); a mob had one opacity for the whole draw. Decision (signed off): **the outline of a translucent bone follows the opacity of the bone**.

* ✅ **A1 — Opacity per bone.** `ColorPassPlan#alphaLimbs` lists the bones an Alpha modifier names; `MobFormRenderer#alphaGroups` gives each bone whose opacity differs from the mob's (after the alphas of the whole form) a group by that value;
  the bones left at the same value stay with the rest. `render3D` draws every group of bones (the Step groups of M6 included) once for the rest of the mob and once per opacity, each a whole `MobDraw` with its own tint (`AlphaEmit`):
  a group below 1 goes to the soft queue like any translucent mob, an opaque one is drawn at once, a group with opacity 0 is not drawn. The early return for a hidden mob only applies when no bone has an opacity of its own.
  **Sorted pieces come with it:** a translucent group is captured by pieces (`deferPieces`) with its own bone filter, so only its cuboids are queued and sorted, and the glint of the group fades with its opacity. Compiled, not run in game.
  **Not done:** the outline still takes one opacity for the whole mob (A3: its entries must follow the opacity of their bones); the shadow and the seams between a translucent and an opaque bone have not been seen in game.
* ⬜ **A2 — Review of the sorted pieces** after the first test (probably empty: A1 already goes through them; A3 adds an outline pass on top of them).
* ✅ **A3 — Outline by the opacity of the bone.**
  * A translucent draw is queued and replayed after the outline scope closed, so a translucent mob had **no outline at all** (a gap that already existed for the whole mob). `MobFormRenderer#captureOutline` now sends the silhouette of a draw that is
    going to be queued to the outline at queue time: the geometry of the group (same bone filter, pose and motion) is drawn once more with no colour and no depth, only to go through the layer hook of `ModelOutlineRenderer`, with no effect, tint or glint.
  * The outline takes the opacity of the draw: `ModelOutlineRenderer#opacity(factor, draw)` scales the alpha of the style while the draw runs (`Entry#uniforms`). The factor is the opacity of the group over the opacity the scope was begun with (the colour of the
    context), so it is 1 for an ordinary mob, and for a Trail copy, which already fades through that opacity; it applies to the groups drawn at once too. **This also gives an outline to a mob made translucent by the form alone (it had none),
    fading with its opacity.**
  * The glint of a group already fades with its tint (A1). Compiled, not run in game. **Not checked:** the shadow of a translucent bone, and the cost of the extra invisible draw per queued group (it only runs inside an outline scope).

## Editor of a mob form: tree of bones and colour per bone

* The pose editor of a mob listed its bones as a flat list; a model has a tree. `MobBoneTree` (shared with the Limb scope of the modifiers, which had its own copy in `ModifierLimbTreeFiller`) builds the tree of rows from the dotted names of
  the skeleton, and `UIPoseEditor#fillGroupsTree` uses it, so `UIMobFormPanel` shows the hierarchy.
* The colour of a bone was hidden in that editor because a mob drew one tint. A bone whose colour (the pose times its overlay) or Alpha differs from the tint of the mob is now drawn as a group of its own with that tint
  (`MobFormRenderer#tintGroups`, which generalises the groups of A1: they carry a colour, not only an opacity). The lighting of a bone stays hidden: a mob does not draw it per bone. Compiled, not run in game.
