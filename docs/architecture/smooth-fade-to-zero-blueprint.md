# Smooth fade to zero (FZ1–FZ5)

**Status:** FZ1 to FZ5 done. Measured in the isolated game without a pack and with BSL 10.1.9, Complementary Reimagined 5.10.1 and Photon 1.4 (see [Results](#results)). Not measured: the particle and the trail forms, and Alt + drag on the sliders.

**Goal:** a value that goes down to 0 (opacity, strength of an effect, envelope of a modifier) fades without a jump, and the fields let the user write and drag the small values.

## What was found

Read in the code and measured outside of the game (the shaders of the effects drawn offscreen). Nothing here was confirmed in the game yet.

### Opacity

- Programs of the game that discard texture × tint below 0.1: `position_tex_color` (images and framebuffers with no shading, trails), `particle`, the `*_translucent_cull` ones of items and entities, `text`. `entity_translucent` tests only the texture and fades well.
- Programs of BBS with the same cut: `text_model`, `particle_mask`, `outline_mask`, and `flat_image` through `LeastAlpha` (`LabelBackground.LEAST_ALPHA`). The glint of the armor stops at 0.05 (`SoftArmorPolicy.GLINT_MIN_VISIBLE`).
- With a shader pack: Iris gives each program an alpha test (0.1 for entities) and sends it on every draw through `CapturedRenderingState.setCurrentAlphaTest`, so it can be lowered for our draws.
- Photon has its own `fragment_color.a < 0.1` in `gbuffers_all_translucent.fsh`.
- Complementary cut near 0.157 in an earlier measurement; where it comes from is not known.

### Fields

- The number of a keyframe is dragged in steps of 0.25 (`UITrackpad.normal`); a slider from 0 to 1 moves by the width of its track and has no fine mode.
- `UITrackpad.FORMAT` shows 3 decimals. The stored value is not lost.
- `Color.getARGBColor` cuts instead of rounding, in 255 steps: 0.5 is stored as 0.498 and less than 0.0039 as 0.

### Clip of effects and modifiers

- `EffectsClip.applyClip` moves every parameter from its neutral value while it fades, not only the strength. This is the biggest jump.
- Jumps of single effects near 0: curvature of the CRT (17.6 of 255), pixelate (1.5), heat (0.8), sharpening of the lens (0.7). Also the eye mask (corners), the letterbox (whole pixels) and the inverted sort (switches at half of the fade).
- No envelope in the modifiers of color, outline, glint and particles; the chosen limbs enter at a weight of 0.5.

## Steps

### FZ1. Opacity

1. Without a pack: a program that tests only the alpha of the texture for the forms listed above.
2. With a pack: lower the alpha test of Iris only while a see-through form of BBS is drawn, and restore it after. The holes of a texture stay cut.
3. Cuts written in the code of a pack (Photon, and Complementary once its cut is found): first with the patches that this mod already applies to the programs when they load, which work for any copy of the pack.
4. **IRL CAL, only when step 3 is not enough:** the patch goes in its patches of the pack. Read its `AGENTS.md` first, make its own commit there, and write down which mod has to be updated first. Without IRL CAL the form keeps the present cut, with no error.

### FZ2. Fields

Fine drag with Alt in the sliders too, small steps for keyframes from 0 to 1, more decimals shown near 0, and opacity stored without losing precision. The projects saved before must open the same.

### FZ3. Clip of effects

Only the strength fades. Two clips that overlap mix their parameters by their strength. Effects with no strength (grade, lens, color) keep the present blend. Then the seven single cases above.

### FZ4. Modifiers

Envelope for color, outlines, glint and particles (fewer particles as it fades), and limbs that enter by degrees.

### FZ5. Test in the isolated game

Each kind of form from 20 % to 0, with no pack and with BSL, Complementary and Photon. The cut of Complementary is measured here, before closing step 3 of FZ1.

## What changes in existing films

- What is below 10 % of opacity, not seen today, will be seen faintly.
- A clip of effects with a fixed intensity below 1 will look somewhat different.

## Results

The mean difference of the picture against the one at 0, for each kind of form and each Intensity, at 0, 1, 6, 9.5, 10.5, 20, 50, 99 and 100 %.

| | Result |
|---|---|
| No pack | Every form and every Intensity goes to 0 in proportion |
| BSL, Complementary | The same: the cuts at 0.1 and near 0.157 are gone, also for the glow, the luminous paint and the geometry outline. Complementary leaves a step of about 1 of 255 at 1 % on models and glass, and one under 1 of 255 near 8 % on the outlines |
| Photon | **The see-through forms are not seen at all, at any opacity.** It was so before this work (measured with the patches off) |

### Photon

Its `shaders.properties` turns off `gbuffers_entities_translucent` and `gbuffers_block_translucent` for Minecraft 1.21.11 and older, so Iris gives the entities the program of the opaque ones. That one writes to the images Photon lights before the see-through forms are drawn, and nothing reads them after. The depth is written, so an enchanted item or mob leaves a hole in the clouds. To give them another program of the entities does not help (tried); what is left is to draw them after the pack composed the frame, as *No shading* does, or with the program of the water.

### Found while testing

- An enchanted item or mob that was see-through showed an opaque purple stain (`GlintLayers#fadedBy`).
- A glow and a luminous paint are drawn again over an opaque form: they open a fade of their own (`SoftFade#open`), or a pack cuts them at 0.1.
- The Intensity of a geometry outline fades the color of its shells, not the opacity of the form, so the shells were drawn as opaque ones, with depth and before the sky of a pack: a ring without clouds at 1 %. A shell with a see-through color now takes the route of a see-through form (`OutlineGeometryStyle#lowestAlpha`).
