# External shadow passes and forms that keep state (note)

**Report.** With the IRLights addon active in a film, particle emitters lag (e.g. `explosion_emitter`) and spawn all at once when a light reaches them.

**Cause.** The addon bakes its own shadow maps and draws every caster form again through `FormRenderer.render(...)`, once per light pass. That is not the Iris shadow pass, so a renderer that only checks `BBSRendering.isIrisShadowPass()` ran in full inside each bake.

**3.0 side.** `BBSRendering.beginExternalShadowPass()` / `endExternalShadowPass()` / `isExternalShadowPass()` (nested counter). An addon that draws forms outside the Iris shadow pass brackets that work with the first two, in a `try` / `finally`. A renderer that keeps state or draws something deferred checks `isExternalShadowPass()` next to `isIrisShadowPass()`.

**Addon side (done).** `ExternalShadowPass` opens the bracket around each caster draw (`CasterGeometry.emit`). It looks the two methods up by name, so an older CML without them keeps working.

**Repository move.** The addon was written in the standalone `bbs-irlights-addon-cml-port` repository, which no longer exists. Its code was merged into [IRL-CAL](https://github.com/ElGatoPro300/IRL-CAL) (package `elgatopro300.irlcal`), and this class is now `core/light/shadow/ExternalShadowPass.java` there, still opened from `CasterGeometry.emit` in the same package. IRL-CAL targets CML 3.0-beta-12.

**Renderers covered**

| Renderer | What a bake did | Status |
|----------|-----------------|--------|
| `VanillaParticleFormRenderer` | `emitter.synchronize(...)` with another tick made the emitter `clear()` and rebuild its history at once: the burst of explosions. | Found and fixed in test. |
| `ParticleFormRenderer` | Drew every particle again, overwrote `emitter.lastGlobal` / `rotation`, re-ran the step hold. | Guarded; not seen failing (the test scene used vanilla particles). |
| `TrailFormRenderer` | Added a sample with the bake's matrices to the record shared with the main draw, and drew the ribbon again. | Guarded from reading the code; not tested. |
| `FluidFormRenderer` | Queued its draw in the deferred buffer with the bake's matrices. Now draws at once, as in the Iris shadow pass. | Guarded from reading the code; not tested. |

**Looked at, left alone.** Video (the frame is a pure function of the tick), Mob and Model (they move in `tick`, not when drawn), Structure, Framebuffer, Billboard, Label, Item, Block, Extruded: no state kept while drawing.

**Not covered.** Any new form that animates or queues work in `render3D` must check `isExternalShadowPass()` too.
