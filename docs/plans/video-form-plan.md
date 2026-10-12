# Video Form

## Current scope

VideoForm is a world-space video plane using Billboard geometry, picking, lighting,
crop, UV controls, color, alpha and transforms. The source uses the existing texture
Link property. The editor lists videos from assets:video and accepts a Link directly.
FFmpeg is required, as for Video clips. Native transparency depends on the existing
VideoPlayer decoder; color alpha controls plane transparency.

Playback offset is in ticks (20 ticks per second); playback speed is a multiplier.
When playback is disabled the plane shows the offset frame. Speed zero freezes that
frame; a negative speed runs backward from the offset. Non-looping playback holds
the first/last frame outside the video range. Each renderer owns its decoder.

Films pass replay-local animation time explicitly through their rendering context,
including nested forms, so recorded entity age cannot change video synchronization.
Other world forms and the form editor use entity age. Palette previews show offset.
The existing manager stops idle decoders and deletes abandoned players.

## Deferred: positional video audio

This is a future plan, not implemented in this delivery.

- Add persistent mute/volume and spatial attenuation settings through Values.
- Reuse owner-scoped sound scheduling and extract the video audio once per source.
- Feed sound position from the rendered form, including body parts and anchors.
- Follow the same replay-local offset, speed, loop and pause semantics as the image.
- Mix into offline film audio without doubling playback during Minecraft capture.
- Test seeking, independent instances, nested forms, cancellation and export.

## Verification

An isolated 1.21.1 client fixture exercised serialization, speed/loop/reverse timing,
independent decoder owners, forward/backward seeks, replay clock propagation,
OpenGL upload state restoration, world/editor drawing, GPU picking and gizmo target.
Vanilla and Complementary Reimagined 5.9.3 runs passed. A two-second export contained
120 frames at 60 FPS. Existing localized keys are reused by the editor; English,
Spanish and Russian language switching was checked in the client.
