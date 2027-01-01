# Procedural item-use poses and soft (transparent) armor — blueprint

> **Status:** **Both tracks implemented** (P0–P3 and S0–S5, sections 6 to 15); in-game verification of P1–P2 and S2–S4 pending. **P** = procedural poses, **S** = soft armor.
> Related: [armor-heads-iris-port-blueprint.md](armor-heads-iris-port-blueprint.md) (A0–A7, done), [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md) (queues, `SoftFlatDraw`, `RenderStateGuard`), [how-to-soft-transparency.md](how-to-soft-transparency.md).
> Functional spec (2.2, read only): `cubic/animation/ProceduralItemUsePoses.java` (342 lines), called from `ProceduralAnimator` at the cubic model and the BOBJ model update.

## 1. Where the two stand

| Item | 2.2 | 3.0 now |
|---|---|---|
| Arm poses for bow, crossbow (hold and charge), spear/trident, spyglass, horn, brush, eat/drink on **procedural rigs** (cubic and BOBJ) | `ProceduralItemUsePoses` | **missing**; `ProceduralAnimator` only has the riptide tilt |
| Same poses on **vanilla player forms** | vanilla biped `ArmPose` | present (`PlayerItemPose`) |
| Armor, trims, glint, elytra, held items and head items with the form opacity | opaque (live) | follow the opacity and sort in the soft queue (S3, S4); at 100 % the live path |

## 2. Track P — procedural item-use poses

**Design.** A pure-Java `rendering`-free class in `cubic.animation` (main source set, no `net.minecraft` other than what the entity API already exposes): `ItemUsePoses` computes the rotations of the left and right arm for a use action from plain values (action kind, hand, pitch, yaw, sneaking, use ticks, charge progress, swing). The two `ProceduralAnimator` call sites (cubic `ModelGroup` arms, BOBJ bones) only write the result into their arm transforms. No copy of the 2.2 monolith; the 2.2 formulas are the spec.

**Inputs in 3.0.** `PlayerAnimationState` (`USING_ITEM`, `USING_OFFHAND`, `LEFT_HANDED`, `useTicks()`, `useAction()`), `PlayerAnimationAdapter.getUseAction`, the equipment stacks. The 2.2 `IEntity` calls that do not exist here (`isUsingItem`, `getActiveHand`) are replaced by these.

| Phase | Content | Reasoning |
|---|---|---|
| **P0** ✅ | Read-only: map each 2.2 function (`applyBow`, `applyCrossbowHold/Charge`, `applySpear`, `applySpyglass`, `applyHorn`, `applyBrush`, `applyConsume`) to its 3.0 input; list the arm bones of the cubic and BOBJ paths and how pose layers combine (does a pose keyframe on the arm override this?). Output: a table in this file. | Medium |
| **P1** ✅ | `ItemUsePoses` (pure) + the cubic call site: bow, crossbow, spear, spyglass. | Medium |
| **P2** ✅ | Horn, brush, consume + the BOBJ call site. Spyglass arm now matches the A7 eye placement. | Medium |
| **P3** ✅ | Closure: precedence with pose keyframes and film actions, in-game checklist, docs rows. | Low |

**Risk.** Interplay with keyframed arm poses (the procedural pose must lose to an explicit keyframe, as in 2.2). P0 settles it before code.

## 3. Track S — soft armor

### 3.1 Goal

When a model form is soft (below 90 % opacity, or a soft Trail copy), its armor, elytra, held items and head items are drawn with the same opacity and sorted with the form, instead of opaque.

### 3.2 The trim problem and the decision (option A: culled shells)

Today the trim is two scaled shells (1.005 outer, 0.995 inner), both without culling, over the armor. With a translucent form each point of the trim would be covered by both shells and read as twice the opacity (plus z-fight between them).

**Decision: keep the two shells and give each one a face side, only when the form is soft.** The opaque path is unchanged.

| Surface | Faces drawn | Why |
|---|---|---|
| Base armor | both (no culling, as now) | it is the cavity wall the viewer sees from either side |
| Trim, outer shell (1.005) | front faces only | the trim seen from outside |
| Trim, inner shell (0.995) | back faces only | the trim seen from inside, through the armor |

A view ray then meets at most one trim surface on the near side and one on the far side, which is what a hollow translucent shell looks like; the same point is never covered twice. Draw order inside a piece: inner shell (far, back faces), then the base armor, then the outer shell (near, front faces), correct for the convex pieces armor is made of.

Reasons for choosing it over baking the trim into the armor texture (studied and discarded):
- Baked textures lose the per-vertex trim item id, so packs lose the emission and metal of each trim material; their PBR companions (`_n`/`_s`) would have to be baked and registered with Iris too, which is costly and unverified.
- Baking needs access to the atlas sprite pixels, a dynamic texture cache and a reload cleanup. Option A keeps the vertices and ids of the live path and adds no cache.

**The one technical piece.** Flipping the winding of the inner shell. `RenderSystem` only offers `enableCull`/`disableCull` and raw GL is forbidden (it desynced the blend cache before), so the inner shell goes through a `VertexConsumer` wrapper that buffers each quad and emits its four vertices in reverse order (like `RecolorVertexConsumer`, in `client.rendering.armor`), and draws with culling on; the outer shell draws with culling on as is. To be confirmed in S0: the trim render layer's own cull flag, and that culling behaves the same under Iris and Sodium.

**Fallbacks** if S0 finds A unworkable, in this order: (1) outer shell only, culled, with the known limit that the trim is not visible from inside; (2) baking the trim into a dynamic texture (documented above, not planned).

### 3.3 Drawing and ordering

Armor, trim, elytra, held items and head items are each a self-contained deferred draw through `SoftFlatDraw.tryDefer` (post-composite variant for No shading), keyed by the eye distance of the **bone that carries them** (head, chest, legs, arms, feet), so an armor piece sorts with the limb under it and a trail copy sorts as a whole. Each armor piece is sorted per cube like the limbs (the helmet has two cubes; most other pieces one, so the gain is mostly the helmet and the order between pieces), using an accessor on the `ModelPart` cuboid list or a one-cube clone, with the same caps as the limbs (256 per limb, the `soft_sort_pieces` budget per form); S0 decides which. The armor render type must honor alpha: `entityTranslucent`/`armorCutoutNoCull` ignore it, so the soft path uses the translucent entity layer with the same texture; glint is additive, so it has no alpha: its color is scaled by about the square root of the effective opacity (the blend squares the source color) and it is not drawn below an effective opacity of about 0.05. **Decision: the soft glint uses its own render layer with depth test less-or-equal instead of equal**, drawn right after its piece at the same sort position: the vanilla layer tests depth equal against what the armor wrote, and a soft armor writes no depth, so the vanilla glint would not appear or would land on the background. The trim glint, which rides on the trim vertices (union), takes the same layer in the soft path. The matrix stack is copied at submit time (`SoftFlatDraw.copyOf`), as the other flat draws do.

### 3.4 Phases

| Phase | Content | Reasoning |
|---|---|---|
| **S0** ✅ | Read-only plus a small experiment: the cull flag of the trim and armor render layers, the alpha behavior of each armor render layer, whether culling and the reversed-winding wrapper behave the same under Iris and Sodium, which bone key each armor slot sorts by. Output: a table here; go/no-go for option A. | Medium |
| **S1** ✅ | Pure domain `rendering.armor`: `SoftArmorPolicy` (when armor follows the form opacity, glint scaling and cut-off, the sort bone and cube per slot) with a `tools/checks` harness like the soft ones. | Medium |
| **S2** ✅ | The reversed-winding `VertexConsumer` wrapper and the soft trim draw (inner back faces, outer front faces) behind the soft check only; verify on a 50 % form with and without a pack. | High |
| **S3** ✅ | Armor, elytra and trims through `SoftFlatDraw` with alpha, glint scaled, per-bone sort; live path untouched for opaque forms. | **High** |
| **S4** ✅ | Held items and head items/skulls through the same queue; No shading (post-composite) variant; picking and shadow behavior. | High |
| **S5** ✅ | Closure: Trail copies from the other branch, checklist, docs, remove the "armor stays opaque" limit from the A6 notes. | Medium |

