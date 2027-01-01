# Transparent video — blueprint (TV0 to TV5)

> **Status:** TV0 to TV5 done. How it is used and its limits: [how-to-transparent-video.md](how-to-transparent-video.md).
>
> What changed from the plan:
> - **Shader packs always take the second route.** TV0 gave an error of 5 to 50 of 255 with BSL, Complementary and Photon by drawing over black and white with the pack; without a pack, 0 to 0.2 for all but moving glints. So the alpha comes from two pictures without the pack, and the color from two with it: the film, and the same place with nothing, which is taken away.
> - The alpha uses the channel that lets the **most** through, so a colored glass does not get darker than it is.
> - Light that covers nothing (a bloom) gets the least alpha that can hold its color. With a pack, light under 3 to 10 % is taken as noise.
> - The effects go in three groups: the ones that move the picture, in all the pictures; the ones that add light, only in the color; the ones that cover it, over black and white at the end, with the subtitles and the HUD.
> - `MatteBackdrop` is in `ui/film/views`, the passes in `ui/film/effects/MattePasses` and the formats in `TransparentFormat`, only the ones with alpha. There is no `MatteMath`: it would only have been a copy of the shader.
> - The mixed frames of the motion blur are divided by their alpha with `blend`: FFmpeg 9 undoes the filter `unpremultiply`.
> - `VanillaRenderingPipeline` changes how the chunks are built when it is made, so `SceneShaderPipeline` puts the settings of Iris back.

**Goal:** export a film with no background, so the characters can be put over anything in a video editor, with soft edges, glows and shadows of the effects kept.

## 1. Findings

- `VideoRecorder.captureTexture` reads `GL_BGR`: the alpha is lost there. `ValueVideoSettings` encodes H.264 in an MP4, which cannot hold it either.
- **The alpha of the framebuffer cannot be used.** The game writes it in its own way with each blend, the chroma sky clears it to 1, the sky and the fog to 0, and a shader pack writes whatever it wants.
- **The chroma sky already leaves the characters alone**: no sky, terrain or clouds (`WorldRendererMixin`), and a plane of color for the packs that draw their own sky (`ChromaSkyRenderer`). A person has to key it out, which loses the soft edges and stains them with the color.
- **The 360° video already draws the world several times in a frame of a recording** (`SecondarySceneRenderer.renderNow`, `PanoramaCapture`), with a pipeline of Iris of its own for each view, and waits some frames before it starts. It only draws square views.
- The effects, subtitles, pictures and HUD of the film are drawn over the finished world (`BBSRenderingWorldPass.onWorldRenderEnd`).
- `VideoOutput` already knows sequences of images. `VideoPlayer` decodes to RGBA.

Measured outside of the game, with the FFmpeg that BBS downloads, 120 frames of 1920×1080 (a synthetic picture, so the sizes are only to compare):

| Format | Time | Size |
|---|---|---|
| ProRes 4444 (`.mov`) | 1.9 s | 209 MB |
| VP9 (`.webm`) | 1.5 s | 15 MB |
| PNG sequence | 0.5 s | 30 MB |

The alpha read back from the ProRes file is within 1 of 255 of the one that was sent.

## 2. How

Each frame is drawn twice at the same tick, over black and over white. What changes between both is what lets the background through:

- `alpha = 1 - (white - black)`, with the channel that lets the most through
- `color = black / alpha`

It does not matter how each thing was drawn: see-through forms, the edges of a glow and particles come out right with no change in their renderers. Whatever only adds light becomes light with some alpha.

What is drawn over the picture goes in **both** pictures before they are compared: subtitles, HUD, images, the bars of the letterbox and the vignette then get their own alpha. The color grade is the exception, since it is not proportional: it is applied to the color afterwards.

**With a shader pack this may fail**, and is the risk of the plan: a pack that adapts its exposure sees a dark and a bright scene, its bloom spreads the white over the characters, and noise that changes with each frame looks like transparency. TV0 measures it before anything is built. If a pack does not pass, the color comes from the picture over black and the alpha from two pictures drawn without the pack.

## 3. Phases

Each one compiles and is checked without the game, except TV0 and TV5, which need the isolated game.

### TV0 — Probe

A temporary fixture, not committed: an opaque model, one at 50 %, a glow, particles and an image, over black and over white, with no pack, BSL, Complementary and Photon. It gives the error of the alpha for each one and decides the route of the packs. If neither route works for a pack, the export says so instead of writing a bad video.

### TV1 — The two pictures

- `ui/film/views/MatteCapture` (new), next to `PanoramaCapture`: two views, the frames before the start, and the result in one RGBA texture.
- `SecondarySceneRenderer.renderNow` takes a width and a height.
- `rendering/matte/MatteBackdrop` (new): which color is behind now. The chroma sky asks it first, so the settings of the person are not touched. Fog is off.
- `shaders/core/matte_extract.*` (new) and `utils/matte/MatteMath` (new, pure): the same formula, so it can be checked without the game.

### TV2 — Files

- `VideoFormat` (new, pure): MP4 as today, MOV (ProRes 4444), WebM (VP9) and PNG sequence in a folder of its own. Each one with its arguments, its kind of sound and whether it holds alpha.
- `VideoRecorder` reads 3 or 4 channels. Motion blur averages the color already multiplied by the alpha, or the edges get dark.
- The sound goes inside in MOV and WebM, and in a file beside the images for PNG.
- The arguments that the person wrote are kept, and only used for MP4.

### TV3 — Effects

The order of section 2: the effects on both pictures, then the comparison, then the grade. Those that invent a whole picture (impact, halftone, pixel sort) are checked one by one; one that fills the background is left out and named in the guide.

### TV4 — Settings

- Video settings: **Transparent background**, the format, and **Keep the terrain** (only the sky is left out). It is off with the 360° video, and MP4 cannot be chosen with it.
- The render queue and the API of exports take it as well. Texts in every language.
- The preview shows a checkerboard while recording.

### TV5 — Test

Export each kind of form in the three formats and put it over red, green and blue: the result has to match the same scene drawn over those colors. With no pack and with the ones that passed TV0. Then the guide `how-to-transparent-video.md`.

## 4. Limits

- Each frame is drawn twice, so an export takes about double.
- The light and the reflections of the world stay on the characters, but they leave no shadow on a ground that is not there. With **Keep the terrain** the ground is seen whole.
- Something that only adds light (fire, additive glow) looks right over dark and mid backgrounds, and weaker over white ones.
- See-through forms are not seen in Photon on 1.21.11 and older, here neither.
- MP4 cannot be transparent.

## 5. What does not change

Normal exports, their arguments and the films saved before. Nothing is stored in a film: it is a setting of the export.
