# Bonus integration hardening

## Scope and authorization

The user approved fixing the Bonus review findings on `feature/addons-merging`:
texture tween result aliasing, unbounded runtime-source bookkeeping, mixed POV /
window mixin responsibilities and the broad `EngineApi` adapter. This is a Phase D
correctness change plus a Phase A adapter extraction, following the bootstrap and
code-organization rules. Bonus/BBSPPP is a behavioral reference; no legacy monolith
is imported. No Gradle or persisted film-format change is needed.

## Design

* `TextureTweenManager`: key immutable GPU results by sources, settings, model and
  quantized progress. `beginFrame()` pins results through primary/secondary/deferred
  and detached rendering. Evict only results not used in the current frame; the
  64-result working-set target can temporarily overflow for a larger active frame.
  Reclaim old frames on the next boundary. Keep active source provenance separate
  from bounded retired provenance so recent evictions still sanitize to real source
  links. Older retired links use the existing preferred/fallback recovery contract.
* `GameRendererMixin`: call `beginFrame()` at the existing render-head frame boundary.
* Keep `PovGuiClientMixin` and `PovGuiScreenMixin` focused on virtual replay GUI guards.
  Move native screen/window lifetime, framebuffer/focus and modifier hooks into
  `MinecraftClientWindowMixin` and `ScreenWindowInputMixin`. Put post-disconnect tween
  cleanup in `MinecraftClientTextureTweenMixin`. Update the mixin JSON registration.
  Preserve the virtual-player guard regardless of injection execution order.
* Replace `EngineApi` with `graphics.RenderBackend` (GL, mesh and framebuffer adapters),
  `graphics.window.SceneRenderBackend` (world/camera adapters and camera state), and
  `ui.film.views.FilmSceneAdapter` (prepared film/picking context adaptation). Migrate
  every caller; remove empty world-pass/terrain wrappers once references are gone.
  These are client adapters, with no new mutable global rendering state.

## Contracts, risks and verification

The public frame hook is `TextureTweenManager.beginFrame()`. Existing tween source
recovery and cache invalidation APIs retain their signatures. A returned runtime
texture must remain unchanged and allocated for the frame that requested it, even
when another actor requests another progress or the frame exceeds 64 results.
Subsequent frames may evict unrequested results. Explicit reload/disconnect still
invalidates caches. Runtime links must never be saved as durable texture sources.

The adapter extraction preserves signatures and behavior under their new owners;
it does not change UI labels, shader programs, projection math or dock geometry.
Main risks: deferred PBR texture lifetime, recent runtime-link recovery after eviction,
virtual GUI mixin ordering, native input routing and primary render-state restoration.
Verify GPU result isolation and eviction with a client fixture, native POV regression
checks and real detached/free-camera rendering with shaders both disabled and enabled.
Run import organization, locale parity, mixin registration checks and the final build.

## Verification results

* Native UI/client fixture passes, including GPU readback of two different tween
  progresses and their normal/specular companions. The first result stays unchanged
  after 239 progress requests in one frame. The following frame reclaims unused
  results to the 64-result target. Repeated settings/frame churn bounds active source
  provenance to three links per live slot and retired history to 384 links. Source
  invalidation and full reload release their entries; old links retain fallback recovery.
* A real hidden shared GLFW window paints its panel, presents its framebuffer,
  routes Shift/Control through native screen hooks and restores the primary context
  and window size after rendering and destruction. Repeated in a world without
  shaders and with Iris 1.8.8 / ComplementaryReimagined_r5.9.3_IRLights.
* Actual secondary world renders complete in both modes and restore the primary
  Iris pipeline. Visual inspection found primary POV hands leaking into the Iris
  secondary view. `HandRendererMixin` now uses the existing unified offscreen guard
  for both activity and eligibility. The fixture checks hand suppression within the
  secondary pass and unchanged eligibility in the primary POV; the new screenshot
  shows the secondary sky without the primary hands.
* Full POV world regression passes after that guard change, including 33 GUI types,
  particles, head/hand presentation, screen effects, depth and native window checks.
  Native UI language switching and locale parity pass without new translation keys.
* No remaining Java caller references `EngineApi` or the removed empty world/terrain
  wrappers. All 112 client mixin entries resolve to distinct existing classes.

The native window check exercises painting, input routing and GL restoration, not
an exhaustive interactive drag/redock matrix. Shader verification covers the named
pack/version; it is not a guarantee for every third-party shader pack or Iris version.
