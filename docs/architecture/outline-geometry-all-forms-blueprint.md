# Outline (Geometry) on the rest of the forms — blueprint

> **Status:** **Plan only (November 2026), revised after the review of the author (item, block and structure added; the framebuffer of 2.2 ported first; video and framebuffer follow their live alpha). Nothing of this is implemented.** One phase per request: implement a phase, stop, wait for the author to test and commit, mark it ✅ here, then the next.
> Related: [outline-geometry-modifier-blueprint.md](outline-geometry-modifier-blueprint.md) (the series OG0 to OG19 and the sections 37 to 52 that built the model-form outline; this plan assumes it and does not repeat it), [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md), [bobj-soft-transparency-blueprint.md](bobj-soft-transparency-blueprint.md), [color-modifiers-blueprint.md](color-modifiers-blueprint.md).

## 1. Problem

In the first series the Geometry outline was built **on the cubic model form** and everything that came after (gradient, bloom, halo, translucency, clipping...) was developed there. Other forms got the early version or nothing:

| Form | Today | Source |
|---|---|---|
| Model form (cubes) | **Complete**: every feature below | sections 13 to 52 |
| Mob form | Form scope only; one color that changes with the clock (no gradient), no Faces sides, no filters, no texture, no halo, always luminous; a mob drawn later (translucent, no shading, soft queues) is not outlined; UI previews not outlined | section 21, 22 (limits) |
| BOBJ / emoticon | Normal-extrusion hull, Limb scope, Solid / Rainbow / gradient in model space, texture by UV, glint, paints, glow; Faces = one side; no textures per bone; hull built on the CPU | sections 35, 39 |
| Billboard, image, video, framebuffer, label | Carry the modifier and **draw nothing** (the Visual outline covers them) | section 34 |
| Extruded (image form) | Same: nothing | section 34 |
| Item, block, structure | Same: nothing. **Now in this plan** (Part E): vanilla baked quads, no cubes | section 34 |

Goal: bring the **flat forms**, then **item, block and structure**, a Geometry outline (including the relief seen from the side that a flat cube already has in a model form), and bring **mob forms and BOBJ** to the level the model form reached.

## 2. What the model form has that must be ported (checklist)

Taken from the commits of the last days (`git log`, from `d2a75f4a` OG11 to `4ca9a391`). Each row says where it lives, so a phase can name the piece it reuses.

| Feature | Commits | Where it lives | Mob | BOBJ | Flat |
|---|---|---|---|---|---|
| Solid color, layers, nesting in stack order | OG3/OG6 | `OutlineGeometryRenderer.Layers`, `OutlineGeometryPaint` | partial (Form scope) | yes | to do |
| Rainbow with the gradient system (stops, transform, cycles, range) | `3cbedb58`, `2b8500d7`, `bb2c1fe3`, `2b23bbac`, `6acdabca` | `OutlineGradient`, `OutlineGradientPaint`, `OutlineGradientTexture` (512x1 texture) | **no** (no model space) | yes | to do |
| Gradient under packs: exact texture and vertex-color fallback | `13ac1877`, `a90d0982`, section 51 | `ModelVAO` positions + vertex colors | no | partial | to do |
| Blended texture modes (Multiply, Add, Screen, Mix) and two-pass blending | `fb9d07e2`, `0452305b` | `OutlineGeometryRenderer.drawBlended/drawMultiplied` | no | yes (no pack) | to do |
| Clipping of the shell to opaque texels, rotated UV (quarter turn), rect limit setting | `a5d61dd0`, `7803a018`, `b3e6fbba` | `OutlineShellClip`, `OutlineFaceSelection` | no | no | the main one |
| Filters: minimum block, omit inner faces | OG5, `be3fc263` | `OutlineShellFilters`, `OutlineFaceSelection` | no | n/a | n/a |
| Luminous / lit, pack route (vanilla program, white texture, vertex colors) | OG7c, `ff316dd8` | `OutlineGeometryRenderer`, `OutlineGlState` | luminous only | yes | to do |
| Pack emission boost (`bbsEmission`) | `f1f3196d` | `PackEmission`, `PackEmissionAdapter` | no | no | no |
| Glow and halo of the outline (color glow path, tint, radius, fade) | OG8, `268fb501`, `afab01bf`, `b4adca5a`, `e572cde0` | `OutlineGeometryRenderer.glow`, `GlowView`, `GlowCompositePass` | no halo | yes | to do |
| Hidden faces: omit faces behind the body, `drawDepth`, `shellFirst`, silhouette mask | OG14, `93188b79`, `d69d10be`, `3e5abb4e`, `f7d82073` | `OutlineBodyMask`, `PackBodyMask`, `ModelFormDrawPipeline` | no | partial | to do |
| Translucent forms: soft queue replay, shell color, bloom kept, overlay layers | `4328fd8f`, `d69d10be`, section 52 | `SoftReplay`, `ModelFormSoftDraw`, `ModelFormDrawPipeline.withCulling` | **no** | yes (own queue) | to do |
| Effects over the shell: glint, paints, glows, color effects | OG7d2 to OG7d4, `a43342aa` | `GlintModelPass`, `ModelSurfaceColorPass` | luminous paint only | yes | to do |
| Color-glow depth fix for soft forms (glow once, after the depth stamp) and the 100 / 99 / 90 % transition | `4ca9a391`, `e572cde0` | `SoftTransparencyBrightness`, `ModelFormSoftDraw`, `SoftOpacityPolicy` | no | no | no (**planned, D-OF13**) |
| Keyed parameters, variables, panel, descriptor | OG1/OG2 | modifier type and client descriptor | shared | shared | shared |

Everything in the "Faces" column of the table of colors (six sides) is **out of scope** for flat forms: a plane has two sides (front and back) at most.

## 3. Decisions (proposed, to confirm with the author)

