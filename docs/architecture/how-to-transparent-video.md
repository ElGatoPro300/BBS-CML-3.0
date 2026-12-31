# Transparent video

Exports a film with no background, to put it over anything in a video editor.

## How to use it

In the video settings, turn on **Transparent background** and choose what it is saved as:

| Format | For | What it is |
|---|---|---|
| MOV | video editors | ProRes 4444. The largest file |
| WebM | the web, OBS | VP9. Small, and not every editor opens its transparency |
| PNG | any program | A folder with one image per frame, and the sound in a `.wav` beside them |

- **Keep the blocks** leaves out only the sky.
- It replaces the FFmpeg arguments, which are kept for normal videos. The quality still counts for WebM.
- While it records, the preview shows a checkerboard where nothing is.
- It is not used with a 360° video.
- **Take a screenshot** (right click on the record button) has no background either while the option is on. With a shader pack it takes a few seconds; a film that is playing waits meanwhile.

## What is in the video

Everything the film draws, with soft edges, glows, subtitles, images and HUD, and the motion blur. The mobs and players of the world are there too, as with the chroma sky: export from an empty place if they are not wanted.

Left out:

- First-person hands.
- The effects that make a whole new picture: impact frame, pixel sort and underwater.
- The sky, the clouds and the fog without a pack.

## Limits

- With a shader pack each frame is drawn four times, and twice without one.
- With a pack, the shape and the opacity come from the game without the pack. Something that only the pack makes (leaves that it moves, a glow of its own) can be cut a little, and a glow weaker than 3 to 10 % is lost.
- With no blocks there is no ground for the shadows of a pack to fall on. The round shadow that the game draws under the actors stays, half see-through; turn off **Entity Shadows** in the options of Minecraft if it is not wanted.
- A light that covers nothing looks right over dark backgrounds, and weaker over light ones.
- Depth of field blurs in linear light, so its edges are close but not exact.
- See-through forms look white with Photon: the pack does not draw them (see [smooth-fade-to-zero-blueprint.md](smooth-fade-to-zero-blueprint.md)).

## In the code

- `ui/film/views/MatteCapture`: the pictures of each frame and how they are put together. `VideoRecorder` owns it.
- `ui/film/views/MatteBackdrop`: what is behind while a picture is drawn. `BBSRenderingCurves` asks it before the chroma sky.
- `ui/film/effects/MattePasses`, with `matte_extract.fsh` and `matte_compose.fsh`: the transparency, and putting it over a color.
- `UIEffectsRenderer`: `renderMovingEffects`, `renderLightEffects`, `renderAllColors`, `renderCoveringEffects`. A new effect has to go in one of them, or it will not be in a transparent video.
- `ui/film/FilmScreenshot`: the screenshot, which waits until the picture is ready.
- `settings/values/ui/TransparentFormat`: the arguments of each format.
