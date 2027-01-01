# How to: make a form renderer work with soft transparency, No shading and shadow casting

> Audience: whoever adds or changes a form renderer (or a shader pack patch). Design and history: [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md). Rules: [iris-sodium-alignment-plan.md](iris-sodium-alignment-plan.md) (Iris classes only in `utils.iris` / `mixin.client.iris`; gates through `BBSRendering`).

## 1. The picture

| Piece | Where | What it is for |
|---|---|---|
| Rules (pure Java) | `mchorse.bbs_mod.rendering.soft` | thresholds (`SoftOpacityPolicy`), sort keys and order (`SoftSortKey`, `SoftSortOrder`, `SoftBatch`), faces (`SoftFacePolicy`), No shading rules (`NoshadingPolicy`) |
| Shadow patches (pure Java) | `mchorse.bbs_mod.rendering.shadow` | `PackShadowPatches` registry: one class per shader pack |
| Queues and scheduler | `mchorse.bbs_mod.client.rendering.soft` | `SoftTransparency` (holder, `BBSModClient#getSoftTransparency()`), the soft queue and the post-composite queue, `SoftFlushScheduler`, `SoftEntryRunner`, `SoftDrawGate` |
| Entry points for renderers | same package | `SoftFlatDraw` (any form that is one self-contained draw), `ModelFormSoftDraw` (cubic model forms, with limbs) |
| Shadow state | `client.rendering.shadow.ShadowCasters` + `GlStateManagerMixin` | tells the shadow programs a fragment comes from a form |

Two queues, two reasons:

- **Soft queue:** translucent draws (`0.001 < alpha < 0.999`). They are not drawn in the middle of the entity pass: they are replayed back to front after translucent terrain (Iris), after clouds (Fancy) or into the translucent framebuffer (Fabulous). Opaque forms are never touched.
- **Post-composite queue:** draws that ask for **No shading** (Iris only). They leave the pack pass and are replayed after the pack composed the frame, with the BBS model shader, before the hand.

## 2. Adding a renderer that is one draw (billboard, block, item, ...)

1. Make the draw **self-contained**: build a `Runnable` that reads nothing the caller will change afterwards. Copy the matrix stack (`SoftFlatDraw.copyOf`), copy shared scratch data (quads, colours), capture plain values. The shader, lightmap, overlay, blend and culling are set by the draw itself, as in the live path.
2. Ask the queues, No shading first:

```java
DoubleSupplier distance = () -> SoftFlatDraw.eyeDistanceSq(drawStack);

if (SoftFlatDraw.tryDeferPostComposite(alpha, this.form.noshadingOpacity.get(), context.ui, picking, true, true, distance, noshadingDraw))
{
    return;
}

if (!SoftFlatDraw.tryDefer(alpha, context.ui, picking, true, distance, softDraw))
{
    liveDraw.run();
}
```

3. `noshadingDraw` must use the **BBS model shader** (`BBSPrograms::getModel`, entity-model vertex format). For vanilla render layers set it in the `CustomVertexConsumerProvider` hijack hook, after the layer starts (see `BlockFormRenderer#drawBlock`). Use `SoftDrawMode` to tell the three cases apart.
4. Sort key: the squared eye-space distance of the point that stands for the draw (center of a block, origin of an item, the point of a face the look ray reaches for a flat: `SoftSortKey#faceDistanceSq`). Flats: `depthWrite = false`; zero-thickness flats with No shading: `depthTest = false`.
5. Previews (`context.ui`), picking and the shadow pass are never deferred: pass them to the gate, do not decide yourself.
6. A replay must leave no GL state behind (blend, colour, depth mask, lightmap). `SoftEntryRunner` restores the common ones; vanilla render layers set their own state, so reset it in your hijack hook for queued draws.

### A form that is long as it is seen (a structure)

One entry is sorted by one point. If it also leaves its depth, whatever is behind its front but nearer than that point is drawn after it, fails the depth test and is not seen at all. So a big form uses `SoftFlatDraw.tryDeferSlices` (and `tryDeferSlicesPostComposite`):

