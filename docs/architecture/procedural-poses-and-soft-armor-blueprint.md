# Procedural item-use poses and soft (transparent) armor — blueprint

> **Status:** **Blueprint, awaiting sign-off; nothing implemented.** Two tracks: **P** (procedural poses) and **S** (soft armor).
> Related: [armor-heads-iris-port-blueprint.md](armor-heads-iris-port-blueprint.md) (A0–A7, done), [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md) (queues, `SoftFlatDraw`, `RenderStateGuard`), [how-to-soft-transparency.md](how-to-soft-transparency.md).
> Functional spec (2.2, read only): `cubic/animation/ProceduralItemUsePoses.java` (342 lines), called from `ProceduralAnimator` at the cubic model and the BOBJ model update.

## 1. Where the two stand

| Item | 2.2 | 3.0 now |
|---|---|---|
| Arm poses for bow, crossbow (hold and charge), spear/trident, spyglass, horn, brush, eat/drink on **procedural rigs** (cubic and BOBJ) | `ProceduralItemUsePoses` | **missing**; `ProceduralAnimator` only has the riptide tilt |
| Same poses on **vanilla player forms** | vanilla biped `ArmPose` | present (`PlayerItemPose`) |
| Armor, trims, glint, elytra, held items and head items with the form opacity | opaque (live) | opaque (live, A6 documented limit) |

## 2. Track P — procedural item-use poses

**Design.** A pure-Java `rendering`-free class in `cubic.animation` (main source set, no `net.minecraft` other than what the entity API already exposes): `ItemUsePoses` computes the rotations of the left and right arm for a use action from plain values (action kind, hand, pitch, yaw, sneaking, use ticks, charge progress, swing). The two `ProceduralAnimator` call sites (cubic `ModelGroup` arms, BOBJ bones) only write the result into their arm transforms. No copy of the 2.2 monolith; the 2.2 formulas are the spec.

**Inputs in 3.0.** `PlayerAnimationState` (`USING_ITEM`, `USING_OFFHAND`, `LEFT_HANDED`, `useTicks()`, `useAction()`), `PlayerAnimationAdapter.getUseAction`, the equipment stacks. The 2.2 `IEntity` calls that do not exist here (`isUsingItem`, `getActiveHand`) are replaced by these.

| Phase | Content | Reasoning |
|---|---|---|
| **P0** | Read-only: map each 2.2 function (`applyBow`, `applyCrossbowHold/Charge`, `applySpear`, `applySpyglass`, `applyHorn`, `applyBrush`, `applyConsume`) to its 3.0 input; list the arm bones of the cubic and BOBJ paths and how pose layers combine (does a pose keyframe on the arm override this?). Output: a table in this file. | Medium |
| **P1** | `ItemUsePoses` (pure) + the cubic call site: bow, crossbow, spear, spyglass. | Medium |
| **P2** | Horn, brush, consume + the BOBJ call site. Spyglass arm now matches the A7 eye placement. | Medium |
| **P3** | Closure: precedence with pose keyframes and film actions, in-game checklist, docs rows. | Low |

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

Armor, trim, elytra, held items and head items are each a self-contained deferred draw through `SoftFlatDraw.tryDefer` (post-composite variant for No shading), keyed by the eye distance of the **bone that carries them** (head, chest, legs, arms, feet), so an armor piece sorts with the limb under it and a trail copy sorts as a whole. The armor render type must honor alpha: `entityTranslucent`/`armorCutoutNoCull` ignore it, so the soft path uses the translucent entity layer with the same texture; glint is additive, so its color is scaled by the opacity instead of using alpha. The matrix stack is copied at submit time (`SoftFlatDraw.copyOf`), as the other flat draws do.

### 3.4 Phases

| Phase | Content | Reasoning |
|---|---|---|
| **S0** | Read-only plus a small experiment: the cull flag of the trim and armor render layers, the alpha behavior of each armor render layer, whether culling and the reversed-winding wrapper behave the same under Iris and Sodium, which bone key each armor slot sorts by. Output: a table here; go/no-go for option A. | Medium |
| **S1** | Pure domain `rendering.armor`: `SoftArmorPolicy` (when armor follows the form opacity, glint scaling, the sort bone per slot) with a `tools/checks` harness like the soft ones. | Medium |
| **S2** | The reversed-winding `VertexConsumer` wrapper and the soft trim draw (inner back faces, outer front faces) behind the soft check only; verify on a 50 % form with and without a pack. | High |
| **S3** | Armor, elytra and trims through `SoftFlatDraw` with alpha, glint scaled, per-bone sort; live path untouched for opaque forms. | **High** |
| **S4** | Held items and head items/skulls through the same queue; No shading (post-composite) variant; picking and shadow behavior. | High |
| **S5** | Closure: Trail copies from the other branch, checklist, docs, remove the "armor stays opaque" limit from the A6 notes. | Medium |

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
2. Glint on soft armor: scaled by the opacity (recommended) or hidden below a threshold?