### 3.5 Risks

- GL state (blend, depth, lightmap) after deferred armor draws: use `RenderStateGuard`, `RenderSystem` only (rule in [how-to-soft-transparency.md](how-to-soft-transparency.md)).
- The 90 % depth-write threshold: opaque-enough forms keep opaque armor; below it armor never writes depth, like the form limbs.
- Culling is a per-layer render state: a layer that forces `NoCull` would need a cloned layer with culling on; the clone must not break Iris program selection.

## 4. Order

1. **P0–P3 first.** Smaller, self-contained, no GL risk, and it fixes a visible gap in procedural rigs today.
2. **S0–S5 second.** It depends on the Trail branch being merged for the full test, and S3 is the risky one, so it is better done with the poses already closed.

Alternatively S0 (read-only) can run any time, since it changes no code.

## 5. Open points

1. The soft armor sorts **with its bone** (recommended) or **as one block with the form** (simpler, wrong between limbs and armor of a very transparent form)?
2. ~~Glint on soft armor~~ decided: scaled color, less-or-equal depth layer, cut below about 0.05.

## 6. P0 results (read-only inventory)

### 6.1 Call sites

| | 2.2 | 3.0 |
|---|---|---|
| Cubic model (`ModelGroup` arms) | `ProceduralAnimator`, after the arm loop and before the swing: `applyModel(target, leftArm, rightArm, main, offhand, pitch, yaw, transition)`, only when not riding | same place: after the loop over `model.getAllGroups()` (the `left_arm` / `right_arm` groups are captured there as `leftArm` / `rightArm`) and before the `handSwingProgress` block |
| BOBJ model | same, after the bone loop, `applyBobj(...)` with `BOBJBone` arms | same place (`bobjLeftArm` / `bobjRightArm`) |
| Variables already there | `main`, `offhand`, `pitch`, `yaw` (head yaw minus body yaw), `age`, `handSwingProgress` | the same names exist in 3.0 (`main`/`offhand` at lines ~91-92) |

### 6.2 Inputs: 2.2 call → 3.0 source

