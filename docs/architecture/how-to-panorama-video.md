# How to: 360° video

`ValueVideoSettings.panorama` makes every export a 360° video: the world is drawn in six directions and the encoder unfolds them. Code: `utils/panorama` and `rendering/panorama` (no UI), and `ui/film/views/PanoramaCapture`.

- **One switch for all exports.** `VideoRecorder` owns the capture. `preparePanorama` opens it some frames before the video, because a shader pack needs them to get used to the light, and whoever starts a recording waits for `isPanoramaReady`. It closes when the recording ends or is given up.
- **In place of the camera.** While it is open, `GameRendererMixin` draws the six views and not the world of the camera, whose picture is the view of the front. The free cameras stay off, as in any recording. The views go through `SecondarySceneRenderer.renderNow`, which has no limit of time, so there is always one sheet for each frame.
- **The sheet** (`PanoramaLayout`). Three by two views, in the order that the `v360` filter gets in `%FILTERS%`. `%WIDTH%` and `%HEIGHT%` are the ones of the sheet; the video is as wide as the film says and half as high.
- **A margin around each view.** It is drawn a bit wider than 90 degrees and cut, so what a shader does near the edges of the picture (reflections, bloom) is less seen.
- **Always level.** The views only take the yaw of the camera.
- **The joins.** What depends on where the camera looks is seen as a line between two views. `SkyFogMixin` takes away the color of the sunset from the fog, and `PackLensPatches` lets the vignette of a shader pack be off without loading it again (`bbs_lens`). Look here first when a new effect shows a cube in the sky.
- **Effects.** Only the colors (`UIEffectsRenderer.renderColors`): the grade without the rest, and the tint. Whatever needs the edges or the depth of the picture is left out.
- **The mark.** FFmpeg does not write that the video is a 360° one. `PanoramaTag` adds the box of Google Spherical Video V1 to the video track of an MP4 or MOV, once the file is finished. Other formats have no mark.