- `SoftSlices.ofBox` cuts its box across the view (`SoftSlicing`: 0.75 blocks each, 12 at most). Each slice is an entry sorted by its own middle, and the callback draws only what is in its `SoftRange`, with **no depth**.
- `end` runs once, sorted by the nearest point of the form: the depth, the glint and what goes over all of it.
- `SoftDrawQueue#beginFlush` joins the slices that have nothing among them. The copies of the same form (Trail, Array, Smear Frames) do not count as something among them, so with nothing else there each one is one draw, as before.

Limit: the other forms in one entry (`tryDefer` with `depthWrite`: a repeated block, a mob, an extruded image, a BOBJ model) still leave their depth at their own point. They are seldom thicker than what is behind them is far, but a very big one can hide something see-through that is almost inside of it.

## 3. Model forms

Cubic models go through `ModelFormSoftDraw#submit(Request)`, called by `ModelFormDrawPipeline`. It sorts the limbs into live, soft and No shading, restores the pose of the moment for each queued draw (`ModelPoseSnapshot`: forms share one model instance), and draws the colour effects once around the geometry (`MeshDraw#wrap`). BOBJ and scene models are not queued yet. If you add a model kind, give it a pose snapshot first.

Armor, trims, the glint, the elytra, held items and head items of a soft model form are queued too, by `ArmorRenderer` (per cube, one render layer per draw) and `SoftItemDraw` (one entry per item), with the rules of `SoftArmorPolicy`. Rules for that code: never switch render layers in the middle of a mesh (draw each layer on its own), use the private `Immediate` of `FormUtilsClient#getProvider` and register new fixed layers in its pre-allocated buffers, keep the armor `ModelPart`s private to the renderer, and put the state back with `RenderStateGuard` at replay. No shading does not apply to them (they use vanilla entity programs).

## 4. Settings

| Setting (`iris_improvements`) | Effect |
|---|---|
| `enabled` | master switch of the **soft queue** only (No shading and the shadow dither have their own) |
| `soft_transparency_backfaces` | Iris: soft shells draw back faces first (on) or are culled (off) |
| `noshading_opaque_forms` | No shading also applies at 100 % opacity |
| `shader_shadow_dither` | applies the shadow patches; reloads the pack |
| developer `post_composite_depth` | No shading draws against the pack scene depth (on) or without a depth test (off) |

New user-facing text needs `UIKeys` and the language files (`organize_lang.py`, `--parity`).

## 5. Supporting another shader pack in the shadow pass

1. Find the pack's shadow fragment program, and the stage that has the vertex alpha.
2. Add a `PackShadowPatch` in `PackShadowPatches`: recognise it by anchors, return the source unchanged if an anchor is missing, use `ShadowDitherSource.block(alphaExpr, indent)` and `withUniform`.
3. Add a sample of the program to `tools/checks/ShadowDitherCheck.java` and run `python tools/check_shadow_dither.py` after `compileJava`.

## 6. Checks and manual test

- `python tools/check_soft_opacity.py`, `check_noshading.py`, `check_shadow_dither.py` (after `./gradlew compileJava`).
- The in-game checklist is section 23.2 of the blueprint. Run it with Iris off, Iris on and Sodium on.

## 7. Anti-patterns

- Reading state in a deferred draw that the caller changes after returning (the matrix stack, the form states, shared quads).
- Calling Iris classes from a renderer, or deciding "Iris is on" without `BBSRendering`.
- Drawing a soft form with depth writes in the middle of the entity pass (it hides what is drawn after it).
- Repeating the thresholds (`0.001`, `0.999`) in a renderer instead of asking the policy.
- Putting a label or other text-provider draw in the queues without isolating the provider's state (2.2 broke soft limbs this way).
- Writing GL state with raw `GL11.glEnable` / `glDisable` / `glBlendFunc` in the form pipeline: Minecraft's `GlStateManager` caches that state, so later `RenderSystem` calls are skipped and the rest of the frame (chat, sky, HUD) is drawn wrong. Use `RenderSystem` only; raw GL is fine for reading.