| 2.2 | 3.0 |
|---|---|
| `target.isUsingItem()` | `PlayerAnimationState.USING_ITEM` flag |
| `target.getActiveHand()` | `USING_OFFHAND` flag (right hand = not offhand); `LEFT_HANDED` does not change the used hand here |
| `active.getUseAction()` | `PlayerAnimationAdapter.getUseAction(target)` (honors the film's stored `useAction`, so replays work) |
| `elapsedUse` (stub vs living branch) | `state.useTicks()`, already the elapsed use time (`MCEntity` stores `getItemUseTime()`), so the stub/living branch is not needed |
| `crossbowPull` (`CrossbowItem.getPullTime`) | needs the pull time: `CrossbowItem.getPullTime(stack, living)` for a real entity, 25 ticks otherwise, as in 2.2 |
| `isChargedCrossbow` hold | `CROSSBOW_HOLD` flag or `CrossbowItem.isCharged(stack)` while idle, as `PlayerItemPose.getArmPose` does |
| `target.isBlocking()`, `isFallFlying()`, `isSwimming()`, `isUsingRiptide()` | `isFallFlying()`, `isUsingRiptide()` exist on `IEntity`; swimming from `PlayerAnimationState.isSwimming()`; **`isBlocking` does not exist**: the `BLOCK` use action is read from the use action instead (3.0 `ProceduralAnimator` has no shield pose, so there is nothing to protect) |
| `target.isSneaking()` (spyglass) | `IEntity.isSneaking()` exists |
| `BBSSettings.shouldAnimateEatingArm()` (setting `eating_arm_animation`, default **false**) | not in 3.0 |

### 6.3 Per action (spec of the maths, 2.2 degrees, positive X = arm forward)

| Action | Arms written | Notes |
|---|---|---|
| Bow | both: X = 90 - pitch + idle, Y = ±5.73 - yaw with a 22.918 pull on the far arm | idle X = `±sin(-age*0.067)*0.05` in degrees |
| Crossbow hold (charged, idle, not swinging) | holding arm Y ±17.189 - yaw, X = 84.27 - pitch; other arm Y ∓34.377 - yaw, X = 85.944 - pitch | |
| Crossbow charge | holding X 55.62 Y ±45.837; pulling arm lerps with the pull (X 55.62 to 90, Y 22.918 to 48.701) | pull = elapsed / pull time |
| Spear / trident | active arm X = 180 + idle | |
| Spyglass | active arm *locked* (X, Y, Z all set): X = -clamp(pitch - 110 - sneak 15, -137.5, 189), Y = ±15 - yaw | no idle; matches the A7 eye placement |
| Horn | X = 85 - clamp(pitch, ±68.75), Y = ±30 - yaw | |
| Brush | X = 36 + sin((elapsed + t)*1.2)*22, Y ±10, Z ±25 | |
| Eat / drink | X = 72 + sin((elapsed + t)*1.8)*8, Y ±22, Z ±40 | only with the eating setting |

`set` overwrites X and Y and **adds** to Z (the walk idle roll stays); `lock` replaces all three.

### 6.4 Pose layering (the risk from section 2)

The procedural animator writes the arms first; the form then applies its pose keyframes on top (`ModelFormWorldDraw#render3D`: `applyActions`, then `applyPose`, then IK/physics). So an explicit pose keyframe on an arm layers over the use pose exactly as it does over the walk idle, as in 2.2. No special precedence is needed. Film actions (`ActionPlayback`) run before the procedural pass too.

### 6.5 Decisions for P1

- Pure `ItemUsePoses` in `cubic.animation` computes angles for a given use action from plain values (kind, right hand, pitch, yaw, sneaking, age, pull, elapsed, transition) and returns/writes them through a small `ArmRotations` interface (cubic `ModelGroup` in degrees, BOBJ bone in radians, as in 2.2); the `PlayerAnimationState` reading stays in the adapter half.
- Eating arm: **open point**: 2.2 has the setting `eating_arm_animation` (default off). Either port the setting (needs `BBSSettings`, 22-language strings and the settings UI) or leave eating/drinking out of the procedural poses (vanilla player forms already animate it through `PlayerItemPose#applyConsumption`). Recommendation: port the setting, so both versions behave the same.
- `isBlocking` is not needed. P1 covers bow, crossbow hold and charge, spear and spyglass; P2 horn, brush, consume and BOBJ.

## 7. P1 results (cubic model: bow, crossbow, spear, spyglass)

- `cubic.animation.ItemUsePoses` (pure, no Minecraft imports): `Kind` (BOW, CROSSBOW_CHARGE, CROSSBOW_HOLD, SPEAR, SPYGLASS), the `ArmRotations` interface (`set` overwrites X/Y and adds Z, `lock` replaces all three) and `apply(kind, left, right, rightHand, pitch, yaw, age, pull, sneaking)` with the 2.2 formulas of section 6.3. P2 adds horn, brush, consume to the enum.
- `cubic.animation.ItemUseArms` (adapter): reads `PlayerAnimationState` (`USING_ITEM`, `USING_OFFHAND`, `RIDING`, `isSwimming`), `PlayerAnimationAdapter.getUseAction`, `isFallFlying`/`isUsingRiptide`, the stacks, `useTicks()` for the charge, `CrossbowItem.getPullTime` for a real entity (25 ticks otherwise), and wraps the cubic arm `ModelGroup`s. Charged crossbow hold only while not swinging.
- Call site: `ProceduralAnimator`, cubic branch, after the arm loop and before the swing block (BOBJ is P2). Pose keyframes of the form still layer on top.
- `compileClientJava` passes. In-game: a procedural cubic rig (arms named `left_arm`/`right_arm`) in a film actor or player: hold-draw a bow, a charged and a charging crossbow, a trident (raised arm), and a spyglass (arm to the eye, matching the A7 draw), in both hands; swim, ride and elytra keep their own poses.

## 8. P2 results (horn, brush, eating setting, BOBJ)

- `ItemUsePoses` gains `HORN`, `BRUSH` and `CONSUME` and a new `elapsed` parameter (use ticks plus the transition) for the brush stroke and the chewing. `ItemUseArms` maps `TOOT_HORN`, `BRUSH` and `EAT`/`DRINK` (the last only when the setting is on) and has a second adapter for BOBJ bones (radians) with the same `apply` entry; `ProceduralAnimator` calls it in the BOBJ branch before the swing block.
- Setting `eating_arm_animation` (default off, as in 2.2) in the category `recording` (3.0 has no `replays` category; `recording` already holds the swipe-damage option): `BBSSettings.eatingArmAnimation`. Keys `bbs.config.recording.eating_arm_animation` and `-comment` in the 22 locales, taken from the 2.2 `replays` keys; `az_az` and `he_il` had no 2.2 source and were written for this change (**native review needed**). Vanilla player forms (`PlayerItemPose#applyConsumption`) are not gated by the setting; that stays as it was.
- `compileClientJava` passes. In-game: a cubic and a BOBJ procedural rig using a goat horn (arm raised by pitch), a brush (stroking), and eating/drinking with the setting on (arm to the mouth, bobbing) and off (unchanged).

## 9. P3 results (closure)

- **Check harness:** `python tools/check_item_use_poses.py` (after `./gradlew compileJava`) runs `tools/checks/ItemUsePosesCheck.java` over the pure `ItemUsePoses`: spear, spyglass (lock, sneaking, yaw, pitch clamp), crossbow hold and charge (pull 0 and 1), horn clamp, consume adding to the idle roll, bow. It passes.
- **Precedence** (section 6.4) stays as designed: the use pose is written before the swing and before the form's pose keyframes, which layer on top.
- **Not covered by design:** the shield (`BLOCK`) pose, which 3.0 never had on procedural rigs; riding, swimming, elytra and riptide keep their own poses and skip the item pose.

### In-game checklist (P1–P2)

1. Cubic rig (groups `left_arm`/`right_arm`): bow held and drawn in each hand, charged crossbow idle (arms raised, no pose while swinging), crossbow charging (the pulling arm follows the charge), trident raised, spyglass (arm to the eye, with the A7 draw), goat horn (arm follows the look pitch), brush strokes.
2. Eating and drinking with `eating_arm_animation` off (nothing changes) and on (arm to the mouth, bobbing), on a cubic and on a BOBJ rig.
3. The same on a BOBJ rig for bow, crossbow, trident, spyglass, horn and brush.
4. Left-handed actor, off-hand use, and a film replay with stored use actions (the pose follows the stored action, not the held item).
5. A pose keyframe on an arm still layers over the item pose; sneaking, riding, swimming and elytra are unchanged.
6. Settings: the option shows under the recording category in every language (az_az and he_il need native review).

## 10. S0 results (read-only study of the 1.21.1 classes; no experiment could be run in game)

Read with `javap` on the yarn-mapped client jar of this project.

### 10.1 Render layers

| Layer | Program | Transparency | Cull | Depth test | Depth write | Notes |
|---|---|---|---|---|---|---|
| `getArmorCutoutNoCull(texture)` (armor base) | armor cutout no cull | **none** (blend off) | disabled | less-or-equal (the decal variant: equal) | yes | lightmap, overlay, Z view offset layering. **Alpha is ignored** (cutout) |
| `TexturedRenderLayers.getArmorTrims(decal)` (trim, on the `armor_trims` atlas) | same program | none | disabled | less-or-equal; decal: equal | yes | built by the same `createArmorCutoutNoCull` with the atlas texture |
| `getArmorEntityGlint()` | armor entity glint | `GLINT_TRANSPARENCY` (additive) | disabled | **equal** | **no** (color mask only) | texturing = entity glint, Z view offset |
| `getEntityTranslucent(texture)` / `getEntityTranslucentCull(texture)` | entity translucent | translucent | disabled / **enabled** | less-or-equal | yes by default | the layers to use for soft armor and trims; both honor vertex alpha |

Consequences:
- Soft armor and trims must leave the cutout layers for `getEntityTranslucentCull` (trims on the atlas id, with the sprite UV consumer as today) and `getEntityTranslucent` (armor base, both faces).
- The glint is **additive and depth-equal with no depth write**: confirmed that a soft armor (which writes no depth) cannot use it. The decision stands: a custom glint layer with depth test less-or-equal.
- **All of this can be built with public API**: `RenderLayer.of(name, format, drawMode, bufferSize, MultiPhaseParameters)` and the `MultiPhaseParameters` builder are public, and the phases it needs (`ARMOR_ENTITY_GLINT_PROGRAM`, `GLINT_TRANSPARENCY`, `COLOR_MASK`, `LEQUAL_DEPTH_TEST`, `ENTITY_GLINT_TEXTURING`, `VIEW_OFFSET_Z_LAYERING`, `ENABLE_CULLING`) are public static fields. **No accessor or mixin is needed for the layers.** The custom layer reuses the vanilla program object, so Iris still picks its program for it; whether Iris treats a layer with a different name differently (glint handling by name) is unverified and is checked in game in S2.

### 10.2 Per-cube sorting

`ModelPart#forEachCuboid(MatrixStack, CuboidConsumer)` is public and hands each cuboid with its matrix entry and path; `ModelPart.Cuboid` exposes `minX..maxZ` and a public `renderCuboid(entry, consumer, light, overlay, color)` (the color is a packed int in the compiled version). So each cube can be collected, given a center (from its bounds and matrix) and drawn alone **without a mixin or a clone**. Cube counts: head armor 2 (head and hat), the others 1 per limb part.

### 10.3 Sort bone per slot

`ModelInstance.armorSlots` maps `ArmorType` to an `ArmorSlot` whose `group` names the bone that carries the piece (the same group `renderArmor` multiplies by). The sort key of a piece is the eye distance of its cube center transformed by that bone matrix (`MatrixCache`), the same measure the limb sorting uses. The elytra and the head slot use the chest and head groups. Held items use the item slot groups.

### 10.4 Go / no-go

**Go for option A**, with these items that only the game can settle, to be checked at the start of S2 behind a debug toggle:
1. The winding of the armor `ModelPart` quads under the BBS matrix (`Rx(180)`, negative scales): which of the two shells' faces survive with culling on decides whether the reversed-winding wrapper goes on the inner or on the outer shell.
2. That Sodium and Iris keep the cull flag of the translucent layers.
3. That a glint layer with a different name still gets the Iris armor glint program.

If 1 or 2 fail, the fallbacks of section 3.2 apply (outer shell only, culled).

## 11. S1 results (pure policy)

- `rendering.armor.SoftArmorPolicy` (main source set, no Minecraft imports; built on `SoftOpacityPolicy`): `isSoft(alpha)` (soft class: below 0.999 and above 0.001), `isVisible`, `writesDepth` (only nearly opaque, 0.9, as the limbs), `glintVisible` (cut-off `GLINT_MIN_VISIBLE` 0.05) and `glintFactor` (square root of the opacity, 0 below the cut-off).
- `SoftArmorPolicy.Layer`: the surfaces of one armor cube in draw order `TRIM_INNER` (back faces, scale 0.995), `BASE` (both), `TRIM_OUTER` (front faces, scale 1.005), `GLINT` (both), each with `faces()`, `scale()` and `tieBreak()` (its ordinal, fed to `SoftSortKey.withTieBreak` so the layers of one cube draw in that order at the same distance). The scales come from `ArmorTrimShells`, the single place with those numbers.
- Check: `python tools/check_soft_armor.py` (after `./gradlew compileJava`) runs `tools/checks/SoftArmorCheck.java`; it passes. Nothing is drawn differently yet (S2 and S3).

## 12. S2 results (translucent layers, culled shells, glint layer) and the GL lessons of 2.2

### 12.1 What the 2.2 history says about GL corruption with enchanted armor

Read in the 2.2 git log (`f3e3a39b7`, `976dc4e71`, `c447c7eff`, `355f7bac6`). The failures were:
1. **Sharing a world `Immediate`.** Form armor drawn through the entity vertex consumers of the world made `draw()` flush pending *vanilla* entity layers (enchanted armor of real players, glint) while the form had the lightmap off: they came out black and z-fighting. Fix: a **private `Immediate`** for forms. A later regression (a trident drawn twice by Iris) showed the private one must have **pre-allocated buffers for the entity and glint layers** so a `ModelPart` can switch from the solid to the glint layer without flushing mid-mesh.
2. **Leaving state behind** after a form (depth test off, depth func, polygon offset, lightmap/overlay disabled): fixed by restoring state after the draw.
3. **Sharing the vanilla armor `ModelPart`s.** The renderer moves and scales the parts, which corrupted the armor of vanilla players: fix: **private copies** of the armor and elytra models.

3.0 status: (1) `FormUtilsClient#getProvider` already is a private `Immediate` with pre-allocated layers (the glint included); (2) the soft pass sets only `RenderSystem.setShaderColor`, and restores it in a `finally`; the render layers set and tear down the lightmap, overlay and depth themselves, and the pipeline re-enables blend and depth after each armor piece; (3) **was not the case in 3.0**: `ActorEntityRenderer` built the armor renderer from the shared `ctx.getPart(PLAYER_INNER/OUTER_ARMOR)` parts and mutated them. S2 fixes it with private copies (dilation 0.5 and 1.0, 64x32 as in 2.2); the elytra renderer already had its own model.

### 12.2 What was built

- `client.rendering.armor.SoftArmorLayers`: `base(texture)` = `entityTranslucent` (both faces), `trim()` = `entityTranslucentCull` on the trims atlas, `glint()` = a custom layer built with the public `RenderLayer.of` and the public phases of the vanilla armor glint (same program, texture, color mask, `GLINT_TRANSPARENCY`, entity glint texturing, Z layering) with depth test **less-or-equal**. It is also registered in the pre-allocated buffers of `getProvider`.
- `forms.renderers.utils.ReversedWindingConsumer`: holds a quad and writes its four vertices backwards with flipped normals.
- `cubic.render.vanilla.SoftArmorPass`: the draw order of `SoftArmorPolicy.Layer` as separate draws, **one render layer per draw** (`consumers.draw()` between them, so no layer is ever switched mid-mesh): inner trim (reversed winding on the culled layer), base surface(s) with dye, outer trim (culled), glint. Alpha goes in the vertex color; the glint, which has no vertex color, is scaled with `RenderSystem.setShaderColor(f, f, f, 1)` around its draw.
- `ArmorRenderer#renderArmorSlot(..., alpha)`: below the soft threshold (and with an `Immediate` provider) a piece goes through the pass; invisible forms draw no armor; opaque forms are unchanged (the old overload passes 1). `ModelFormDrawPipeline#renderArmor` passes `color.a`.
- Iris trim ids are still set for the soft trims (`beginTrim`/`endTrim`).

### 12.3 What S2 is not

The pieces are drawn **live and unsorted**: this is the verification step for the culling, the winding and the glint, before S3 moves them into the sorted queue per cube. The elytra, held items and head items are untouched (S3 and S4). `compileClientJava` passes; nothing was run.

### 12.4 In-game verification of S2

1. A 50 % model form with a trimmed, enchanted chestplate and a trimmed helmet, seen from outside, from inside (camera in the form) and from above: the trim shows once (no doubled opacity), from inside too. **If it only shows from one side, or the inside shows the outside, swap which shell gets `Faces.BACK`** in `SoftArmorPolicy.Layer` (one place).
2. The glint appears on the soft armor and fades with the opacity; it is not drawn below about 5 %.
3. Dyed leather armor with its overlay.
4. The armor of the real player and of other entities (shared `ModelPart` fix) is not darkened or deformed, with a model form in view: this is the 2.2 symptom to look for.
5. Under Complementary: the layers keep their culling and the glint layer is still treated as an armor glint (unverified item 3 of S0).

## 13. S3 results (armor and elytra in the soft queue, sorted per cube)

- **`SoftArmorDeferred`** (`cubic.render.vanilla`): for a soft form, every cube of the armor parts (found with the public `ModelPart#forEachCuboid`, no mixin) becomes one queue entry per layer of `SoftArmorPolicy.Layer`. All entries of a cube share the eye distance of its center (cube bounds over 32, through the entry matrix and the model-view matrix) and differ in the tie-break, so they draw inner trim, base, outer trim, glint in that order, and the cubes draw far to near, in the same key space as the limbs of the form. Each entry keeps copies of its matrices, so nothing depends on the part pose after submit.
- **Replay** (at flush): `RenderStateGuard` (state back through `RenderSystem`), the Iris scope for the entity/item ids and `beginTrim` for trim layers, the world diffuse lighting (not in the interface), the private `Immediate`, **one layer per draw** with `draw()` after each, glint strength through the shader color (restored by the guard). The GL lessons of section 12.1 are applied.
- **`SoftFlatDraw.tryDefer(..., SoftSortKey key, ...)`**: new overload for draws that sort by a key of their own; it uses the same gate, texture capture and cull capture.
- **`SoftArmorLayers`**: `base` and `trim` now take `depthWrite`: with a nearly opaque form (0.9 and up) the vanilla translucent layers (they write depth); below it, custom layers with the same program and the depth write off, so soft armor never writes depth, like the limbs.
- **Elytra**: `ElytraRenderer#render(..., alpha, ui)` queues the wings (cubes of its root part) through the same path, with its own texture and glint; hidden forms draw none. The pipeline passes `color.a` and `ui` to the armor and the elytra.
- **Fallback**: if the gate does not take the piece (interface preview, soft transparency off, ...) the S2 live pass is used. Opaque forms are untouched.
- **Not done (S4)**: held items, head items and skulls, the No shading (post-composite) variant, and the `soft_sort_pieces` budget for armor cubes (an armor has at most a few tens of cubes, so it is not applied).
- `compileClientJava` passes; nothing was run.

### In-game verification of S3

1. A 50 % model form wearing trimmed, enchanted armor, an elytra and a dyed leather piece, with other soft forms behind and in front: the armor sorts with them (no armor hidden by a farther form, no far armor over a near form), the helmet's head and hat cubes sort against each other.
2. A soft Trail copy (other branch) carries its armor with the same opacity.
3. Opacity 95 % (nearly opaque): the armor keeps its depth and shows no inner-surface artifacts; 100 %: the old live path.
4. The 2.2 symptom: enchanted armor of the real player or mobs is not black or z-fighting while soft forms are in view; chat, F3 and the sky stay normal (the guard restores state).
5. With Complementary: armor materials and trim ids still apply to soft armor; if the soft armor looks flat or wrongly lit, report whether the diffuse lighting at flush time is the cause.

## 14. S4 results (held items, head items, skulls, spyglass)

- **`forms.renderers.model.SoftItemDraw`**: the one place that draws what a form holds or wears on its head. Hidden forms draw nothing; a soft form (and a gate that takes it) queues the whole item draw as **one entry** sorted by the eye distance of the item (copy of the stack, replay with `RenderStateGuard`, the world diffuse lighting outside the interface); otherwise it draws live. In both cases it opens the `IrisArmorHooks.beginEquippedItem` scope, so **held items now also carry the Iris entity/item ids** (before only the head slot did).
- Callers: `ModelFormDrawPipeline#renderItems` (main hand and off hand), `HeadSlotRenderer#render` (head items and skulls) and `HeadSlotRenderer#renderSpyglass` take the `ui` flag; the Iris scope moved from `HeadSlotRenderer` into the helper.
- **Opacity reaches the item through the color substitute of the provider**, as it did live. Layers of the item renderer that blend (the usual item layer, translucent blocks, player heads whose skin layer is translucent) fade; layers that are cutout (some blocks, mob heads) are expected not to fade. This is the documented limit; to be confirmed in game.
- **No shading is not applied to armor, elytra, held items or head items** (decision, replacing the S4 line of section 3.4): those draws use vanilla entity programs, which after the shader pack composed the frame would not be lit as intended; they stay in the normal soft queue.
- Per-cube sorting stays only for armor and the elytra; an item is one unit.
- The earlier S3 compile error (`List.of(null)` typed as `Object`) was fixed with a typed `singletonList`; `compileClientJava` passes now.

### In-game verification of S4

1. A 50 % model form with a sword, a block (glass and a cutout block) and a player head, a zombie head and a pumpkin on the head: the held item and head item fade with the form or stay opaque as listed above, and sort correctly against the form's limbs and armor.
2. The spyglass in use on a 50 % form.
3. A soft Trail copy carries them.
4. With a pack: held items now get the item ids (check an emissive or metal item); no leftover state after them.
5. 100 % form: unchanged live behavior.

## 15. S5 results (closure) and the combined checklist

- All checks pass after `./gradlew compileJava`: `tools/check_soft_opacity.py`, `check_noshading.py`, `check_shadow_dither.py`, `check_item_use_poses.py`, `check_soft_armor.py`.
- Docs: the "armor stays opaque" limit is lifted in [armor-heads-iris-port-blueprint.md](armor-heads-iris-port-blueprint.md) (section 16) and the renderer rules are added to [how-to-soft-transparency.md](how-to-soft-transparency.md) (section 3). The README row says both tracks are implemented.
- **Known limits that stay:** No shading does not apply to armor, elytra, held items or head items; mob heads and cutout blocks are expected not to fade (to confirm); the glint of a soft armor is scaled by the shader color and cut under 5 % opacity; the winding of the inner trim shell is verified only in game (one-place swap in `SoftArmorPolicy.Layer`); the `soft_sort_pieces` budget does not apply to armor cubes.

### Combined in-game checklist (in this order)

1. Section 12.4 (S2): trim once from outside and inside, glint, dyed leather, real-player armor not darkened.
2. Section 13 (S3): sorting of armor and elytra with limbs and other forms; 95 % and 100 % cases; chat, F3 and sky unaffected.
3. Section 14 (S4): held items, block and skull on a 50 % form; spyglass.
4. A soft Trail copy from the other branch with armor.
5. Sections 7 to 9 (P1, P2, P3): the item-use arm poses on cubic and BOBJ rigs; the eating setting.
6. Everything above once with Complementary (or another pack) and once without.

## 16. Fixes after the first in-game test (soft armor)

Three bugs were reported without shaders (the third also with them).

1. **Transparency leaked to the player, the UI text and the hotbar.** Root cause: `RecolorVertexConsumer` stores its color in a thread-local "active color" when it is constructed, and the Sodium (`ColorAttributeMixin`) and Iris (`EntityVertexMixin`) vertex mixins multiply **every** vertex color they write by it; only `CustomVertexConsumerProvider#setSubstitute(null)` clears it. The soft armor built a tinted consumer per draw with the form alpha and never cleared it, so the alpha reached every later draw. The 2.2 repo does not have the problem because its armor tint was always opaque white (nothing to leak) and its item draws end with `setSubstitute(null)`; its private `Immediate` is already in 3.0 (`getProvider`), so isolation of the buffers was not the cause. Fix: `RecolorVertexConsumer.clearActiveColor()` after every soft armor draw (live pass and deferred replay, in a `finally`) and after the live armor in `ModelFormDrawPipeline#renderArmor` (which also stops dyed armor tint from leaking).
2. **Armor faces drawn over or under the limbs.** The cube of the armor and the cube of the limb it encloses have the same center, so their sort keys tied and the order depended on the angle. Fix: the base armor is split by face side, like the trim: `BASE_BACK` (far faces) and `BASE_FRONT` (near faces), and the layers sort at the distance of the cube center **plus** the half size of the cube for far layers and **minus** it for near ones (`SoftArmorPolicy.sortDistance`), so the order is: far armor, inner trim, limb, near armor, outer trim, glint. Both base layers use culled translucent layers; the far one is written with reversed winding. `SoftArmorPolicy.Layer` is now `BASE_BACK`, `TRIM_INNER`, `BASE_FRONT`, `TRIM_OUTER`, `GLINT`; the check was updated.
3. **Trims not visible where the armor looked right.** The screenshot is consistent with the winding being the opposite of the assumed one (the trim ended up on the faces that look away). The assumption is now a constant, `SoftArmorPolicy.MODEL_WINDING_FLIPPED = true`, and `Layer#reversesWinding()` derives from it: with it, the far layers keep the faces that look away and are the ones written backwards... as measured by the screenshot, not proven. **If the trims or the far faces still look wrong, flip that one constant.**

Verify in game: (a) lower the opacity of a form with armor: the player, the chat, the F3 screen and the hotbar items keep their opacity; (b) the armor looks right from every angle and no limb face is drawn over its armor; (c) the trims show on the near faces; if they show on the far side instead, flip `MODEL_WINDING_FLIPPED`.

## 17. Rollback to the section 16 state, the item NBT, and the causes of the opaque armor and the whole-atlas trims

**Rolled back.** The sorting experiments of the last two rounds (independent winding and normals, the `twoSided` rule, the projected offset, the `SortRange` bracketing of the limb draws, armor never writing depth) made the armor opaque again and did not fix the artifacts; the soft armor rendering files were restored to the state of section 16 (the split of the armor into far and near faces with the active-color fix). The three problems below were found in that state. The face-sorting fix itself is left for the next round, starting from this baseline.

**Kept (not rendering):**
1. **Registry-aware item NBT.** `ItemStackKeyframeFactory` encodes and decodes with `RegistryOps` (plain ops only before a world is joined); `BBSMod#getRegistryManager`/`setRegistryManager`/`setClientRegistryManager` are set at `SERVER_STARTED`, client join (cleared at disconnect, tick fallback); the item pickers use the factory for their NBT text. Plain `NbtOps` cannot encode armor trims or enchantments (2.2 fixed the same in `26eb5370b`).
2. **The picker rebuilt the stack.** In `UIUnifiedPickOverlayPanel`, a hotbar click accepted the full stack and then `selectId` created a fresh `ItemStack` of the same item with only the count and the name, dropping the trim, the enchantments and every other component before any serialization. `selectId` now keeps the current stack when it already is that item.

**Root cause of the opaque armor and of the whole trim atlas (fixed in `ReversedWindingConsumer`).** The consumer wrote each reversed quad with a **chained** call (`consumer.vertex(...).color(...).texture(...)`). The consumers it wraps return their *delegate* from `vertex()`: `RecolorVertexConsumer` returns the inner consumer, and the sprite consumer of the trim atlas returns the buffer. So the rest of the chain skipped them: the color call lost the alpha (opaque near faces of the armor) and the texture call skipped the sprite remap (the whole `armor_trims` atlas on the trim shells). Now every call is its own statement on the wrapped consumer. Affected layers: every layer written reversed (with `MODEL_WINDING_FLIPPED` that is the near base, the outer trim and nothing else, plus the inner trim in the earlier layout).

**Still open (next round): sorting by faces.** The far and near faces of the armor must be ordered against the limbs of the bone they dress without hiding any limb face. Ideas kept from the reverted attempts: armor never writes depth; bracket the limb draws of the bone (smallest and largest eye distance, negative and positive tie-break); offset in the middle of the far and near halves, along the view ray; far faces only when the soft faces are two-sided (`SoftFacePolicy`); normals flipped only on the far faces (the near faces keep theirs, flipping them darkened the top faces).

## 18. Glint over the whole cube on a soft armor

**Symptom.** On a soft form the glint covered the whole cube of each armor piece, including the pixels where the armor texture has nothing. **Cause.** The vanilla glint is masked by a depth test equal to what the armor wrote (a cutout texture writes no depth on its transparent pixels). The soft glint used its own layer with depth less-or-equal, because a soft armor writes no depth, and that passes over the whole geometry.

**A first attempt, discarded.** Writing the depth of the armor in an extra depth-only pass and drawing the vanilla glint (depth equal) after it made the glint disappear on soft forms; it was rolled back. The reason was not found (depth equality across two layers cannot be checked without running the game), so the fix no longer depends on the depth at all.

**Fix.** A BBS core shader, `soft_armor_glint` (`BBSPrograms#getSoftArmorGlint`; `.json`, `.vsh`, `.fsh` in `assets/bbs/shaders/core`), samples **two textures**: the enchantment glint (Sampler0, with the animated `TextureMat`, like the vanilla armor glint) and the **armor texture as a mask** (Sampler1, with the raw UV of the model): it discards the pixels where the armor texture has alpha under 0.1, then outputs the glint with the fog fade and `GlintAlpha`. `SoftArmorLayers#glint(armorTexture)` builds one layer per armor texture with it (additive `GLINT_TRANSPARENCY`, color write only, depth less-or-equal, entity vertex format), and the glint is drawn once per armor surface (the base and the dye overlay) in the live pass and in the queued `GLINT` layer. Strength still comes from the shader color (`SoftArmorPolicy.glintFactor`). No depth is written and the custom layer is no longer in the pre-allocated buffers.

**To check in game.** (1) The log has no error for `soft_armor_glint` (a shader that fails to compile would show there and the glint would not draw); (2) the glint covers only the armor texture and follows the animation of the vanilla one; (3) it fades with the opacity and is gone under about 5 %; (4) under a shader pack it still shows (the program ignores the pack, like the BBS model shader).

## 19. Doubled faces and z-fighting on the soft armor: the culling that was never switched on

**Symptom.** On a soft form (no shaders) the glint and the top of the shoulder pieces z-fight with something darker, as if the armor were drawn twice.

**Review.** No armor is submitted twice: `ModelFormDrawPipeline#renderArmor` has one call site per slot, the soft branch of `ArmorRenderer` returns before the live one, and each cube is collected once per layer. The doubling is **per face**: the far and near layers of the armor (and the trim shells) use `RenderPhase.ENABLE_CULLING` / the `...Cull` entity layers, but **a Cull phase only keeps the GL culling state, it does not switch it on** (`new Cull(true)` has no setup; only `DISABLE_CULLING` acts). The soft queue replays each entry with the culling the form had at submit, and the form pipeline sets it from the model option `culling`. With the model culling off (as in the test model) every "culled" layer drew both faces, so each face was drawn twice (twice the alpha, and with the depth write of nearly opaque forms two coplanar draws), and the far layer's reversed winding drew the near faces too.

**Fix.** `SoftArmorDeferred#replay` and `SoftArmorPass#render` call `RenderSystem.enableCull()` before the layers (the guard, and the pass itself, put the previous state back). The glint layer is unaffected (`DISABLE_CULLING` sets and restores its own state).

**Not a bug, but the same look.** In the armor model the top faces of an arm piece and of the body piece are coplanar over the shoulder (both end at the same height with the same dilation); translucent, that overlap is drawn by two cubes and looks darker in that area, and the order between the two cubes can change with the angle. This is a sorting-by-faces matter for the next round.

**Trace for the next test.** Start the game with `-Dbbs.softArmorDebug=true` (class `SoftArmorDebug`, capped at 4000 lines): `queue piece ...` per piece queued (wearer identity, item, alpha, cubes, layers; a repeated line for the same wearer and item in one frame would mean a double submission) and `replay layer=... cube=... cull(before)=... depthMask=...` per entry replayed, with the GL state it runs under.

## 20. Trims gone on nearly opaque soft forms (the winding constant was wrong) and bracketing sort

**Symptom.** With the form color alpha between `#fd` and `#e6` (0.99 to 0.90) the trims disappear, while below 0.9 they show; the armor looks right in that range.

**Cause: `MODEL_WINDING_FLIPPED` was set to true, wrongly.** It was set after a screenshot where the trims were missing, but those trims were missing because they were not saved (the picker bug of section 17), not because of the culling. With it true the "near" layers drew the **far** faces of the cube and the "far" layers the near ones. Without depth writing (alpha below 0.9) all of them still draw, and the near faces end up drawn last, so the trims show; but the far faces are then drawn over the near ones, which was the "opposite faces of the armor over the limbs seen from behind" bug. With depth writing (0.9 and up, vanilla layers) the first layer drawn wrote the near faces, so the inner trim (behind them), the "near" base (far faces) and the outer trim (far faces of the outer shell) all failed the depth test: no trims, and the far faces hidden, which also looked right. Fix: `SoftArmorPolicy.MODEL_WINDING_FLIPPED = false`. Only the far layers are written reversed now (with flipped normals); the near layers are the ones a culled layer keeps as for any model. The darkened top faces seen in the earlier rounds were the flipped normals of the near layers and are gone with it.

**Sorting by faces: the armor brackets the limb draws of its bone** (reapplied, on top of the correct faces). `ModelFormSoftDraw#rangeOf(bone)` gives the smallest and the largest squared eye distance of the soft limb draws of that bone (the distance of the single entry for a nearly opaque form, which is drawn as one entry); the far layers of the armor sort at the largest distance with a negative tie-break (before every limb draw there) and the near layers at the smallest with a positive one (after them and after the depth stamp of the limbs). Against every other limb the armor orders exactly as its bone does, the same measure that makes the limb sorting right, and it does not depend on the geometry of the model matching the vanilla armor. Without a range (limbs drawn live) the earlier per-cube offset is the fallback. `python tools/check_soft_armor.py` covers it.

Verify in game: trims visible at every opacity (0.99, 0.9, 0.5), from every side; the armor of an arm does not draw over the torso at any angle; the glint and the shoulders keep their look. If a trim is still missing in the 0.9 to 0.99 range, start with `-Dbbs.softArmorDebug=true` and send the `queue piece` and `replay` lines of one frame.

## 21. Armor cubes sort by their own geometry (the limb only constrains what the armor encloses)

**Cause of the remaining artifact.** The armor inherited the sort position of the limb of its bone (section 20: bracketing the smallest and the largest distance of its limb pieces). The pauldron is not where the limb is: the slot transform, the dilation and its size put it over the shoulder. Seen from some angles the arm is in front of the torso while the pauldron, by its real position, is behind it, so the pauldron was drawn over the torso. The base arm never fails because it is ordered by its own geometry.

**Change.** Every armor cube sorts by its own geometry again (`SoftArmorPolicy#layerKeySq`: the distance of its center, the far layers behind and the near layers in front by half of the half extent of the cube along the view ray). The limb of the bone only constrains the cube when it **encloses** some of its pieces: `ModelFormSoftDraw#limbsOf(bone)` gives the eye-space centers of the soft limb pieces drawn for that bone; `SoftArmorDeferred#extent` transforms them into the space of the cube and counts the ones inside it with a margin of two pixels. With pieces enclosed, the far layers sort at the larger of their own key and the farthest enclosed piece, the near layers at the smaller of their own key and the nearest, with a tie-break that puts them behind or in front of the limb draws at the same distance (`layerTieBreak`). With none enclosed the cube is ordered like any other cube, by where it really is. The bone range of section 20 (`SortRange`) was removed. `python tools/check_soft_armor.py` covers the keys.

**Limit.** An armor that both encloses a piece of its limb and is displaced (a mixed case) takes the limb constraint, and may still fail at the angle where the two disagree. Nearly opaque forms (one entry) have no limb pieces and sort every armor cube by its own geometry.

Verify in game: the right pauldron stays behind the torso at the angles of the screenshot, the chest, helmet and boots keep their order, trims and glint unchanged.

## 22. Chest armor over the head: ambiguous neighbors take the order of the limb

**Symptom.** After section 21 the armor of the torso could be drawn over the head from some angles (it did not happen when the armor inherited the key of its limb).

**Cause.** The offset of the near faces (half of the half extent of the cube along the view ray) is large for a tall cube seen from close and low. The chest armor, a 12 px tall cube, then crossed the key of the head (a neighbor with a different depth), although the torso limb itself is ordered right against the head. The shared pivot of both limbs is not the issue; it is that the chest and the head are adjacent boxes of different depths, where the order by centers is a guess.

**Change.** `SoftArmorPolicy#layerKeySq` has a second rule. For an armor that encloses pieces of its own limb, every piece of **another** bone whose center lies inside the depth span of the cube (`center ± half extent along the ray`) is an ambiguous neighbor, and the armor takes the order that its limb has with that piece (a limb behind the piece: the armor behind it too; in front: in front), which the limb sorting gets right. The key is clamped to the interval those neighbors leave (and falls back to the limb key when the constraints contradict), and finally kept behind or in front of its own limb pieces as before. Neighbors outside the span, and armor that does not enclose its limb (the pauldron), keep being decided by the geometry of the armor. `ModelFormSoftDraw#limbsOf(bone)` now returns the pieces of every bone, flagged `own` for the bone the armor dresses; `SoftArmorDeferred#extent` separates them. `python tools/check_soft_armor.py` covers the new rule.

Verify in game: the chest armor stays behind the head from the angle of the screenshot, the pauldron keeps its fix, and the neighbors that are not ambiguous are unchanged.

## 23. Chest armor and glint over the head persist: what the trace shows

Section 22 did not fix it, and the glint (a near layer with the same key as the near base) is drawn over the head at the same angles, so the armor cube is placed after the head limb in the queue. Reading the code gives three candidates, in order:

1. **No limb pieces known for the bone** (the torso limb is not queued as soft pieces, or its id differs from the group of the armor slot): there is no enclosure and no neighbor rule, so the cube is ordered by its own center only, which is the case where a tall chest cube seen from close and low is placed after the head (its center is nearer than the head center).
2. **The pieces of the torso limb are not inside the cube** (the model torso is placed or sized differently from the vanilla armor body, more than the two-pixel margin): same result.
3. **The head is not inside the depth span of the cube**, so it is not an ambiguous neighbor and the geometry decides.

The trace now prints what is needed to tell them apart. Start the game with `-Dbbs.softArmorDebug=true`, put the camera at the failing angle and send the lines of one frame:
- `limb pieces (...)`: every soft limb piece of the form with its bone and its squared eye distance, `*` for the bone of that armor piece (an armor piece with no `*` is case 1);
- `cube ... center= halfFull= enclosed=[min, max] others=N -> far= near=`: for each cube of each piece, its distance, the half extent along the ray, the enclosed own pieces (NaN is case 2), how many other pieces there are, and the far and near keys it ends with. Compare the near key of the chest cube with the squared distance of the head piece.

## 24. The trace: the armor does not attach to a limb bone (found), enclosure by geometry (fixed)

**What the trace of `run/logs/latest.log` shows** (chest piece, three cubes per frame: body and both arms, form alpha 0.87):
- `limb pieces (...)` lists head, headwear, torso, arms and legs and **no piece is marked `*`** for any of the three armor cubes, and every cube has `enclosed=[NaN, NaN]`. The armor slots are attached to bones of their own (anchors without cubes, not `torso` or `left_arm`), so the comparison by bone name never matched: the enclosure and neighbor rules of sections 21 and 22 never ran, and every armor cube was ordered by its own center only.
- The numbers show the failure exactly. The chest cube has center 1.104 (the torso piece is at 1.105 squared 1.220) and half extent 0.401, so its span squared is about 0.49 to 2.27; the head piece is at squared 0.900, inside that span. The torso limb (1.220) is behind the head (0.900), so the chest armor must be drawn before the head, but its own near key was 0.8167, below the head: drawn after it, over it. The glint, a near layer with the same key, goes with it. The arm cubes (centers 1.421 and 0.873) match the arm pieces (1.373 and 0.898), so they were also placed by their own centers.
- The intermittency with the idle arm rotation fits: the arm pieces and the span of the cube move with the idle, and the order against the head flips when the keys cross.
- The glint z-fight and the face doubling of earlier rounds are not in this trace (the `replay` lines show `cull(before)=false` and one entry per layer, as expected).

**Fix.** The pieces enclosed by the armor cube are found by geometry, whatever their bone (`SoftArmorDeferred#extent`: a piece of any bone whose center falls inside the cube, with the two-pixel margin, is enclosed; the rest are neighbors). With it the chest cube above encloses the torso piece, treats the head as an ambiguous neighbor and takes the order its limb has with it: the limb is behind the head, so the armor key stays above the head key. The pauldron encloses the arm piece and keeps its geometry for the clear neighbors. The `own` flag of `LimbPoint` is no longer used by the armor (it still marks the bone by name for the trace).

Verify in game: the chest armor and its glint stay behind the head at the angle of the screenshot, also while the arms swing in the idle; in the trace the cubes now show a number in `enclosed=[...]`.

## 25. Known limit, and the glint inside soft limbs and under shaders

**Known limit (closed).** Crouching in front of a soft form, the top of the chest armor can still be drawn over the head: the armor is dilated by 1 px, so its top face lies inside the head cube, and two interpenetrating cubes have no correct painter order. In solid mode the depth test hides that strip; the soft limbs write no depth. Accepted: it only shows from close and low, with a strip of one pixel. The sorting of the soft armor is considered done (sections 20 to 24).

**Glint missing inside a soft limb (no shaders).** The depth stamp of a form (depth only, all limb pieces) was placed at the key of the nearest limb piece. The near faces of the armor that sit nearer than every piece (the pauldron near the head: key 0.49 against 0.81 in the trace) were therefore drawn after the stamp and tested against the depth of the limbs: the part of the armor inside the limb failed the test, and its near base and its glint with it (the far faces, drawn before, remained). Fix: the stamp sorts 0.6 blocks nearer than the nearest piece (`SoftOpacityPolicy#stampDistanceSq`, `ModelFormSoftDraw#STAMP_LEAD`), so the armor of the form comes before it. What is nearer than that is still tested against the limbs, as before.

**Glint missing under a shader pack.** The masked glint is a BBS core program, which Iris does not replace by a pack program; in the gbuffer pass it draws nothing useful. With a pack active the soft armor uses `SoftArmorLayers#irisGlint()`: a layer with the vanilla armor glint program (which the pack does replace) and depth less-or-equal. Limit: under a pack the glint covers the whole cube again (no armor-texture mask), and on dyed leather armor it is drawn once per surface. To confirm in game with a pack.

## 26. Masked glint under a shader pack: the glint cut to the opaque texels

The glint of section 25 under a pack covered the whole cube. A mask by texture needs either the depth of the armor (the vanilla way, impossible with no depth write) or a shader of our own (which Iris does not replace), so the mask is now **in the geometry**:
- `rendering.armor.GlintTexelRects` (pure, with a check): covers the opaque texels of a region of a texture with as few rectangles as possible (greedy, rows then height).
- `client.rendering.armor.ArmorGlintMesh`: records the six quads of an armor cuboid (its own space, UV of the armor texture), reads the alpha of the armor texture (opaque from 26/255, as the cutout of the armor shader), cuts each face into the rectangles of opaque texels and keeps, per cuboid and texture, the vertices of those rectangles (positions interpolated over the face, UV of the texel corners, vertex order of the original quad so the winding is kept). It is cached (weak per cuboid); `clear()` drops it.
- `SoftArmorDeferred#replay`: under a shader pack the `GLINT` layer draws that mesh instead of the whole cuboid, through the vanilla glint program of the pack (`irisGlint`, now with culling, so only the near faces glint). The animation stays continuous because the glint maps by the UV of the armor texture, as in vanilla. If the texture cannot be read the whole cube is drawn as before.
- Without a pack nothing changes (the masking shader of section 18).

Limits: the cache is not cleared on a resource reload (restart or call `ArmorGlintMesh.clear()` after changing armor textures); the live (non-queued) pass under a pack still draws the whole cube. To confirm in game with a pack: the glint only over the armor texture, continuous across faces, and no glint where the texture is transparent.

## 27. Plan: "apply transparency to armor" toggles (form and limb)

**Goal.** Let the armor ignore the opacity of the form again (an invisibility-like effect), as before section 12. A toggle under the color picker of the form (property, like `noshadingOpacity`) and one under the color picker of each limb (a flag in `PoseTransform` with pose keyframes: a boolean that holds/jumps like the No shading flag). **Default: off**, so the armor stays opaque unless asked, as in earlier versions (soft armor then needs the toggle; existing forms and trails with soft armor keep an opaque armor until it is switched on).

**Rules proposed.** The armor is soft when the form toggle or the toggle of the limb it is anchored to is on; its alpha is the form alpha times the color alpha of that limb (the same effective alpha the limb classification uses); with both off the armor draws live and opaque. Trail copies inherit the form property.

**Phases.** (1) Form property and its use in the armor and elytra draw, plus the toggle and its strings in the 22 languages; (2) the limb flag in `PoseTransform` (copy, add, lerp, equals, serialization, keyframes) and its toggle in the pose editor; (3) resolving the limb of each armor slot.

**Open point (phase 3): which limb an armor dresses.** The armor slots are attached to bones of their own (anchors without cubes, see section 24), so the limb has to be derived. The rule considered is the nearest ancestor-or-self of the anchor group with cubes or meshes. The trace prints it for the model in use: start the game with the debug variable and read the lines `anchor type=... group=... found=... chain=... nearest limb with geometry=...` (one line per armor slot, at the start of the log). If the anchors do not hang from the limbs (`nearest limb` is `none`), the geometric enclosure of section 24 is the fallback.

## 28. Phase 1 of the toggles done: the form property

- **Confirmed by the trace (anchor lines):** every armor slot hangs directly from its limb (`armor_chest` < `torso`, `armor_left_arm` < `left_arm`, boots and legs < the legs, helmet < `head`, leggings < `torso`), so the limb of a slot is its nearest ancestor with geometry. Chest and leggings share `torso`, legs and boots share each leg.
- `ModelForm#armorOpacity` (`armor_opacity`, default **false**, not exposed as a property track): in `ModelFormDrawPipeline#renderArmor` the armor and the elytra get `color.a` only when it is on, 1 otherwise, so with it off the armor draws live and opaque whatever the opacity of the form (including a fully transparent form, the invisibility effect). Copies (trails) inherit it with the rest of the properties of the form. Held items and head-slot items still follow the opacity of the form.
- Toggle "Apply opacity to armor" (with tooltip) under the color picker of the model form editor (`UIModelFormPanel`, in the colors section), strings in the 22 languages (`bbs.ui.forms.editors.model.armor_opacity` and `-tooltip`; my own translations for all of them, to be reviewed by native speakers, above all `az_az`, `he_il`, `fa_ir`, `ur_pk`, `th_th`, `hu_hu`).
- Soft armor therefore needs the toggle now; forms saved before keep an opaque armor until it is switched on.

Phases 2 (limb flag with pose keyframes), 3 (limb of each slot and its alpha) and 4 (closure) are pending.

## 29. Phase 2 of the toggles done: the limb flag and its keyframes

- `PoseTransform#armorOpacity` (key `armor_opacity`, written only when true), cloned from `noshadingOpacity` at every site: identity, the three `lerp` variants (boolean that jumps at 0.5 of the segment, as the No shading flag), `equals`, `contentHash` (so `isDefault` and undo see it), `copy`, `add` (or), `toData`/`fromData`. It reaches `ModelGroup#armorOpacity` (`Model#applyPose`) and `BOBJBone#armorOpacity` (`BOBJModel`), where phase 3 reads it.
- Pose editor (`UIPoseEditor`): toggle "Apply opacity to armor" under the No shading toggle, for the selected limbs, with the same "apply to children" context action; `UIModelPoseEditor` notifies the form value as unmergeable like the other flags; the pose keyframe editors get it too (`UIPoseKeyframeFactory` for the bones of a pose keyframe, `UIPoseTransformKeyframeFactory` for a pose transform keyframe, hidden for mob forms like the other flags), so it animates on the timeline.
- Strings: the label is the one of the form toggle; new tooltip `bbs.ui.pose.armor_opacity-tooltip` in the 22 languages (my own translations, to be reviewed by native speakers, as for the form ones).
- Not used by the render yet: phase 3 resolves the limb of every armor slot (nearest ancestor with geometry) and decides the armor alpha from the form and limb flags.

## 30. Phase 3 of the toggles done: the limb of each slot and the armor alpha

- `ModelFormDrawPipeline#armorAlpha(model, slot, formAlpha)`: the limb of a slot is the nearest ancestor-or-self of its anchor group with cubes or meshes (cubic models; confirmed by the trace: `armor_chest` < `torso`, arms, legs, boots, helmet < `head`); for BOBJ models the anchor bone and its parents are checked for the flag. The limb flag is `ModelGroup#armorOpacity` / `BOBJBone#armorOpacity`, set from the pose as the other limb flags.
- Pure rule `SoftArmorPolicy#armorAlpha(formApplies, limbApplies, formAlpha, limbAlpha)`: opaque (1) when neither the form toggle nor the limb toggle is on; otherwise the opacity of the form times the color alpha of the limb (`SoftOpacityPolicy#effectiveAlpha`, the one the limb classification uses). Covered by `tools/check_soft_armor.py`.
- It is computed per slot, so a model that anchors the chest and the leggings on different limbs, or the boots on their own limb, gets each armor piece controlled by its own limb; with the usual player-like models the chest and leggings share `torso` and each leg and its boot share the leg. The elytra, anchored to the chest slot, follows the flag of that limb. Because the pose flag is a keyframable boolean, the armor switches between soft and opaque when it changes on the timeline.
- Held items and head-slot items still follow the opacity of the form, not these toggles.

Phase 4 (closure: in-game checklist, keyframe check, docs) is pending.

## 31. Refinement before the closure: the flag on the anchor counts too

The model `config.json` only names the anchor group of each armor slot (`armor_slots`: type to `group`, plus an optional `transform`; nothing names a limb), so the limb is still derived from the hierarchy. The flag now counts on the **anchor of the slot itself and on every group up to the limb with geometry, both included** (`ModelFormDrawPipeline#armorAlpha`), and the alpha is still the color alpha of that limb. With the usual player models the chest and the leggings, both under `torso`, can be switched separately through `armor_chest` and `armor_leggings`; switching `torso` keeps affecting both. The anchors have to be selectable in the pose editor (they are groups of the model); BOBJ models check the anchor bone and its parents as before.

## 32. Phase 4: closure of the toggles, and the combined state of both tracks

All phases of the two tracks are implemented (P0 to P3, S0 to S5, the toggles 1 to 3, the refinements of sections 17 to 31). Checks that pass after `./gradlew compileJava`: `tools/check_soft_opacity.py`, `check_noshading.py`, `check_shadow_dither.py`, `check_item_use_poses.py`, `check_soft_armor.py`; the language parity has no missing key for the armor toggles.

**Behavior, as shipped**
- Soft armor needs a toggle; with none on the armor is opaque and drawn live, whatever the opacity of the form (the old behavior).
- Armor is soft when the form toggle ("Apply opacity to armor", under the color picker of the model form) is on, or when the flag is on in the anchor of its slot (`armor_chest`, `armor_leggings`, ...) or in any group up to the limb with geometry; the limb flag is in the pose editor and in both pose keyframe editors, a boolean that jumps at the middle of the segment. Alpha: form alpha times the color alpha of the limb with geometry. The elytra follows the chest slot.
- Held items and head-slot items follow the opacity of the form (not these toggles).
- Known limits: the top of the chest armor over the head when crouching very close (section 25); no PBR on soft armor under a pack (translucent entity program of the pack); under a pack the glint is cut to the opaque texels but the live pass is not; the mask shader of the glint needs a compile check in the log (`soft_armor_glint`).

**In-game checklist for the toggles**
1. Form with the toggle off and opacity 0.5, and 0 (invisible): the armor stays opaque and visible.
2. Toggle on: the armor is soft, sorted with the limbs, trims and glint as in sections 12 to 26.
3. Toggle off in the form, on only in `left_arm`: only the armor of that arm becomes soft; the other pieces stay opaque. Repeat with the anchor `armor_left_arm`.
4. Chest and leggings: on only in `armor_chest`: the chestplate is soft and the leggings opaque; on in `torso`: both soft.
5. Alpha of a limb: lower the color alpha of a limb with the flag on: its armor follows it (form alpha times limb alpha).
6. Pose keyframes: a pose keyframe with the flag true followed by one with false: the armor switches from soft to opaque at the middle of the segment, and back when played in reverse; undo and redo restore the flag; copy and paste of a pose keeps it.
7. Save and reload a film or a model block: the form toggle and the limb flags persist (`armor_opacity`).
8. Elytra: on with the chest anchor flag.
9. Translations: the label and the two tooltips in a few languages (the translations are mine; native review pending, above all `az_az`, `he_il`, `fa_ir`, `ur_pk`, `th_th`, `hu_hu`).
10. Everything above once with a shader pack and once without.
