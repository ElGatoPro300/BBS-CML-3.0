# Armor fidelity, Iris armor hooks and head items (skulls) — port blueprint (2.2 → 3.0)

> **Status:** **A0 ✅ (inventory, no code)**, **A1 ✅ (trim shells + trim glint)**, **A2 ✅ (Iris armor hooks)**, **A4 ✅ (head slot + skulls on model forms)**; **A5a ✅ (model block equipment data)**; **A5b ✅ (editor equipment slots)**; **A5c ✅ (model block world / item render)**; **A6 ✅ (closure)**, **A7 ✅ (spyglass)**. All phases implemented; in-game verification pending. Phases **A0–A7**.
> Related: [iris-sodium-alignment-plan.md](iris-sodium-alignment-plan.md) (Iris classes only in `utils.iris` / `mixin.client.iris`, gates through `BBSRendering`), [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md) (queues, `RenderStateGuard`), [code-organization.md](code-organization.md), [../plans/cml2-to-cml3-port-roadmap.md](../plans/cml2-to-cml3-port-roadmap.md).
> Functional spec (2.2, read only): `cubic/render/vanilla/ArmorRenderer.java`, `utils/iris/IrisArmorHooks.java`, `utils/iris/IrisEntityArmorContext.java`, `forms/renderers/utils/BbsHeadItemSpace.java` and, in `ModelFormRenderer`, `renderHeadSlotItem`, `renderSkullOnHead`, `renderSpyglassOnHead` (written by reading; nothing was run).

## 1. What the comparison found

| Feature | 2.2 | 3.0 today | Gap |
|---|---|---|---|
| Armor pieces, dyed leather, overlay | yes | yes (`ArmorRenderer`, 169 lines) | none seen |
| Enchantment glint on armor | yes, own `renderGlint` | yes, same idea | parity not compared line by line |
| Armor trims | **two shells** (1.005 outer, 0.995 inner scale baked into the vertices) so the trim shows on inner faces and does not z-fight with the armor | one pass at scale 1 | **missing** shells |
| Glint on the trim | a separate pass fed the **same vertices as the trim** (`VertexConsumers.union`), so trim and glint cannot desync | no glint on the trim | **missing** |
| Elytra | inside `ArmorRenderer` (wing pivots, fly progress, glint) | separate `ElytraRenderer` (95 lines) | to compare |
| Iris: entity and item ids baked into armor vertices | `IrisArmorHooks` (Iris-optional entry points) + `IrisEntityArmorContext` (sets `CapturedRenderingState` entity, block entity, rendered item and trim ids) | **none** | **missing**; without it the pack shades armor and heads as a plain entity with id 0 |
| Head slot items that are not armor (blocks, command-equipped items) | `renderHeadSlotItem` with `BbsHeadItemSpace` transforms | none | **missing** |
| Mob and player **skulls** on the head | `renderSkullOnHead` (`SkullBlockEntityRenderer` models, profile, limb animation progress) | none (`skull` only in `StructureWorld`) | **missing** |
| Active spyglass drawn on the head | `renderSpyglassOnHead` (needs `ItemUseRenderState`, `ProceduralItemUsePoses`) | none, and those helpers are absent | optional, out of the main line |
| Head bone of a model | `ModelInstance#getHeadBone()` from `View.headBone` | `View.headBone` exists, no accessor on `ModelInstance` | trivial |

The armor path of 3.0 is `ModelFormDrawPipeline#renderArmor` → `ActorEntityRenderer.armorRenderer.renderArmorSlot`; held items go through `renderItems`. Heads have no slot yet.

## 2. Decisions

