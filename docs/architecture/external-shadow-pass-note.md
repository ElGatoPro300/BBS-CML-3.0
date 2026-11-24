# External shadow passes and particle forms (note)

**Report.** With the IRLights addon active in a film, particle emitters lag (e.g. `explosion_emitter`) and spawn wrongly.

**Cause.** The addon bakes its own shadow maps and draws every caster form again through `FormRenderer.render(...)`, once per light pass. That is not the Iris shadow pass, so `ParticleFormRenderer` ran in full each time: it drew every particle again, and overwrote `emitter.lastGlobal` / `emitter.rotation` with light-relative matrices and re-ran the step hold.

**3.0 side (done).** `BBSRendering.beginExternalShadowPass()` / `endExternalShadowPass()` / `isExternalShadowPass()` (nested counter). While it is on, `ParticleFormRenderer.render3D` returns at once and `ensureEmitter` leaves `paused` alone.

**Addon side (pending, other repo).** Bracket each bake with the two calls in a `try` / `finally`; the addon already has `ShadowBakeState.setBaking(...)` where it can do this. Until then 3.0 changes nothing for the addon.

**Not covered.** Other forms that animate on render (vanilla particle, trail) were not checked. The symptom of many particles at once after a pause was not reproduced.
