# Color mask: the REPLAY space

A fourth space for the volume of a Color Mask, beside FORM, MODEL and WORLD: the mask is measured around the position of a replay of the
film and follows it. Only films have replays, so the space is meant for films.

## Decisions (signed off)

* The replay is referred to by a **stable id** (`Replay#uid`, a UUID given on first use by `ensureUid()` and reset by the list actions
  on copy and paste). It is not `Replay#stableId`, which is reserved for the collaboration addons. Indices of replays stay as they are for the
  features that use them.
* Only the **root** of the replay (no bone) in this first version.
* The mask follows the **position**; an optional switch (`replay_rotation`, keyed) also turns it with the body yaw of the replay.
* Changing the replay between frames **transitions** between the two replays: the replay of the previous and of the next keyframe are
  mixed by the progress between the keyframes (R2).
* The transform editor (position, size, rotation, pivot) stays; the numbers are an offset from the base position of the replay.
* A missing replay, or a draw outside a film, **disables the mask** and shows a notice.
* Particle forms and every other form with colour masks are included.

## Design

* Domain: `ColorMaskSpace.REPLAY`; `ColorMaskVolume` carries `replay` (uid) and `replayRotation`; `ColorMaskModifier` has the parameters
  `replay` and `replay_rotation`. In `mayMeet` a replay volume counts as possibly meeting any box (like WORLD).
* Adapter: `ColorReplayView` (client) is a scope, opened by `BaseFilmController#renderEntityDirect` around the draw of a form with a
  `FilmReplayPlaces` (uid to the transform replay-to-world, built in double precision from the entity of the replay). `ColorMaskMatrices#fromView`
  composes `replayToWorld x volume` as it does for WORLD; no replay, no film, or no uid leaves the mask unusable. Nothing changes in the shaders, so
  it works with a shader pack as WORLD does.
* Every form that draws colour masks goes through `ColorLayerUniformScope`, so they all read the space from one place.

## Phases

* ✅ **R1 — Space, id and models.** `Replay#uid`; the space and its parameters; the scope and the matrix; a minimal editor (the fourth space,
  a replay chooser, the rotation switch); strings in the 22 languages. Compiled, not run in game. **Known gaps:** the replay is the stored
  value, not keyed (R2); the particle forms still evaluate a replay mask as a local one (R3); the option is offered outside films and there
  is no notice for a mask that is disabled (R4).
* ⬜ **R2 — Transition between replays.** The replay as a keyed parameter and the mix of the two replays by the progress between keyframes.
* ⬜ **R3 — Particles and Glow/Luminous.** The CPU weights of the particle masks (`ParticleColorPass`, `ColorMaskComposer`), the vertex masks.
* ⬜ **R4 — Editor polish.** Offer the space only in films, the notice for a disabled mask, tooltips.