| # | Decision | Recommendation |
|---|---|---|
| A-D1 | **Domain / adapter.** Constants (trim shell scales, head item scale and bias, spyglass pitch limits) are pure Java in `mchorse.bbs_mod.rendering.armor`; everything that touches the matrix stack, vertex consumers, `SkullBlockEntityRenderer` or Iris is a client adapter. | As described. |
| A-D2 | **Iris access only through `utils.iris`.** Port `IrisArmorHooks` (the class renderers call; it never loads Iris classes when Iris is absent) and `IrisEntityArmorContext` (the only one that imports Iris), gated by `BBSRendering`. | Port both, split as in 2.2, reorganised: one `Scope` type, no static mutable state. |
| A-D3 | **Do not wrap the buffers with Iris phase shards.** 2.2 documents that `EntityRenderStateShard` called during an isolated `Immediate.draw()` leaves the world renderer with a non-empty pose stack (crash "Pose stack not empty"); `wrapEntityBuffers` is an identity there. Keep that rule. | Keep. |
| A-D4 | **One head slot, one place.** A `HeadSlotRenderer` (client adapter, a collaborator of the model draw pipeline like the armor one) draws the head slot of any `ModelForm`, so model forms, model blocks and the inventory share it; `ModelFormRenderer` gets no new method. | As described. |
| A-D5 | **Head items are live draws.** They are drawn by the vanilla item and skull renderers through the consumer provider, so they do not enter the soft or post-composite queues; a soft or No shading form keeps its head item opaque and lit by the pack (listed as a known limit, like items and armor today). | Accept. |
| A-D6 | **Spyglass is not in the main line.** It needs two helpers that 3.0 does not have (`ItemUseRenderState`, `ProceduralItemUsePoses`) and arm-pose work. | Own optional phase A7; decide later. |
| A-D7 | **No migration, same data.** Nothing new is stored: armor and heads read the entity's equipment as today. | As described. |

## 3. Phases

