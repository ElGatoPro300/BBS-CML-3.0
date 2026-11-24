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
* ✅ **R2 — Transition between replays.** `replay` is a keyed text parameter (`ColorMaskModifier#REPLAY`, a track like the texture; the sink has
  `writeString`/`readString`); `replay_rotation` is keyed too. `ModifierKeyframeResolver#resolveStringBlend` finds the keys around the tick and
  returns the replay before, the replay after and the progress between them, **shaped by the interpolation of the key before** (the default
  moves the mask over the whole gap; a step interpolation holds the first replay and jumps at the next key). The volume carries both ends
  (`replayFrom`, `replayMix`) and `FilmReplayPlaces` mixes the positions (and the body yaw by the short way) before `ColorMaskMatrices` places the
  volume, so the transform grid keeps editing the offset from the mixed base. A replay that is missing leaves the other one alone. Compiled, not run
  in game. **Known gap:** the keyframe editor of the track is the plain text editor of a string key (the uid); a replay chooser there is part of R4.
* ✅ **R3 — Particles, deferred draws and the rest of the forms.**
  * The CPU weights of the particle masks: `ColorMaskComposer.weight` takes a `ReplaySpace`, and `ParticleColorPass` answers it with the
    world-to-replay transform of each volume (worked out once per volume for each draw, cleared in `begin`). A replay layer with no replay weighs 0.
  * The vertex masks and the Glow/Luminous redraws of a particle go through `ColorLayerUniformScope`, so they read the space already.
  * **Draws kept for later** (soft forms, the draws after a shader pack composed the frame: the masked and glint redraws of a particle, soft models,
    mobs, items, armor) run outside the scope of the film: `SoftDrawQueue#submit` wraps every queued draw with `ColorReplayView#keeping`, which
    brings the replays that were in view when it was queued. This is the one place that covers every form.
  * The copies of a Trail are drawn inside the same scope as the form.
  Compiled, not run in game. **Known gap:** a draw that is deferred by some path other than `SoftDrawQueue` would not see the replays (none known).
* ✅ **R4 — Editor polish.**
  * The Replay space is offered only in a film: choosing it elsewhere (`ReplayChoice#filmOf`) puts the choice back on Form. A mask already stored
    in that space is shown as it is, so it can be changed.
  * The replay controls (the chooser and the rotation switch) appear only for a mask in the Replay space, with an orange notice that says why the
    mask is off: outside a film, no replay chosen, or the chosen replay no longer in the film (three strings, 22 languages).
  * The keyframe editor of the `replay` track shows a replay chooser instead of the text box with the uid (`UIStringKeyframeFactory`).
  * `ReplayChoice` (client) holds what the panel and the keyframe editor share: the film of an editor, the lookup by uid, the label and the list.
  Compiled, not run in game. The translations of ar/fa/he/th/ur are not reviewed by a native speaker; uk, id and pl use their word for
  "recording" or "repeat" where the file already did.
