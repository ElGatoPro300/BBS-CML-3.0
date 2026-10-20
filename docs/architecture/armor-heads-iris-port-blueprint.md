# Armor fidelity, Iris armor hooks and head items (skulls) — port blueprint (2.2 → 3.0)

> **Status:** **Blueprint, awaiting sign-off; nothing implemented.** Phases **A0–A7**.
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
| **A0** | **Read-only inventory.** Confirm where each target gets its equipment: world model form, `ModelBlockEntity`, the inventory and hotbar item (`ModelBlockItemRenderer`, `FormRenderType.ITEM_INVENTORY`), hand and ground, the form editor preview (`ui`), and the film actor. Compare `ElytraRenderer` with the 2.2 elytra and the glint code of both armor renderers line by line. Output: a short table in this document with the exact call sites and what each target does when the equipment is empty. No code. | Medium |
| **A1** | **Trim and glint fidelity (no Iris).** `rendering.armor` constants for the two shells; `ArmorRenderer#renderTrim` draws the outer and inner shell with the scale baked in the vertices; the trim glint is a `VertexConsumers.union` of the trim consumer and the glint layer; base armor keeps its own glint at scale 1. | Medium |
| **A2** | **Iris armor hooks.** `utils.iris.IrisArmorHooks` + `IrisEntityArmorContext` (entity id with the player fallback for stub entities, item id, rendered item id, trim id, block entity id for skulls; scope that restores the previous state), the `isActive` gate (Iris on, rendering the world, not the shadow pass), calls in `ArmorRenderer` (per piece, per trim) and `ElytraRenderer`. | **High** |
| **A3** | **Elytra parity.** From A0: wing pivots, fly progress, glint, Iris ids, placement on non-player bodies. | Medium |
| **A4** | **Head slot, items and skulls.** `ModelInstance#getHeadBone`; `rendering.armor.HeadItemSpace` (pure numbers) and its adapter (matrix application and the `ModelTransformationMode.HEAD` mode); `HeadSlotRenderer` for non-armor head items; the skull branch through `SkullBlockEntityRenderer.renderSkull` with the models cached in an instance, the profile layer, and the limb animation progress (the vehicle's when mounted); the BOBJ "zero-size oak button first" workaround; the `Scope` of A2 for the equipped item. | **High** |
| **A5** | **Model blocks, inventory and slots.** Run the head slot and the armor from A1 to A4 in every target of A0: model block in the world; **inventory, hotbar and slots** (GUI scale, normal matrix, lighting of the GUI, no Iris ids since the GUI is not a world pass, `RenderStateGuard` already in `ModelBlockItemRenderer`); hand and ground; the form editor preview. Decide what each does with empty equipment and with a skull profile that is not loaded yet. | **High** |
| **A6** | **Interplay and closure.** Head items and armor with a soft or No shading model (live, opaque, documented); picking and the shadow pass (skip, as items do); settings and strings only if a switch is wanted; the in-game checklist; README and roadmap rows. | Medium |
| **A7 (optional)** | **Spyglass on the head.** Port the two helpers and `renderSpyglassOnHead` with the arm pose. Only if wanted. | High |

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