| Phase | Content | Reasoning |
|---|---|---|
| **A0** ✅ | **Read-only inventory.** Confirm where each target gets its equipment: world model form, `ModelBlockEntity`, the inventory and hotbar item (`ModelBlockItemRenderer`, `FormRenderType.ITEM_INVENTORY`), hand and ground, the form editor preview (`ui`), and the film actor. Compare `ElytraRenderer` with the 2.2 elytra and the glint code of both armor renderers line by line. Output: a short table in this document with the exact call sites and what each target does when the equipment is empty. No code. | Medium |
| **A1** ✅ | **Trim and glint fidelity (no Iris).** `rendering.armor` constants for the two shells; `ArmorRenderer#renderTrim` draws the outer and inner shell with the scale baked in the vertices; the trim glint is a `VertexConsumers.union` of the trim consumer and the glint layer; base armor keeps its own glint at scale 1. | Medium |
| **A2** ✅ | **Iris armor hooks.** `utils.iris.IrisArmorHooks` + `IrisEntityArmorContext` (entity id with the player fallback for stub entities, item id, rendered item id, trim id, block entity id for skulls; scope that restores the previous state), the `isActive` gate (Iris on, rendering the world, not the shadow pass), calls in `ArmorRenderer` (per piece, per trim) and `ElytraRenderer`. | **High** |
| **A3** | **Elytra parity.** From A0: wing pivots, fly progress, glint, Iris ids, placement on non-player bodies. | Medium |
| **A4** ✅ | **Head slot, items and skulls.** `ModelInstance#getHeadBone`; `rendering.armor.HeadItemSpace` (pure numbers) and its adapter (matrix application and the `ModelTransformationMode.HEAD` mode); `HeadSlotRenderer` for non-armor head items; the skull branch through `SkullBlockEntityRenderer.renderSkull` with the models cached in an instance, the profile layer, and the limb animation progress (the vehicle's when mounted); the BOBJ "zero-size oak button first" workaround; the `Scope` of A2 for the equipped item. | **High** |
| **A5** | **Model blocks, inventory and slots.** Run the head slot and the armor from A1 to A4 in every target of A0: model block in the world; **inventory, hotbar and slots** (GUI scale, normal matrix, lighting of the GUI, no Iris ids since the GUI is not a world pass, `RenderStateGuard` already in `ModelBlockItemRenderer`); hand and ground; the form editor preview. Decide what each does with empty equipment and with a skull profile that is not loaded yet. | **High** |
| **A6** ✅ | **Interplay and closure.** Head items and armor with a soft or No shading model (live, opaque, documented); picking and the shadow pass (skip, as items do); settings and strings only if a switch is wanted; the in-game checklist; README and roadmap rows. | Medium |
| **A7 ✅ (optional)** | **Spyglass on the head.** Port the two helpers and `renderSpyglassOnHead` with the arm pose. Only if wanted. | High |

## 4. Risks

| Risk | Mitigation |
|---|---|
| Pose-stack crash from phase wrapping (2.2 history) | A-D3: set ids in `CapturedRenderingState` only, never wrap buffers. |
| Iris classes loaded without Iris | `IrisArmorHooks` is the only class renderers call; `IrisEntityArmorContext` is touched only after `BBSRendering.isIrisLoaded()`. |
| Skull profile (player heads) loads asynchronously and shows the default skin first | Use the vanilla `SkullBlockEntityRenderer.getRenderLayer(type, profile)` path, which already falls back. |
| Mounted entities and stub entities have no limb animator | Same fallbacks as 2.2 (`getLimbPos`). |
| GUI and hotbar GL state leaks (seen with model block items) | Keep every draw inside `RenderStateGuard`; no raw `GL11` state writes (see the how-to). |
| Trim shells doubling the cost of armor | Only when the piece has a trim; the shells share one part render list. |

## 5. Verification (in game, per phase)

Iris off, Iris on (Complementary or BSL), Sodium on: dyed, enchanted and trimmed armor on a player-type model; the same with a mob head, a player head with a profile, a carved pumpkin and a block in the head slot; in the world, as a model block, in the inventory, the hotbar and a slot, in the hand and on the ground, and in the form editor preview; compare against the same scene in 2.2.

## 6. Open points for the user

1. **Spyglass (A7):** in or out of this port?
2. **MobForm:** `MobFormRenderer` equips stacks on a real entity and uses vanilla renderers; is its armor and head already correct in 3.0, so only `ModelForm` needs this work?
3. **Order:** A0 first (read-only), then A1 (no Iris), A2, A4, A5. Fine, or move the Iris hooks later?

## 7. A0 results (read-only inventory, 3.0 call sites)

### 7.1 Where armor and held items are drawn

`ModelFormDrawPipeline#renderGeometry` (only when not picking): `renderItems` for main and off hand, then `renderArmor` for each `ModelInstance.armorSlots` entry. `renderArmor` multiplies the bone matrix and the slot transform, draws the elytra through `ElytraRenderer` (not in the form editor, `ui`) or any other piece through `ActorEntityRenderer.armorRenderer.renderArmorSlot`. There is **no head-slot item path**, and the draws are live (never queued), with `consumers.draw()` per piece.

### 7.2 Where each target gets its equipment

| Target | Entity the form is drawn with | Equipment source | State in 3.0 |
|---|---|---|---|
| Players and mobs in the world drawn as a model form | `MCEntity` | the real entity | armor, held items: yes; head items and skulls: **no path** |
| Film actor / replay | `ActorEntity` / replay entity | `ReplayKeyframes` sets the six slots from keyframes | armor, held items: yes; head: no path |
| **Model block in the world** | `ModelBlockEntity#getEntity()` | **`ModelProperties` has no equipment fields in 3.0** (2.2 has `itemMainHand`, `itemOffHand`, `armorHead/Chest/Legs/Feet` and `update(entity)` copies them into the entity) | **nothing can be equipped**, so no armor, no held item, no head item |
| **Model block item** (inventory, hotbar, slots, hand, ground) | `ModelBlockItemRenderer.Item#formEntity`, a `StubEntity`, refreshed by `properties.update(formEntity)` | same as above | **empty** for the same reason |
| Form editor preview | `previewEntity` (`StubEntity`) | the editor | armor yes only if the editor equips it |
| `MobForm` | a real `LivingEntity` copy | `MobFormRenderer` equips main hand, off hand and head on it and uses the vanilla renderers | uses vanilla for armor and heads; **not part of this port** |
| Item and Block forms, billboards | none | none | not applicable |

So the "model blocks and inventory" requirement is **not only rendering**: the model block must first be able to hold equipment (data, save format, the editor panel `UIModelBlockPanel` of 2.2 that sets the six slots, network) before any armor or head can show there. 2.2 has all of that; 3.0 has none of it.

### 7.3 Corrections to section 1

- **Elytra:** the 3.0 `ElytraRenderer` is **more complete** than the 2.2 elytra inside `ArmorRenderer`: it animates the wings from a `PlayerAnimationEntity` (pitch, yaw, roll and age), picks the player's wing or cape texture, and draws the glint with `ItemRenderer.getArmorGlintConsumer`. The 2.2 one pins static wing pivots. **Nothing to port**; only the Iris hooks of A2 apply to it. Phase A3 is removed.
- **Armor glint:** both versions glint the base armor; the difference is only the trim glint (A1).
- **`MobForm`** needs nothing: it already uses the vanilla layers.
- **Head bone:** `View.headBone` exists in 3.0; `ModelInstance` lacks the `getHeadBone()` accessor, and the model block renderer reads `model.view.headBone` directly (`ModelBlockEntityRenderer` line 222).

### 7.4 Phases after A0 (revised)

| Phase | Content | Reasoning |
|---|---|---|
| A1 | Trim shells and trim glint in `ArmorRenderer` (unchanged) | Medium |
| A2 | Iris armor hooks, applied to armor and the elytra (unchanged) | High |
| ~~A3~~ | removed (3.0 elytra is already ahead) | none |
| A4 | Head slot items and skulls for `ModelForm` (unchanged) | High |
| **A5a** ✅ | **Model block equipment: data.** `ModelProperties` item and armor fields, save and load, `update(entity)` copying them, network sync (copy the 2.2 fields and keys; no migration) | Medium |
| **A5b** ✅ | **Model block equipment: editor panel** in `UIModelBlockPanel` (six slots, as in 2.2; strings; `organize_lang.py`) | Medium |
| **A5c** ✅ | Armor and head in the model block world render, the inventory, hotbar, slots, hand and ground, and the editor preview, with the GUI lighting and `RenderStateGuard` | High |
| A6 | Interplay, checklist, docs (unchanged) | Medium |
| A7 | Spyglass (optional, unchanged) | High |

## 8. A1 results (trim shells and trim glint)

- New pure constants `rendering.armor.ArmorTrimShells` (`OUTER_SCALE` 1.005, `INNER_SCALE` 0.995, `scales()`).
- `ArmorRenderer#renderTrim` now draws the trim twice (outer then inner shell) with the scale baked in the vertices, and when the stack has a glint the trim consumer is a `VertexConsumers.union` with the armor glint layer, so the trim glint shares the trim vertices. The base armor keeps its own glint at scale 1.
- No Iris code (that is A2). `compileClientJava` passes. In-game check: a trimmed, enchanted armor piece on a model form shows the trim from inside and outside with no trim/glint z-fight.

## 9. A2 results (Iris armor hooks)

- `utils.iris.IrisArmorHooks` (public, Iris-free API: `beginEquippedItem` scope, `beginTrim`, `endTrim`; gated by `BBSRendering.isIrisShadersEnabled()`) and package-private `IrisEntityArmorContext` (only loaded with a pack active). It sets `CapturedRenderingState` entity (player ids as fallback for stub entities), rendered item (block state ids for block items) and, per trim, `EntityState.interposeItemId` with `trim_<material>`. The scope restores the previous values. Active only in the world pass, never in the shadow pass or the GUI.
- Buffers are **not** wrapped with Iris phase shards (pose-stack crash); the 2.2 identity `wrapEntityBuffers` was dropped.
- Call sites: `ModelFormDrawPipeline#renderArmor` opens one scope around both the armor and the elytra branch; `ArmorRenderer#renderTrim` brackets the trim shells. Held items are untouched (A4/A5 reuse `beginEquippedItem`).
- `compileClientJava` passes. In-game check with a pack (Complementary): armor on a model form gets the pack's armor materials/PBR, trims get the trim material, nothing leaks to the next entity (no tint on later mobs), no "Pose stack not empty" crash; without a pack nothing changes.

## 10. A4 results (head slot items and skulls on `ModelForm`)

- `rendering.armor.HeadItemSpace` (pure constants: item scale 0.625 and lift, skull scale 1.1875 and offset, skull yaw) and client `forms.renderers.model.HeadSlotRenderer`, owned by `ModelFormDrawPipeline` and called after the armor loop (live, not picking, not in the shadow-skipped paths of the pipeline).
- It draws any non-armor stack in the HEAD slot: skulls and heads (`SkullBlockEntityRenderer.renderSkull`, dragon/piglin animation from the entity or its living vehicle, profile skin through the vanilla render layer) and every other item or block with `ModelTransformationMode.HEAD`. Head armor is skipped (armor pass). Empty stack: nothing.
- Placement: the head bone matrix (`ModelInstance#getHeadBone`, new accessor over `View.headBone`, fallback to the helmet armor slot group), then the same `Rx(180)` armor uses; `captureMatrices` already bakes `Ry(180)`.
- Iris: `IrisArmorHooks.beginEquippedItem` around the draw so skulls get entity/item ids; same colour consumer substitution and BOBJ oak-button quirk as held items.
- Not done here: spyglass (A7), model blocks and inventory (A5, need equipment data first). `compileClientJava` passes. In-game check: command-equip `/item replace entity @s armor.head with minecraft:zombie_head` (and a player head, a dragon head, a pumpkin, a block) on an entity shown as a model form; the head follows the head bone, with and without a shader pack.

## 11. A5a results (model block equipment data)

- `ModelProperties` now holds the six slots in an `EnumMap<EquipmentSlot, ItemStack>` (`getEquipment` never null, `setEquipment` copies and drops empty stacks), saved under the 2.2 keys `item_main_hand`, `item_off_hand`, `item_head`, `item_chest`, `item_legs`, `item_feet` (only written when not empty, so old saves and items load unchanged), and `update(entity)` copies them into the entity before updating the forms.
- Sync needs no new code: the form/transform packets, the item NBT (`BBSMod` `Properties`) and the undo handler all carry `properties.toData()` whole.
- Nothing in the editor sets them yet (A5b), and the model block / item renderers do not draw head items yet beyond what `ModelFormDrawPipeline` already does with the entity's equipment (A5c checks it). `compileClientJava` passes; in-game: nothing visible changes.

## 12. A5b results (model block editor panel)

- `UIModelBlockPanel` gets an "Equipment" section (two rows of three `UIItemStack`: main hand, off hand, head / chest, legs, feet) in the right sidebar inspector, between the toggles and the transform. Each slot writes `ModelProperties#setEquipment` inside `undoHandler.capture`, so undo/redo and the save to the server follow the existing path; `fillData` loads the stacks when a block is selected.
- Seven strings (`bbs.ui.model_blocks.equipment`, `...armor.head/chest/legs/feet`, `bbs.ui.models.items.main/off`) in all 22 locales, taken from the 2.2 translations. Two locales had no 2.2 source and were written for this change: `az_az` (Baş, Sinə, Şalvar, Ayaqqabı, Avadanlıq; main/off came from 2.2) and `he_il` (all seven), **to be reviewed by a native speaker**. `organize_lang.py` was run; its `--parity` still lists keys from earlier phases (Iris improvements, noshading tooltip) as missing in some locales: not part of this phase.
- No icons on the slots (3.0 lacks the 2.2 hand icons and `UIItemStack` has no options icon). `compileClientJava` passes. In-game check: select a model block, put a trimmed helmet and a skull in the slots, save; reopen the world to confirm it persists; the render in the world is A5c.

## 13. A5c results (model block in the world, inventory, hotbar, hand, ground)

Reading the paths showed that after A1–A5b nothing else had to be rebuilt: both model block targets already feed `ModelProperties#update` into the entity the form is drawn with (`ModelBlockEntity#tick` for the block, `ModelBlockItemRenderer#update` for the item), and `ModelFormDrawPipeline` draws armor, the elytra, held items and the head slot from that entity's equipment. Per target:

| Target | Result |
|---|---|
| Model block in the world | armor, trims, glint, elytra, held items, head item and skull, with Iris ids (world pass) |
| Inventory, hotbar, slots | same geometry through `ITEM_INVENTORY`; no Iris ids (`isRenderingWorld()` is false in the GUI); lighting is the one the host GUI pass set up, inside the existing `RenderStateGuard` |
| Hand (first and third person), ground | same as the block, in the world pass |
| Empty equipment | nothing is drawn |
| Skull whose profile is not loaded | vanilla falls back to the default skin until it resolves |

The one code change: `ModelBlockItemRenderer#get` now copies the equipment to the form entity right after reading the item NBT, so the first frame already wears it (before, it appeared on the next tick). `compileClientJava` passes.

In-game checks (not run): model block with a trimmed enchanted chestplate, an elytra, a dragon head and a held sword, seen in the world, as an item in the hotbar, in the inventory grid, in hand and dropped; with and without Complementary. Known risks to watch: (1) inventory lighting of armor (it uses entity render types, lit by the host GUI setup); (2) under Iris, a model block already carries a block entity id while the armor scope adds the player entity id (as in 2.2); (3) the form editor preview does not show the block's equipment.

## 14. A6 results (interplay, closure, checklist)

Decisions (no code needed):
- **Picking:** armor, held items and the head slot are drawn only when `stencilMap == null`, so they are never part of the picking stencil (same as held items).
- **Shadow pass:** they are **not** skipped. They follow the form: when the form opts out of the shader shadow the whole form (armor included) is skipped, otherwise the armor and the head item cast their shadow like vanilla armor does. Iris ids are not baked in the shadow pass (`IrisEntityArmorContext.isActive`). The dither of the shadow patches applies only to the BBS model shader, so armor (entity shaders) is not dithered.
- **Soft transparency and No shading:** armor, trims, glint, elytra, held items and head items are always **live and opaque**: they ignore the form opacity and the soft and post-composite queues. A transparent form therefore shows opaque armor. Documented limit; making them follow the opacity would need each of those draws to go through `SoftFlatDraw`, and is not planned.
- **Settings and strings:** no new setting; the only strings are the A5b ones.
- **Docs:** the roadmap row for equipment is ✅ and the README index row is updated.

### In-game checklist (A1–A6)

1. Trimmed armor on a model form: trim visible inside and outside, no z-fight; enchanted + trimmed: trim glint follows the trim, base glint on the armor.
2. With Complementary (or another pack): armor and trims get the pack materials; no tint or id leaks on later entities; no "Pose stack not empty" crash; the elytra too.
3. Command-equip head items on a model-form entity: zombie/creeper/dragon/piglin head, player head with a profile, pumpkin, a block, a normal item; each follows the head bone, with and without a pack.
4. Model block editor: Equipment section shows six slots, set a stack in each, undo/redo restores them, they persist after relog and after copying the block as an item.
5. The model block in the world wears everything from 1 to 3; the same block as an item: hotbar, inventory grid, inventory slots, first-person hand, third-person hand and dropped on the ground, with and without a pack.
6. Empty equipment draws nothing and costs no error in the log; a player head whose profile is still loading shows the default skin.
7. Pick a model form in the film editor: armor does not steal the pick.
8. A form at 50 % opacity (soft) wearing armor: the armor stays opaque (documented limit).

## 15. A7 results (spyglass on the head)

- `HeadSlotRenderer#renderSpyglass`, called by `ModelFormDrawPipeline#renderItems` before the hand loop: when the held stack is a spyglass in use (3.0 reads `PlayerAnimationState.USING_ITEM`/`USING_OFFHAND` and `PlayerAnimationAdapter.getUseAction`, not the 2.2 `IEntity` methods that do not exist here) and the entity is not swinging, it is drawn at the eye on the head bone with `ModelTransformationMode.HEAD` instead of in the hand; otherwise the normal held item pass runs. The arm pose comes from the existing `PlayerItemPose`.
- Placement constants and the pitch clamp (-30..90) are in the pure `HeadItemSpace`: pitch correction on X, eye lift, hat scale, arm bias (left/right from `LEFT_HANDED` xor `USING_OFFHAND`), then `Rz(180)`. Iris ids through `beginEquippedItem`.
- Not the 2.2 `ItemUseRenderState` proxy entity: the item entity is the shared `PlayerAnimationEntity`. `compileClientJava` passes. In-game: a player-animated model form using a spyglass (film action or real player) shows it at the eye, follows the look pitch inside the limits, and the hand does not hold a second copy; check both hands and a left-handed actor.

## 16. Update: the "armor stays opaque" limit is lifted

Sections 14 (A6) and the checklist item 8 describe the state **before** the soft armor track: since S3 and S4 of [procedural-poses-and-soft-armor-blueprint.md](procedural-poses-and-soft-armor-blueprint.md), armor, trims, glint, the elytra, held items and head items **follow the form opacity** and sort in the soft queue; only No shading still does not apply to them. Checklist item 8 now reads: a 50 % form wearing armor shows translucent armor, sorted with the limbs.