| # | Proposal |
|---|---|
| D-OF1 | **Flat forms get a flat shell** (confirmed by the author: the outline is expanded by the width, in pixels, along the axis with no scale, as in a model form): the plane is built as a degenerate cube (`size = (w, h, 0)`) and goes through the **same builder and the same pipeline** as a cube (`OutlineShellBuilder.emit`), so the outline has a lateral rim and the thickness `2·inflate` seen from the side, exactly as a flat cube in a model form (tested by the author: the shell has a minimum height in the flat axis). No dilated-alpha fragment shader (section 34 recommended it; it is superseded by this). |
| D-OF2 | **One shell per form, not per group**: a flat form has one quad. A `FlatShell` (domain: size, inflate; adapter: VAO) is cached by size and inflate. |
| D-OF3 | **The outline follows the transparency of every flat form, static or live** (revised: the first draft said video and framebuffer would not clip, which would make their outline always the rectangle). Because the pixels of a video or a framebuffer change every frame, a CPU clip (`OutlineShellClip` rects) cannot follow them without reading the pixels back. Proposal: **a dilated-alpha test in the fragment shader of the shell**, over the live texture: the shell quad is grown by the width, and a fragment is kept when the alpha around it, within the width, is opaque and the base form does not cover it (the body stays in front by depth). It needs no read-back, works the same for an image, a sprite, a video and a framebuffer, and gives a constant-width outline (the CPU clip only scales the silhouette about the center of the face, as it does on a cube). Cost: a fixed-tap disc sample (16 to 24 taps, like `glow_blur.glsl`), so the width is limited to what the taps cover, and a sprite sheet needs the frame bounds. **It is a spike (OF3) before it becomes the decision**; `OutlineShellClip` stays as the fallback for static images. |
| D-OF4 | **The base form always stays in front** (depth as in the model form: shell first, then body, `drawDepth` after). |
| D-OF5 | **Billboard modes**: the shell takes the same matrix as the body (including camera facing). A billboard that always faces the camera never shows its relief; that is expected, not a bug. |
| D-OF6 | **Mob and BOBJ are ported feature by feature from section 2**, each in its own phase, never by copying the model-form pipeline: the pieces shared by cubic, mob and BOBJ stay in `OutlineGeometryPaint`/`OutlineGlState`; new code goes into small orchestrators (AGENTS.md: domain/adapter, ~600 LOC per class). |
| D-OF7 | **Gradient in a mob** (confirmed by the author) uses the **bounds of all the collected cuboids**, like the model form: the scope already gets every cuboid and its matrix; the gradient row is measured in the space of the mob form, not per cuboid. If the bounds are unusable, the mob keeps the one-color Rainbow. |
| D-OF8 | **Extruded form** (confirmed by the author): a pixel mesh with hard normals; the cubic shell and the normal hull both fail (section 34). It gets **the silhouette of the image, not each pixel step**: the box of the extrusion bounds (the thickness of the extrusion is the third axis), with the transparency test of D-OF3. Last flat phase, only after the billboard works. |
| D-OF9 | **Out of scope**: particle, vanilla particle, trail and anchor forms. They keep the Visual outline. |
| D-OF11 | **Item, block and structure (added by the author)**: the game draws them through `CustomVertexConsumerProvider`, so every quad goes through one consumer that the mod already owns. Proposal: **record the triangles that consumer receives** and build the same **normal-extrusion hull as BOBJ** (`OutlineBobjHull`: vertices welded by position, normals averaged, pushed out by the width, front faces culled), cached by what was drawn (block state; item stack and model; structure and its version). A generated item (a flat sprite with a thickness) is a thin slab: its hull is the flat-shell case of D-OF1, not a normal hull. **Block entities (chests, signs, beds, banners, shulker boxes, skulls, bells...) are included** (revised after the review of the author; the first draft left them out): most are drawn from `ModelPart` cuboids, which the mixin on `ModelPart.Cuboid` that already feeds the mob outline (`OutlineMobShells.collect`) sees as well, so they get the exact cuboid shell of a mob, not a hull; the ones that draw baked quads or a custom model (a piston arm, a beacon beam, the end portal) fall back to the recorded hull. A structure is one static mesh of hundreds of blocks: it is hulled once, from its outer faces only, and capped by a size limit with a notice. |
| D-OF13 | **The opacity transition travels with the outline** (added after the author asked). The fix that made 100 / 99 / 90 % look right with a color glow on the model form has two parts: the policy of thresholds (`SoftOpacityPolicy`, shared and already used by every form that enters the soft queue) and the **glow drawn once after the depth stamp** for forms the queue draws in pieces (`4ca9a391`), which lives in the model route. The first is inherited by any form that uses the soft queue; the second has to be **re-hooked per route**: a mob (by cuboid), a BOBJ (`BobjSoftDraw`) and the flat forms if their renderer pieces its draw. It is done inside the translucent phase of each family (OF10, OM5, OB3, IB5), not left to chance, and each of those phases ends with the sweep 100 / 99 / 90 / 50 % with the outline, with a color glow and with both. A form whose renderer does not take color modifiers has nothing to port and the phase says so. |
| D-OF14 | **The base form's own transparency is audited too, with no modifier at all** (added after the author asked: D-OF13 only covered the forms that get the outline). The question is the same one the model form had: does a form go from 100 % to 99 % and 90 % without a jump in what the shader pack makes of it (bloom, lighting, depth, back faces)? Which forms use the soft queue today is **not known**: the model form, BOBJ and the mob do; the flat forms, the item, block and structure forms may draw translucent straight into the world. The audit (OT0) says it per form; the fixes (OT1) are as many small phases as it finds, each in the renderer of the form. The limit already accepted on the model form stays: a small displacement of the pack's bloom between 99 and 100 % comes from the pack lighting the translucent stage apart and is not fixable from the mod. |
| D-OF15 | **Shared code first** (asked by the author). Before a second form copies a piece, the piece is extracted to a helper that the first one also uses, in the phase that needs it second. Candidates already known: the flat shell and its VAO cache (all flat forms), the transparency test of the shell (billboard, image, video, framebuffer, label, extruded), the recorder of triangles and the welded normal hull (BOBJ, item, block, structure; extracted from `OutlineBobjHull`), the cuboid scope (mob, block entities; extracted from `OutlineMobShells`), the per-route hook of the glow after the depth stamp, and the offscreen state save/restore of the framebuffer (viewport, scissor, cull, blend, lights). A phase that adds a second copy of something says in its notes why it could not be shared. |
| D-OF16 | **Label: one shell per glyph part** (the author's note). A letter of the font is made of several parts (strokes, serifs, counters), so the outline of a label is **built from the glyph quads** the label draws, not from the rectangle of the text: each glyph quad (or each part of it) gets its flat shell with the transparency test of D-OF3 over its own texels of the atlas. The bleed into the next glyph that section 34 feared is avoided by clamping the test to the UV rectangle of the glyph. The rectangle of the whole text stays only as the fallback. OF5 is therefore **High**, not Medium, and starts with a read of how the label lays out its glyphs. |
| D-OF17 | **Paint parity with the model form, with and without shaders** (added after the author asked). Every form that gets the outline must reach what the model form has today for the **gradient, the Rainbow and the paint modes (Replace, Multiply, Texture, Add, Screen, Mix)**: without a pack the own program with the exact gradient texture and the GL blend functions of the two-pass modes; with a pack the vanilla program of the pack, the white or silhouette texture, the exact gradient as a 512x1 texture when the program allows it and the **vertex colors** otherwise (`ModelVAO.useVertexColors`, section 51), and the same known reductions the model form has under a pack (the blended modes fall back to Multiply where the pack program cannot blend). The shared code is `OutlineGeometryPaint`, `OutlineGradient*` and the blending of `OutlineGeometryRenderer` (`drawBlended`, `drawMultiplied`): a form never reimplements them, it only supplies a shell VAO that can take positions and vertex colors (D-OF15). |
| D-OF12 | **The framebuffer of 2.2 is ported first** (added by the author). The 2.2 form has options the current one lacks (`viewExtentX/Y`, `billboard`, `cameraContent`, the look-at impostor, the FBO content lit apart); the 2.2 renderer is 1059 lines against 549, so it is a **clean reimplementation** (2.2 is a spec, not a copy; no file is pasted) in small orchestrators, and the outline of the framebuffer waits for it. Whether the 2.2 framebuffer works well with shaders is **not verified**: it must be tested on the 2.2 and on the port before the outline depends on it. |
| D-OF10 | Strings only in `en_us` and `es_es` (the other languages fall back), as agreed; the panel notice for unsupported forms (`syncFormNotice`) is updated phase by phase. |

## 4. Phases

Each phase ends compiling, with the checks that exist (`check_outline_shell.py`, `check_outline_geometry.py`, `check_modifier_type_contract.py`) green and a new line in the verification list (section 5). Nothing is committed by the assistant.

**Reasoning levels** (as in the other blueprints): **low / medium / high / very high**. They measure how much has to be invented and the risk of breaking something, not lines of code. *Low* and *medium* lean on existing code (the read-only studies, the data and panel of a form, the reuse of a pass that already works). *High* is new design on a known route (the flat shell, the first hook of a family, the framebuffer renderer). *Very high* is where a mistake costs the most or the answer is not known yet: the transparency spike (OF3), the soft and translucent routes of the flat forms and of the mobs (OF10, OM5) and the block entities (IB4).

Phases marked with ✅ here are done and tested by the author; nothing is marked yet.

**Part A — Flat forms (new ground)**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **OF0** | **Medium** | **Read-only study of the flat renderers.** For billboard, image/video/framebuffer, label and extruded: the matrix, the size of the quad (pixels per unit, texture size, text bounds, video size changing), the soft/translucent route and the pack program each one draws with. Output: a table in this file with the exact hook per renderer and the answer to "does the soft queue replay it". No code. | A table per renderer in this file (hook, size of the quad, soft route, pack program); no code changes. |
| **OF1** | **High** | **The flat shell (domain + adapter).** Separate `OutlineShellBuilder.emit` from `ModelCube` so a rectangle can be emitted (the synthetic cube of D-OF1); `FlatShell` cache by size and inflate; the check `check_outline_shell.py` learns the flat case (thickness `2·inflate`, inward normals, four rim faces). No form uses it yet. | Compile; `check_outline_shell.py` covers the flat case (thickness `2·inflate`, inward normals, four rim faces). |
| **OF2** | **High** | **Billboard form (solid color).** Hook in `BillboardFormRenderer`: the layers of the Form scope, Solid color, luminous, nesting, opacity, picking/shadow inert, depth in front of the body. Panel notice updated. First point where the author tests: front, 45°, edge-on, with a sprite and with an opaque image. | In game: a billboard shows the outline from the front, at 45°, edge-on; the base stays in front; picking and shadow draw nothing. |
| **OF3** | **Very high** | **Spike: the transparency of the outline (D-OF3).** First the dilated-alpha test in the shell shader over the texture of the billboard (the program, the taps, the width in texels, the sprite-sheet frame bounds), compared with `OutlineShellClip` on the same sprite; the author picks one. The fallback `OutlineShellClip` (static images; the rects limit setting) is kept for the pack route if the shader cannot be patched there. | A side-by-side of both methods on one sprite, with and without a pack; the author picks one; the decision is written in D-OF3. |
| **OF4** | **Medium** | **Image form and Video.** Same hook in each renderer; the transparency test of OF3 on the live texture of the video; the shell follows a size that changes (rebuilt when the size changes, not every frame). | In game: an image and a video (changing size) keep a constant-width outline of their transparency. |
| **OF4b** | **Medium** | **Framebuffer (after FB3).** The same hook in the ported framebuffer renderer, with the transparency of its live texture and the `billboard`/`viewExtent` options of the port. | In game: the ported framebuffer shows the outline of its live texture, with `billboard` and view extents. |
| **OF5** | **High** | **Label (text), per glyph (D-OF16).** The outline is built from the glyph quads the label draws: each glyph (or each part of it) gets a flat shell with the transparency test of OF3 clamped to the UV rectangle of the glyph; shadow and background decided in OF0; the rectangle of the whole text only as the fallback. | In game: every letter of a label has its own outline, with no bleed between neighbours, at several font sizes and for multi-line text. |
| **OF6** | **High** | **Extruded form (D-OF8).** The box of the extrusion bounds clipped to the opaque texels; the limit stays documented if the author finds the look wrong. | In game: an extruded image shows the outline of its silhouette with the thickness of the extrusion. |
| **OF7** | **Medium** | **Flat forms: gradient and Rainbow (D-OF17).** The gradient system on the flat shell (the quad is the whole form, so the range and the transform grid are measured over its bounds); the Rainbow through the same system; **without a pack** the exact gradient texture, **with a pack** the exact texture or the vertex-color fallback, as cubic. The flat shell VAO takes positions and vertex colors. | In game: Rainbow and gradient colors run along a flat form **with and without shaders**, with the range, the scale and the transform changing. |
| **OF8** | **Medium** | **Flat forms: paint modes and texture (D-OF17).** **All six modes** (Replace, Multiply, Texture, Add, Screen, Mix) and the two-pass blending reuse the model-form code, with the gradient or the Rainbow as the color; the sprite's own texture is the texture of the outline; with a pack the same reductions the model form has. | In game: each of the six modes on a sprite, with a solid color, a gradient and the Rainbow, **with and without a pack**. |
| **OF9** | **High** | **Flat forms: glow, halo and bloom of the pack.** The glow as the color glow (same path as the model form), the halo with the fade, `PackEmission` when the pack program supports it; the hidden-face rules (silhouette mask) for a translucent sprite. | In game: the glow, the halo and the bloom of the pack follow the outline; no hidden face glows. |
| **OF10** | **Very high** | **Flat forms: translucent and soft queue.** Replay of the shell in the soft queue and the post-composite queue for the forms that are queued (D-OF4 respected), with the overlay and the shell color rules of section 52. **Also the opacity transition of the form itself** (D-OF13): the thresholds 0.999 (live path to soft queue) and 0.9 (one entry that writes depth to pieces) of `SoftOpacityPolicy`, and, for a flat form that has a **color glow** modifier, the glow drawn once after the depth stamp (commit `4ca9a391`), if the renderer pieces its draw at all. | In game: a flat form at 100 / 99 / 90 / 50 % with and without shaders, **with the outline alone, with a color glow alone and with both**; no jump, no back-face glow. |

**Part B — Mob forms to the level of the model form**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **OM0** | **Medium** | **Read-only study of the mob route.** What the scope collects (`OutlineMobShells`), how the deferred draws are replayed, the bounds available for a gradient, how `extra` inflate and ModelPart children are seen. Output: findings table here. | A findings table in this file; no code changes. |
| **OM1** | **High** | **Mob: gradient in the space of the form (D-OF7, D-OF17).** The collected cuboids give bounds; the gradient texture and the Rainbow with the gradient system, **without and with a pack** (the vertex colors on the collected shells when the program only reads them); fallback to one color. | In game: a mob shows a gradient and a Rainbow measured over all its cuboids, **with and without shaders**; falls back to one color if the bounds fail. |
| **OM2** | **Medium** | **Mob: texture and the paint modes (D-OF17).** The UV of the vanilla cuboid for the shell (opposite face rule); clip to the opaque texels of the mob texture; **all six modes** (Replace, Multiply, Texture, Add, Screen, Mix) and the two-pass blending over the collected shells. | In game: a textured mob outline, clipped to the opaque texels, in each of the six modes with a solid color, a gradient and the Rainbow, **with and without a pack**. |
| **OM3** | **Medium** | **Mob: filters and the sides.** Minimum block and omit inner faces over the collected cuboids; the sides (Faces) with the vanilla axis convention, documented. | In game: minimum block and omit inner faces on a mob; the Faces sides documented. |
| **OM4** | **High** | **Mob: lit route, pack emission and glow/halo.** The pack route (vanilla program, white texture), `PackEmission`, the halo capture with the outline's own program. | In game: a mob outline with a pack (lit route, emission) and its halo. |
| **OM5** | **Very high** | **Mob: translucent and queued draws.** The shell of a mob drawn later (translucent, no shading, soft queues), with the hidden-face rules; UI previews (`renderInUI`) if cheap. **Also the opacity transition** (D-OF13): the mob already has its own queue that sorts by cuboid (`MobFormRenderer`, `MobQuadSorter`), so the glow fix of `4ca9a391` is **ported to that queue, not copied** (the model form pieces by limb; the mob by cuboid). | In game: a translucent mob and a queued mob keep their outline, with the hidden-face rules; **a sweep 100 / 99 / 90 / 50 % with the outline, with a color glow and with both**, with and without shaders. |
| **OM6** | **High** | **Mob: Limb scope.** Only if the mob route can name a limb (`route`); otherwise documented as a limit. | In game: a Limb-scope outline on a mob, or the limit documented. |

**Part C — BOBJ / emoticons: the missing pieces**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **OB0** | **Medium** | **Read-only study.** Hull gaps on thin meshes, the hull cost, the translucent route (`BobjSoftDraw`), the bone textures. | A findings table in this file; no code changes. |
| **OB1** | **Medium** | **BOBJ: clipping and textures per bone.** Clip of the hull to opaque texels where it applies; the textures per bone. | In game: a BOBJ outline clipped to opaque texels and textured per bone. |
| **OB2** | **Medium** | **BOBJ: glow/halo/bloom and hidden faces under packs.** Check the halo and the silhouette mask with the BOBJ hull; `PackEmission`. | In game: a BOBJ halo and silhouette mask under a pack. |
| **OB2b** | **Medium** | **BOBJ: paint parity under packs (D-OF17).** The hull already has the gradient and the Rainbow in model space and the textured modes without a pack; this brings the **vertex colors on the hull** (positions and colors in its VAO, as the cubic shell has them), the exact gradient texture with a pack, and the six paint modes with the same reductions as the model form. The Faces sides stay as they are (one side per mesh). | In game: a BOBJ with a solid color, a gradient and the Rainbow, in each of the six modes, **with and without a pack**. |
| **OB3** | **High** | **BOBJ: translucent and soft queue.** The hull follows the soft replay of `BobjSoftDraw`, with the rules of section 52. **Also the opacity transition** (D-OF13): `BobjSoftDraw` has its own pieces and its own stamp, so the glow after the depth stamp (`4ca9a391`) is ported to it. | In game: a translucent BOBJ keeps the outline and the bloom; **a sweep 100 / 99 / 90 / 50 % with the outline, with a color glow and with both**. |
| **OB4** | **High** | **BOBJ: hull on the GPU (only if OB0 shows the cost).** | In game: the hull keeps its look and the cost drops (only if OB0 shows the need). |

**Part G — The transparency of the base forms (D-OF14), after F and before A**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **OT0** | **Medium** | **Read-only audit.** For billboard, image, video, framebuffer, label, extruded, item, block, structure, mob and BOBJ, with no modifier: does it enter the soft queue (`SoftDrawGate`, `SoftOpacityPolicy`) or draw translucent straight; what depth it writes at 100 / 99 / 90 %; whether the back faces show; what the pack program does with its alpha. Includes a sweep in game by the author of each form without modifiers, with and without shaders, noting the jumps. Output: a table in this file with one verdict per form (fine / small limit / needs a fix). | A table in this file; no code changes. |
| **OT1.x** | **High** (per form) | **One phase per form the audit marks as needing a fix**, named when the audit is done (OT1a, OT1b...). Each brings that form to the thresholds of `SoftOpacityPolicy` (queue entry, depth write, back faces) and keeps what already works. | In game: the form alone at 100 / 99 / 90 / 50 %, with and without shaders, no jump beyond the accepted pack-bloom limit. |

**Part F — The framebuffer of 2.2 (before OF4b)**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **FB0** ✅ | **Medium** | **Read-only comparison.** `FramebufferForm` and `FramebufferFormRenderer` of 2.2 (local copy `BBS-CML-EDITION`) against 3.0: fields, look-at, isolated FBO body parts, lighting, UI preview, `collectMatrices`; what 3.0 changed around it (soft transparency, packs, the film shell) that could clash. Includes testing the 2.2 framebuffer under a shader pack. Output: a table here. | Done as section 8 of this file; the in-game comparison under a shader pack is left to the author (8.5). |
| **FB1** ✅ | **Low** | **Data and panel.** `viewExtentX/Y`, `billboard`, `cameraContent` (and the legacy `look_at` migration), the editor options and strings (en_us and es_es). | Compile; the form saves and loads the new fields; an old `look_at` scene loads as billboard + camera content; strings in en_us/es_es. |
| **FB1b** ✅ | **Medium** | **Animatable tracks of the framebuffer (asked by the author).** The pair tracks of 2.2 (`resolution`: width and height; `view_extent`: X and Y) as keyframe tracks of a film. Done the 3.0 way, not with the synthetic keys of 2.2: two compound values (`ValueFramebufferResolution`, `ValueFramebufferViewExtent`) that read and write the separate values, are not saved, and are visible, so the generic track machinery of `FormProperties` makes the channels; the factories (`framebuffer_resolution`, `framebuffer_view_extent`), the settings classes and the two keyframe editors are ported from 2.2. | Compile; in game: the two tracks can be added to a replay of a framebuffer form, edited (with the aspect lock) and played back; an old 2.2 film keeps its tracks. |
| **FB2a** ✅ | **Medium** | **Renderer: view extents.** The ortho and the capped FBO from `viewExtentX/Y`, the world quad that grows with them, `collectMatrices` scale (section 8.2). The color effects, glint, soft bias and outline target of 3.0 are kept. | In game: the view extents change the visible area, not the size or the sharpness of the content. |
| **FB2b** ✅ | **High** (**Very high** if 2.2 fails under the pack, 8.5) | **Renderer: lighting routes.** The vanilla / Iris / no-shading routes, the body-part mode and the host entity; the missing `BBSRendering` helpers and the offscreen state save/restore as one shared helper (D-OF15). | In game: no black texels, no double shading, with and without the pack, as root form and as body part. |
| **FB2c** | **High** | **Renderer: look-at.** `billboard`, `cameraContent`, the preview camera in the pickable viewport and the gizmo matrices, as a pure-maths `FramebufferLookAt` plus a thin adapter. | In game: the quad faces the camera and the content shows different sides when orbiting, in the editor and in a film. |
| **FB3** | **Low** | **Verification phase.** Under shaders and without, in the editor and in a film; nothing else starts until the author is happy with it. | The author signs it off before OF4b starts. |

**Part E — Item, block and structure (D-OF11)**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **IB0** | **Medium** | **Read-only study.** What `CustomVertexConsumerProvider` receives for a block, an item (generated flat item, 3D model item, special items) and a structure; where a recording consumer can sit without changing the drawn result; the cache keys; the cost of a hull for a structure. | A findings table in this file (which block entities draw cuboids, which draw quads); no code changes. |
| **IB1** | **High** | **The recorded hull (domain + adapter).** A recorder of triangles and a builder that reuses the welding and the normal averaging of `OutlineBobjHull` (extracted, not copied); a check for the hull of a cube, of a slab and of a closed mesh. | Compile; a check for the hull of a cube, of a slab and of a closed mesh. |
| **IB2** | **Medium** | **Block form.** The block state hull, cached; Solid, luminous, nesting, opacity; picking and shadow inert. | In game: a block form shows its outline; picking and shadow draw nothing. |
| **IB3** | **Medium** | **Item form.** Generated items through the flat shell (D-OF1), 3D items through the hull. | In game: a flat item and a 3D item show a continuous outline. |
| **IB4** | **Very high** | **Block entities (block and structure).** A scope around the block-entity draw (`renderBlockAsEntity` in the block form, `renderBlockEntities` in the structure form) opens the same collection as the mob scope for the cuboids, with the matrix each one is drawn with; the recorded hull of IB1 catches the rest. A study first (IB0) of which block entities draw cuboids and which do not, and of the animated ones (a chest lid opening), whose shell follows the pose of every frame, as a mob does, instead of being cached. | In game: a chest, a sign and a bed outlined by their cuboids (with the lid animated); one of the quad-based ones through the hull. |
| **IB4b** | **High** | **Structure form.** One hull of the outer faces, built once per structure, with a size limit and a notice; its block entities through IB4, with a **configurable maximum number of block entities** (a setting in the modifier settings, like the rect limit of the clip): past it the extra ones are drawn without outline and the panel says so. | In game: a structure outlined once; the size limit and the limit of block entities (a setting) are respected, with a notice. |
| **IB5** | **High** | **Gradient, Rainbow, the six paint modes, glow/halo and bloom, translucent.** The same list as OF7 to OF10 (including the paint parity of D-OF17, **with and without shaders**), on these forms, **including the opacity transition and the color glow** (D-OF13). | In game: the list of OF7 to OF10 on these forms, with the 100 / 99 / 90 sweep with the outline, the color glow and both. |

**Part D — Closure**

| Phase | Reasoning | Content | Check |
|-------|-----------|---------|-------|
| **OF11** | **Low** | **Closure.** The panel notices per form (all forms but the particle, trail and anchor ones), the README row, the tips of the modifier (what each form supports), the localization check (`organize_lang.py --check`), the how-to rule if needed, a section 36-style summary of limits. | `organize_lang.py --check` clean, the README row, the notices per form, the how-to rule. |

Order, chosen for risk and for what each part lets the next one reuse: **F** (the framebuffer port; independent and the outline of the framebuffer waits for it), then **G** (OT0, the audit of the base transparency, read-only; its fixes OT1.x may run alongside A), then **A** (OF0, OF1 and OF2 first so the shared flat shell exists, then OF3 as the spike, then the rest of the flat forms, then OF7 to OF10), then **C** (BOBJ; it already has a hull and its pieces are the ones **E** extracts), then **E** (item, block, structure, block entities; it needs the hull extracted in IB1 and the flat shell of OF1), then **B** (the mobs, the most intricate renderer, last among the families so every shared helper is already proved), then **D** (closure). Parts B, C and E do not depend on A, except that E reuses the flat shell for generated items (OF1) and the hull extracted from BOBJ (IB1); they can be reordered if the author prefers.

## 5. Verification (every phase adds its own)

In game, with and without shaders, always: (1) the form from the front, at 45° and from the side; (2) the base form in front of the shell; (3) opacity 100 %, 99 %, 90 %, 50 %; (4) the gradient range and the color-glow radius; (5) nested layers; (6) picking and the shadow pass draw nothing. For flat forms also: a transparent sprite, an opaque image, a video changing size, the text of a label. For mobs: a translucent mob and the glow of a color modifier together with the outline.

## 6. Risks and open points

- **Hooks per renderer.** Each flat renderer has its own matrix, soft route and pack program (OF0 exists to measure this before promising more than the code allows).
- **Video and framebuffer sizes** can change at runtime and the shell must follow without rebuilding per frame.
- **Label bounds** (shadow, background, multi-line) are a decision of OF0.
- **Extruded** has the least certain look (D-OF8).
- **Mobs** are the most intricate renderer of the project (section 21); each Part B phase is the risk, not the flat forms.
- **Soft queue and pack** rules were hard won (sections 41 to 52): a new form entering the queue repeats the problems of the model form (back faces, mask threshold, culling) unless it reuses `withCulling`, the body mask and the `shellFirst` order instead of reimplementing them.
- **GLSL not validated offline**: any new shader change is read by the game when it loads.
- **Nothing of the original series, nor of this one, is verified in game by the assistant.**

## 7. Is it viable? (assessment after the review of the author)

**Yes, in parts, with different risk.** About 40 phases in all; the work is large but each one is small and checkable, and the shared pieces (the paint, the gradient, the blend modes, the GL state, the glow and the halo) already live outside the model-form pipeline, so they are reused and not rewritten.

| Part | Viability | Why |
|---|---|---|
| F — Framebuffer port | **High** | The 2.2 code exists to read; the risk is the clash with what 3.0 changed since (soft transparency, packs) and the unverified claim that it works well with shaders (FB0 tests it). |
| A — Flat forms (billboard, image, video, label, extruded) | **High for the shell, medium for the rest** | The flat shell is the flat-cube case the author already tested. The unknowns: the transparency test (spike OF3), and that each renderer has its own soft and pack route, which OF0 measures. |
| B — Mobs to the model-form level | **Medium** | The most intricate renderer of the project; each phase touches it. The gradient in the bounds of the cuboids (D-OF7) and the texture are the safest; the queued draws (OM5) the riskiest. |
| C — BOBJ missing pieces | **Medium-high** | The hull and the pipeline already exist; what is missing is polish. |
| E — Item, block, structure | **Medium for block and item, low-medium for structure** | A recording consumer is simple; the hull of a closed block is fine; generated items are thin slabs (the flat case); a structure is one huge static mesh (cost, size limit). Block entities: **medium**, because most draw `ModelPart` cuboids that the mob hook already collects, and the rest use the recorded hull. |

**Porting the earlier fixes of the model form.** What can be shared is shared (colors, gradient, blend, glow and halo, `PackEmission`, the GL state). What **cannot** be inherited is the **draw order and the hidden-face rules** (shell first, `drawDepth`, the silhouette mask, `withCulling`, the soft replay, the glow after the depth stamp): they live in `ModelFormDrawPipeline` and `ModelFormSoftDraw` and are tied to the model route. Each new form needs its own hook that applies them; that is why the plan has a translucent phase per family (OF10, OM5, OB3, IB5) instead of assuming it comes free, and why a new form must reuse `withCulling`, the body mask and the `shellFirst` order and not reimplement them.

**What would make it not viable**: a flat renderer whose soft route cannot take a second draw (OF0 answers it per renderer before any code), the transparency spike failing under shader packs (then the fallback is the CPU clip for static images and the full rectangle for video and framebuffer, to be accepted by the author), and the hull of a structure being too heavy (then a size limit).

**What stays unverified**: all of the above is a plan; no phase, including the ones of the first series, was tested in game by the assistant.

## 8. FB0 findings: the framebuffer of 2.2 against 3.0 (November 2026, read-only)

Read from the local copy `BBS-CML-EDITION` and from this repository. **Nothing was run**: whether the 2.2 framebuffer "works well with shaders" is still a claim of the author that FB0 could not test from the code; it is the first thing to try in game (see 8.5).

### 8.1 The form (`FramebufferForm`)

| Field | 2.2 | 3.0 | Port |
|---|---|---|---|
| `width`, `height`, `scale` | yes | yes | nothing |
| `viewExtentX`, `viewExtentY` (min 0.01, canvas multiplier; the FBO grows with it, capped at 4096 per edge) | yes | **no** | add (FB1) |
| `billboard` (the display quad faces the camera, yaw and pitch) | yes | **no** | add (FB1) |
| `cameraContent` (the FBO content is re-oriented as a look-at impostor) | yes | **no** | add (FB1) |
| Migration of the old `look_at` toggle (it set both new ones) | yes (`fromData`) | n/a | add (FB1) |

### 8.2 The renderer (1059 lines in 2.2, 549 in 3.0)

| Piece | 2.2 | 3.0 | Notes for the port |
|---|---|---|---|
| FBO size and ortho from the view extents | `resolveFramebufferSize`, `resolveViewExtents`, ortho `-half..half` | fixed `[-1, 1]` ortho, size = width x height | small; the world quad grows with the extent as well |
| Lighting of the offscreen content | three routes: **vanilla** bake with `setupMatchingWorldDiffuseLighting` then an unlit blit, **Iris** flat albedo then a lit `entity_translucent` blit, **no shading** flat then unlit; per-part isolation (`renderIsolatedFboBodyParts`, `prepareFboContentLighting`) | one route: flat lights, `MAX_LIGHT`, always the lit translucent quad when not picking | the largest behavioural difference; needs `runFramebufferContentUnlit`, `restoreWorldRenderState`, `prepareVanillaEntityLighting` of `BBSRendering`, **none of which exists in 3.0** (only `setupMatchingWorldDiffuseLighting` does) |
| Iris state fixes (blend as GL holds it, cull saved and restored, scissor, dual-sided quad under packs) | yes, with comments about Complementary and NeoForge | the blend and the scissor lines yes; the cull save/restore and the pack-specific quad handling **no** | port as one small `OffscreenState` helper (D-OF15) |
| Body-part mode (`context.isBodyPart()`: flat bake + lit postcard so the diffuse follows the host bone) | yes | `isBodyPart` exists in 3.0, **unused by the framebuffer** | port |
| Host entity for body-parts "use target" | `context.entity` or a stub | stub only | port |
| Look-at (billboard + camera content): ~370 lines, `captureLookAtState`, `applyLookAtBillboard`, `applyLookAtContentOrientation`, `ensureLookAtSample`, `fillLookAtTargetFromEntity`, `resolveFormWorldPosition`, `projectOrigin` | yes | **no** | the bulk of the work; split into a `FramebufferLookAt` orchestrator (pure maths) and a thin adapter |
| `collectMatrices` for gizmos with the look-at and the view-extent scale | yes | yes, without look-at and with the fixed `createFboToQuadLocalMatrix` | extend |
| Preview camera (`bindPreviewCamera` / `unbindPreviewCamera`, set by `UIPickableFormRenderer`) | yes | **no** | add the two calls in the pickable viewport |
| Batch of item body-parts (`ItemBodyPartBatch`) and `getSortedBodyParts` | yes | **no such classes** | check in FB2 whether 3.0 draws body-part order another way; do not port a class that has no use |
| Color effects (`drawEffects`), glint (`drawGlint`, `drawGlintQuad`), soft sort bias (`SOFT_FACE_NEAR_BIAS`, `faceDistanceSq`), `ModelOutlineRenderer.renderTarget` | **no** | **yes** | these are 3.0 features the port must **keep**: the port is a merge into the 3.0 renderer, not a replacement |

### 8.3 The panel and the strings

2.2 has a 182-line `UIFramebufferFormPanel` (view extents X/Y with a link toggle, resolution with an aspect-ratio lock, the two toggles) and about 12 strings (`bbs.ui.forms.editors.framebuffer.*`); 3.0 has a 45-line panel and none of those strings. It also has two replay-track names, `framebuffer_resolution` and `framebuffer_view_extent` (not yet checked whether they exist as keyframe tracks in 2.2 code or only as labels). New strings: en_us and es_es only.

### 8.4 Plan adjustments from the findings

- **FB1** (data and panel) is bigger than "low": the panel is four times larger and the legacy migration is needed; it stays **Low** in reasoning because it is copy-by-spec work, but expect a long phase.
- **FB2** (renderer) is split into **FB2a** (view extents, the ortho, the capped FBO and the world quad), **FB2b** (the three lighting routes and the missing `BBSRendering` helpers, as a shared `OffscreenState`/lighting helper per D-OF15) and **FB2c** (look-at: billboard and camera content, preview camera, gizmo matrices). Each ends in game.
- The color effects, the glint, the soft bias and the outline target of 3.0 are **kept** in every sub-phase.
- **FB3** stays as the sign-off.

### 8.5 What to try in game before FB2 starts

1. The 2.2 framebuffer with a shader pack (Complementary): a framebuffer form with a model inside, at 100 % and at 90 %, from several angles; does the picture keep its lighting and its alpha (no black texels, no double shading)?
2. The same in 3.0 today, to have the baseline.
3. `billboard` and `cameraContent` in 2.2 in the editor and in a film, so the behaviour to reproduce is known.

If 2.2 does **not** behave well with the pack, FB2b is a redesign and not a port, and its reasoning level goes to **Very high**.

### 8.6 FB1 notes (done, November 2026; compiled, not tested in game)

`FramebufferForm` has `viewExtentX/Y` (invisible like width and height), `billboard`, `cameraContent` and the `look_at` migration (`fromData`, the old toggle sets both). `UIFramebufferFormPanel` is now three `UISection`s (resolution with the aspect lock, view extent with the X/Y link, and the two toggles); the nine strings are in `en_us` and `es_es`. The fields exist and are saved, but **nothing reads them yet**: they do nothing until FB2a (extents) and FB2c (billboard and camera content).

**Left out on purpose:** in 2.2 the replay keyframes treat `width/height` and `view_extent_x/y` as two pair tracks (`KeyframeFactories.FRAMEBUFFER_RESOLUTION` / `FRAMEBUFFER_VIEW_EXTENT`, the migration in `FormProperties`, two keyframe editors and two track names). Those fields are `invisible()` here, so they are not animatable in a film. Porting the pair tracks is a separate decision for the author (a possible FB1b); it is not needed by the outline.

### 8.7 FB1b notes (done, November 2026; compiled, not tested in game)

**Design.** 2.2 made the compound tracks with synthetic keys across `FormProperties`, the replay editor, the track sheets and the keyframe graph (about 15 places). In 3.0 a track comes from a visible `BaseKeyframeFactoryValue` of the form, so the pair is one such value: `ValueFramebufferResolution` and `ValueFramebufferViewExtent` (`settings/values/core`) wrap the two `ValueInt`/`ValueFloat` that stay the storage. They hold nothing, are not saved (`FramebufferForm#canPersist` leaves them out, so the data of a form and of a film are unchanged), and forward `get`, `set`, `setRuntimeValue` and `reset` to the two values. The ids are `resolution` and `view_extent`, which are the ids of the channels of 2.2, so a film saved by 2.2 finds its tracks. The generic code (`FormProperties.create`, `applyProperty`, the insertion of a keyframe from `sheet.property.get()`) needed no change; the track names come from the id (`Form.getTrackName`), so no new strings.

**Ported from 2.2:** `FramebufferResolutionSettings`, `FramebufferViewExtentSettings`, the two keyframe factories (registered as `framebuffer_resolution` and `framebuffer_view_extent` in `KeyframeFactories`), and the two keyframe editors (`UIFramebufferResolutionKeyframeFactory` with the aspect link, `UIFramebufferViewExtentKeyframeFactory` with the X/Y link), registered in `UIKeyframeFactory`. `UIReplaysEditorUtils.forEachSelectedKeyframe` is the helper they use (it did not exist in 3.0).

**Not ported (on purpose):** the migration of the very old separate `width`/`height`/`view_extent_x`/`view_extent_y` channels into the compound ones (`migrateFramebufferCompoundChannels`): in 3.0 those fields were never visible, so no film can hold such channels.

**Unverified:** that the two tracks appear in the list of properties of a replay for a framebuffer form (and for one nested as a body part), that a keyframe edits the pair, that the playback changes the resolution and the extents (the extents do nothing visible until FB2a), and that an old 2.2 film loads its tracks. The `get()` of the values creates a small object per call; if it shows up in a profile, it can be cached.

### 8.8 FB2a notes (done, November 2026; compiled, not tested in game)

The view extents are read by the renderer. The maths is in one pure class, `FramebufferView` (`forms/forms/utils`): the extent kept at 0.01 or more, the pixels of an edge (`resolution x extent`, within 2 and 4096), and the world size of one unit of the buffer along X and Y. `FramebufferFormRenderer` uses it in four places: (1) the buffer is `edge(width, extentX)` by `edge(height, extentY)` pixels; (2) the projection of the offscreen draw is `setOrtho(-extentX, extentX, extentY, -extentY)`; (3) the quad of the world is `unit x 2 x extent` along each axis, taken from the **resolution of the form** and not from the pixels of the texture (the pixels are capped, the quad is not); (4) the gizmo matrix `createFboToQuadLocalMatrix` scales by the unit alone, since one unit of the buffer is the same world size whatever the extent. With both extents at 1 the result is the previous one. The color effects, glint, soft bias and outline target of 3.0 were not touched.

**Unverified in game:** that a larger extent shows more of the canvas with the content at the same world size and sharpness; that past 4096 pixels the picture pixelates and does not lag; that the gizmos of a body part still sit on it with an extent other than 1; and that an extent of 1 looks exactly as before.

### 8.9 FB2b notes (done, November 2026; compiled, not tested in game, and the GLSL change is not validated)

**The three routes** are in `FramebufferFormRenderer`, decided once per draw: `bakeWorldLighting = !pack && !noshading && !bodyPart`. *Baked* (vanilla world): the content takes the diffuse light of the world and the light of the caller, and the quad is shown **unlit**. *Flat* (a pack, a body part, or No shading): the content is flat albedo, drawn with the BBS model shader under `BBSRendering.runFramebufferContentUnlit`, and the quad is **lit once** by the pack or the world (`shading = !noshading && !picking && !ui && (pack || bodyPart)`); in the inventory, a thumbnail or with No shading it is unlit.

**New pieces.** (1) `BBSRendering`: the unlit flag (`isFramebufferContentUnlit`, `runFramebufferContentUnlit`), `prepareVanillaEntityLighting` and `restoreWorldRenderState`. (2) The BBS model shader (`model.vsh`, `model.json`) has a `Unlit` uniform: at 1 the vertex color is the raw color and the lightmap is white; `ModelVAORenderer` sets it from the flag. **The GLSL is not validated outside the game.** (3) `FormRenderingContext.bodyPartNesting` and `isBodyPart()`, incremented by `FormRenderer#renderBodyPart`, so a framebuffer knows it is carried by another form. (4) The body parts of the framebuffer are drawn one by one (`renderIsolatedBodyParts`) with the lighting put back around each, which stops a part sampling a dead lightmap after an offscreen draw. (5) The state: the blend as GL holds it, the color and depth masks, the cull enable **and** mode saved and restored (the quad no longer leaves culling off for the next form), the filter of the buffer texture set to nearest and mip level 0 at every draw. (6) A small record, `QuadLighting` (the sign of the front normal and whether the lit quad culls), travels through `renderModel`, `renderQuad`, `drawEffects`, `drawQuad` and `buildQuad`; the color effects, the glint, the soft queue and the outline target of 3.0 are kept.

**Left for later on purpose:** the host entity of the 2.2 fill (`context.entity` for "use target" body parts) and its `PREVIEW` render type, which could change how 3.0 soft queues treat the content; `ItemBodyPartBatch` and `getSortedBodyParts` (3.0 has no such classes). If the sign-off (FB3) shows a problem with either, they are the first suspects.

**Unverified in game:** the content looks the same lit in the vanilla world, under Complementary, as a body part of a head that pitches, with No shading, and in the inventory; no black texels; the quad does not leave culling off; the `Unlit` uniform reaches the BBS model shader (a model inside the buffer shows flat albedo under a pack).
