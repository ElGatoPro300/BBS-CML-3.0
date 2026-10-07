# Outline stability across shader packs

## Scope

Fix intermittent model outline visibility with BSL and other Iris shader packs.
Keep vanilla occlusion, model styles, screen clips and serialized data unchanged.
The user approved this investigation and correction on 2026-10-06.

## Evidence and approach

BSL applies per-frame subpixel TAA jitter in its geometry shaders. BBS captures
its outline mask with a separate, unjittered shader. The current visibility test
allows only two depth24 quantization steps, which cannot account for a sloping
surface sampled at a different subpixel location. Confirm the mismatch in the
isolated client before selecting the final correction.

Use the existing outline capture/composition pipeline and render-state scope.
Any tolerance must be derived from local geometry and bounded in pixel space;
do not introduce pack-specific jitter tables or a large constant depth bias.
Inspect depth-source selection and composition timing as part of the diagnosis.

## Responsibilities

- `ModelOutlineRenderer` / `OutlineView`: capture orchestration and uniforms.
- `OutlineTargets`: existing mask/depth targets, extended only if required.
- Outline GLSL: shared visibility math and conservative raster comparison.
- Iris adapter: depth selection only if the active framebuffer is unsuitable.

This is client rendering adapter work. No domain or UI/localization changes are
required. Existing helpers must be reused. No legacy implementation is copied.

## Verification

- Reproduce in an isolated copied world with BSL.
- Compare stationary and moving outlines with BSL, Complementary, another pack,
  and vanilla; include world and Films rendering.
- Check occlusion by blocks, overlapping roots and attached body parts.
- Build, organize modified Java imports and check the final diff.

## Implemented correction

World captures with active Iris shaders use a half-pixel depth footprint derived
from the fragment's depth gradient. UI/offscreen captures and vanilla keep zero
allowance. Each view carries this decision explicitly through its groups.

The horizontal visibility pass additionally checks a one-texel neighborhood for
source depth, accounting for raster coverage at a jittered silhouette. It stores
source visibility in its existing alpha channel. The final pass reuses that flag
and retains the strict depth test at the halo destination. No new render target,
pack-specific offsets, data fields or UI controls are introduced.

## Verified in the isolated client

- BSL 10.1.3, Complementary Reimagined 5.8.1, Photon 1.3b and vanilla.
- Sixteen samples per pack and condition: clear scene, foreground stone wall,
  and full-screen Films view; rotated roots with an attached model body part.
- BSL clear-scene magenta outline coverage remains between 432 and 440 pixels
  in the sampled preview. Behind the wall it is zero in all sixteen samples.
- Complementary clear-scene coverage is 433–434 pixels; vanilla is 432.
- Photon clear-scene coverage is 437–442 pixels. Behind the wall it is zero
  except for one boundary pixel in one sample, consistent with the conservative
  one-texel edge footprint; interior occlusion remains intact.
- Both modified Java files have organized imports. Gradle build passed.
- Actual world playback outside the dashboard also passed with BSL: eight
  captures with an active `PlayCameraController`, a running film and moving
  outlined replays, including the attached body part.

The allowance addresses raster jitter, not arbitrary shader-pack vertex
deformation (for example custom world curvature). Such deformation requires
matching geometry rather than increasing the depth allowance.
