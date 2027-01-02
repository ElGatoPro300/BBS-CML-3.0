# BBS CML 3.0 — Minecraft 26.4 RenderPearl / Vulkan Migration Plan

> **Branch:** `26.4-vulkan` (branched from `26.4` at `6ac9db4b8`, where OpenGL + Iris 1.12.4 already runs cleanly).
> **Strategy:** **Option 2 — Backend-agnostic RenderPearl API + stable Adapter facade** so a single codebase in `26.4+` runs on both **Vulkan** (MC 26.4 default) and **OpenGL** (MC 26.4 fallback), while keeping hierarchical merges (`1.21.1 -> ... -> 26.3 -> 26.4`) low-conflict.

> **Update (2026-12-21):** the strategy above is superseded on `26.4`: the OpenGL path was removed and only RenderPearl
> remains. `GlState` keeps its name and its `_method` names so merges from `26.3` stay simple, but it only holds
> thread-local overrides (native `CompareOp` and `BlendFunction`) that `RenderPearlDraw` turns into pipeline variants.
> A merge from `26.3` that brings raw GL calls has to be translated to these APIs.

---

## 1. Architectural Rationale

1. **RenderPearl API is backend-agnostic:** In Minecraft 26.4, `com.mojang.renderpearl.api.*` (`GpuDevice`, `CommandEncoder`, `RenderPass`, `GpuTexture`, `GpuTextureView`, `GpuSampler`, `GpuBuffer`, `RenderPipeline`) executes identically on both the Vulkan and OpenGL backends.
2. **Root cause of Vulkan incompatibility:** As of branch creation (`6ac9db4b8`), **227 files** in `src/client/java` directly import `org.lwjgl.opengl.*` or `com.mojang.renderpearl.backend.opengl.*`.
   - `forms/renderers`: 71 files
   - `effects/color`: 18 files
   - `ui/film`: 14 files
   - `cubic/render`: 10 files
   - `graphics/texture`: 10 files
   - `utils/iris`: 10 files
   - `ui/utils`: 7 files
   - `mixin/client`: 6 files (GL-only mixins)
   - `client/rendering` (5), `client/hud` (5), `film/pov` (4), `effects/glint` (4), `ui/framework` (3), `forms/structure` (3), `ui/windows` (3), plus `graphics/*` core adapters.
3. **Why not dual GL + Vulkan implementations?** Maintaining parallel OpenGL and Vulkan codepaths doubles bug surface and breaks hierarchical merges (fixes merged from `26.3` would only update the GL path and drift from Vulkan).
4. **How hierarchical merges stay clean:** Keep the high-level Adapter facade signatures stable (`RenderBackend`, `Texture`, `Framebuffer` / `OffscreenTarget`, `ImmediateDraw`, `ShaderDrawScope`, `PipelineVariants`) and eliminate direct `org.lwjgl.opengl.*` calls from consumer packages (`forms/renderers`, `effects/*`, `ui/*`, `cubic/render`, `film/pov`). That way, consumer files remain nearly identical across branches and merge conflicts stay isolated to the ~25–30 Adapter classes under `graphics/` and `utils/iris/`.
5. **Domain/Adapter compliance:** 100% of this migration is **Adapter layer** (`src/client/java`). Zero changes to `src/main/java` (Domain).

---

## 2. Core Design Rules for This Migration

1. **No direct LWJGL GL calls outside transitional OpenGL adapters:** Every migrated file must have zero `org.lwjgl.opengl.*` and zero `com.mojang.renderpearl.backend.opengl.*` imports.
2. **Immutable pipeline state instead of imperative GL toggles:** Replace `GlState._depthMask`, `_enableDepthTest`, `_depthFunc`, `_enableBlend`, `_blendFuncSeparate`, `_enableCull`, `_colorMask`, `_polygonOffset` with cached `RenderPipeline` permutations in `PipelineVariants` / `BbsRenderPipelines`.
3. **Resource ownership via RenderPearl handles:**
   - Textures own `GpuTexture` + `GpuTextureView` + `GpuSampler` (uploaded via `CommandEncoder.writeToTexture`, never `glGenTextures`/`glTexImage2D`).
   - Framebuffers/offscreen targets wrap `RenderTarget` / `TextureTarget` or explicit color+depth `GpuTexture` pairs (never `glGenFramebuffers`/`glBindFramebuffer`).
   - Pixel readback (`ScreenshotRecorder`, `VideoRecorder`, `PixelReadScope`, picking) uses `CommandEncoder.copyTextureToBuffer` + `GpuBuffer.map` (never `glReadPixels`).
4. **No OpenGL-only mixins after Wave V2:** Replace `GlCommandEncoderMixin`, `GlCommandEncoderAccessor`, `GlRenderPipelineMixin`, `GlProgramAccessor`, `GlGpuBufferAccessor` with backend-agnostic hooks (`FrontendRenderPass`, `RenderPipeline`).
5. **Per-wave verification:** Every wave must compile (`./gradlew build`), keep imports organized (`python tools/organize_imports.py`), and be manually tested in-game (`./gradlew runClient`) on **Vulkan** (and spot-checked on OpenGL).

---

## 3. Migration Waves & Status Tracker

### Wave V0 — Branch, Plan, Vulkan Diagnostics & Safe Guards
**Status:** `DONE`

- [x] Create `26.4-vulkan` branch from clean `26.4` (`6ac9db4b8`).
- [x] Document architecture plan in `docs/architecture/vulkan-renderpearl-migration-plan.md`.
- [x] Guard `NativeWindowFactory.create(...)` on non-OpenGL backends so detached windows fail gracefully via existing localized `UIMessageOverlayPanel` until Wave V5 restores them.
- [x] Add throttled once-per-callsite diagnostic logging in `GlState` when legacy GL state methods are invoked under Vulkan (`!isOpenGl()`).
- [x] Switch local `run/options.txt` back to `preferredGraphicsBackend:"default"` (Vulkan) for testing.
- [x] Verify `./gradlew runClient` launches in Vulkan and reaches the Main Menu cleanly with all BBS models loading (`VulkanDevice`).

---

### Wave V1 — Textures, Framebuffers & Pixel Readback on RenderPearl
**Status:** `DONE (Vulkan RenderPearl path complete)` *(Landed: `Texture` with `pixelsFromGpuTexture`/`uploadRawBytes`, `TextureFormat`, `GpuTextureRegistry` with vanilla `TextureHandle` support, `AdoptedTexture`, `TextureUploadState`, `Framebuffer` with MRT `getColorTextureViews`, `Renderbuffer`, `OffscreenTarget`, `OffscreenTextures`, `PixelReadScope`, `RenderPassState`, `ScreenshotRecorder`, `VideoRecorder` double-buffered `GpuBuffer`+`GpuFence` readback, `RtlAwtTextRenderer`)*

**Goal:** Eliminate `glGenTextures`, `glTexImage2D`, `glTexSubImage2D`, `glDeleteTextures`, `glGenFramebuffers`, `glBindFramebuffer`, `glReadPixels`, and `AdoptedGlTexture` casting to `GlDevice`/`GlTexture`.

**Target files:**
- `graphics/texture/Texture.java` — Back with `GpuTexture` + `GpuTextureView` + `GpuSampler`; upload via `CommandEncoder.writeToTexture(...)`; deprecate/remove raw `int id` exposure outside transitional shims.
- `graphics/texture/TextureFormat.java` — Map BBS formats to `GpuFormat` (`RGBA8_UNORM`, `R8_UNORM`, etc.).
- `graphics/texture/AnimatedTexture.java`, `AsyncTextureQueue.java`, `TextureManager.java`, `TextureUploadState.java`, `tween/TextureFrames.java`, `tween/TextureRuntimeSlots.java`, `tween/TextureUploadState.java`.
- `graphics/texture/AdoptedTexture.java` — Simplify drastically: when `Texture` already owns a `GpuTextureView` + `GpuSampler`, `TextureResources` can be created directly without `GlDevice` / `GlTexture` / `GlTextureView`!
- `graphics/Framebuffer.java`, `FramebufferPool.java`, `OffscreenTarget.java`, `OffscreenTextures.java`, `Renderbuffer.java`, `LayerTextures.java`.
- `graphics/PixelReadScope.java`, `utils/ScreenshotRecorder.java`, `utils/VideoRecorder.java` — Replace `glReadPixels` with `CommandEncoder.copyTextureToBuffer(...)`.

**Exit criteria:**
- Main menu, BBS resource/texture loading, UI icon/texture rendering, and offscreen target allocation run on Vulkan with zero GL texture/FBO calls.

---

### Wave V2 — Core Drawing Engine (`RenderPass` + `RenderPipeline`) & Mixin Cleanup
**Status:** `DONE (Vulkan RenderPearl path complete; GL fallback preserved until visual verification)` *(Landed: `RenderPearlDraw` with MRT `RenderPassDescriptor`/`RenderPassLayout`, `RenderPearlModelMesh`, `UniformRing` via `GpuBuffer.map`, `BBSUniforms` with `register(UniformBlock)` & null-program Vulkan updates, `BBSShaders` effect/outline/glint/mask pipelines, `ShaderDrawScope`, `ImmediateDraw`, `FullscreenPass`, `PipelineVariants` multi-target copying + `asTriangles/doubleSided`, `RenderBackend`, `DepthConvention`, `ModelVAO`, `BOBJModelVAO` + `BOBJGpuSkinning` guard, `ModelVAORenderer`, `CubicVAORenderer`; GL mixin deletion deferred until final visual parity verification on Vulkan)*

**Goal:** Eliminate `GL20.glUseProgram`, `GL11.glDrawElements`, `VertexArray` / `GlProgram` / `GlBuffer` backend casts, and OpenGL-only mixins.

**Target files:**
- `graphics/ImmediateDraw.java` — Replace raw GL VAO/VBO/program draw path with `CommandEncoder.createRenderPass(...)` + `RenderPass.setPipeline(...)` + vertex/index `GpuBuffer` uploads (using transient/ring buffers) + `RenderPass.drawIndexed(...)`.
- `graphics/ShaderDrawScope.java` — Convert from imperative GL program/uniform/texture-unit binding into a scoped `RenderPass` / `DrawContext` builder passing `GpuTextureView` + `GpuSampler` + `DynamicTransforms` / `BBSUniforms` slices.
- `graphics/FullscreenPass.java`, `graphics/Draw.java`, `graphics/RenderBackend.java`, `graphics/RenderPassState.java`, `graphics/DepthConvention.java`.
- `graphics/ProgramBindings.java` — Remove SPIR-V OpenGL reflection workaround (RenderPearl `RenderPass.setUniform("Sampler0", ...)` handles bindings natively on both Vulkan and OpenGL).
- `graphics/uniform/BBSUniforms.java`, `graphics/uniform/UniformRing.java` — Verify pure `GpuBuffer` / `CommandEncoder.writeToBuffer` usage (zero GL calls).
- `graphics/PipelineVariants.java` & `graphics/BbsRenderPipelines.java` — Expand cached immutable pipeline variants (cull/double-sided, depth test/write, color mask, blend modes, polygon offset) so consumers never need imperative GL state calls.
- **OpenGL-only mixins to remove/replace:**
  - `GlCommandEncoderMixin.java` (double-sided cull & glint blend -> handle via `PipelineVariants` / `FrontendRenderPassMixin`)
  - `GlCommandEncoderAccessor.java` (delete)
  - `GlRenderPipelineMixin.java` (shadow caster uniform -> handle via `BBSUniforms` / Iris Vulkan hook in V4)
  - `GlProgramAccessor.java` (delete)
  - `GlGpuBufferAccessor.java` (delete)
  - `GlState.java` (shrink to transitional no-op/guard and eventually remove once V5 completes)
  - Remove `com/mojang/renderpearl/backend/opengl/*` entries from `src/main/resources/bbs.accesswidener`.

**Exit criteria:**
- Flat world renders basic BBS cubic/OBJ/FBX models, BBS dashboard, and 2D UI in **Vulkan vanilla (shaders OFF)** without crashing.

---

### Wave V3 — Consumer Subsystems Cleanup (Zero Direct GL)
**Status:** `DONE (Vulkan RenderPearl path complete — 0 unguarded GL calls in repo)` *(Landed: `client/rendering/*`, `effects/color/*`, `effects/glint/*`, `forms/renderers/*` including `FluidFormRenderer` & all 23 `forms/renderers/outline/*` classes, `cubic/render/*`, `client/hud/*`, `film/pov/depth/*`, `ui/utils/*` including `StencilFormFramebuffer`, `ScreenshotRecorder`, `VideoRecorder`, `RtlAwtTextRenderer`, and all 7 film post-process effects in `ui/film/effects/*` + `PostProcessPipelines` + `#version 330` `std140` `.fsh` shaders)*

**Goal:** Remove all remaining `org.lwjgl.opengl.*` and `GlState.*` calls from render consumers so they talk exclusively through the Wave V1–V2 Adapter facade.

**Subsystems (can be landed in sub-commits per subsystem):**
1. **3D Forms & Models:** `forms/renderers/*` (71 files), `cubic/render/*` (10 files), `forms/structure/*` (3 files), `forms/CustomVertexConsumerProvider.java`, `client/render/FormRenderCommands.java`.
2. **Effects:** `effects/color/*` (18 files — color mask, glow, emissive), `effects/glint/*` (4 files), `client/rendering/*` (5 files — stencil, soft transparency, shadow casters).
3. **UI, Film & HUD:** `ui/film/*` (14 files), `ui/utils/*` (7 files — `StencilFormFramebuffer`, `Batcher2D`, icons), `ui/framework/*` (3 files), `client/hud/*` (5 files), `film/pov/*` (4 files).

**Exit criteria:**
- `grep` for `org.lwjgl.opengl` and `backend.opengl` returns **0 matches** outside `utils/iris` and `ui/windows` / `graphics/window`.
- All forms, effects (outline, color mask, glow, glint, trails, fluids, structures), POV, and secondary camera work cleanly in **Vulkan vanilla** and **OpenGL vanilla**.

---

### Wave V4 — Iris 1.12.4 Compatibility on Vulkan (and OpenGL)
**Status:** `PARTIAL / VULKAN-SAFE` *(Landed: `IrisDepthBridge` Vulkan `TextureHandle` registration & RenderPearl `copyTextureToTexture`, `IrisRawTexture` `getHandle`, `IrisShaderBridge.bindSampler` guard, `EffectsDepthCapture` Iris scene depth wiring. Pending: in-game Vulkan + Iris shaderpack verification and full `ExtendedShader` `RenderPass` integration if needed under Vulkan shaders)*

**Goal:** Migrate `utils/iris/*` (10 files) off OpenGL-only `GlShaderBindings.bind()` / `GL30.glBindFramebuffer` onto Iris 1.12's RenderPearl-native `ExtendedShader` + `RenderPass` execution model.

**Target files:**
- `utils/iris/IrisShaderBridge.java` — Replace manual `GlShaderBindings.bind()` + GL FBO binding with Iris 1.12's pipeline override / `RenderPass` flow (`ExtendedShader` over `RenderPipeline` + `RenderPass`).
- `utils/iris/IrisTextureBridge.java`, `IrisRawTexture.java`, `IrisTextureWrapper.java`, `IrisPbrConstLoader.java`, `IrisExternalResources.java` — Register BBS `GpuTexture` / `TextureHandle` directly with `TextureTracker` and `PBRTextureManager` without `int glId` lookup or `GlTexture` casts.
- `utils/iris/IrisDepthBridge.java` — Ensure depth copy uses pure RenderPearl `CommandEncoder.copyTextureToTexture` without GL FBO blit fallbacks.
- `utils/iris/IrisTextProgram.java`, `IrisUtils.java`, `MaterialUniformScope.java`.
- Verify `ShaderCurves` + `RealtimeSettingsMixin` + `JcppProcessorMixin` / `PackPatch` under Iris 1.12.4 Vulkan.

**Exit criteria:**
- Complementary Reimagined (+ IRL-CAL) runs cleanly in **Vulkan** and **OpenGL** with models, PBR, shadows, hand POV, secondary camera, and shader curves working.

---

### Wave V5 — Detached Native Windows (`ui/windows` & `graphics/window`) on Vulkan
**Status:** `DONE (Implemented via RenderPearl GpuSurface; pending in-game test)` *(Landed: `NativeWindowSurface.gpuSurface()`, `NativeWindowFactory` shared `SdlSurface` + `VulkanSurface` creating `SDL_WINDOW_VULKAN` + `RenderSystem.getDevice().createSurface(...)`, `DetachedWindowRenderer` & `DetachedWindowPresenter` presenting directly via `GpuSurface.configure`/`acquireNextTexture`/`blitFromTexture`/`present` on Vulkan while keeping the OpenGL fallback)*

**Goal:** Restore detached editor windows (`DetachedWindow`, `DetachedWindowPresenter`, `DetachedWindowRenderer`, `NativeWindowFactory`, `NativeWindowSurface`) on Vulkan without relying on `SDL_GL_CreateContext` / `SDL_GL_SHARE_WITH_CURRENT_CONTEXT`.

**Approach to investigate in Wave V5:**
- Inspect RenderPearl's Vulkan backend (`VkDevice` / `VkSwapchain` / `VkCommandEncoder` / `presentTexture`) and SDL3 Vulkan surface creation (`SDLVulkan.SDL_Vulkan_CreateSurface`) in MC 26.4 JARs.
- Option A: Create secondary `VkSurfaceKHR` + `VkSwapchainKHR` via SDL3 + RenderPearl's Vulkan device to present offscreen `GpuTexture` directly into the detached SDL window.
- Option B: If RenderPearl exposes a secondary window/surface presenter API directly, reuse it.
- Keep `DetachedWindowManager` and dock session logic completely untouched; swap only the `NativeWindowFactory` / `NativeWindowSurface` / `DetachedWindowPresenter` adapter.

**Exit criteria:**
- Detaching and re-docking editor panels (preview, timeline, free camera) works smoothly on **Vulkan** and **OpenGL**.
- Zero `org.lwjgl.opengl.*` or `backend.opengl.*` imports remain in the entire `26.4` client codebase.

---

## 4. Handoff / Resumption Notes (For Future Sessions)

- Always check `git branch --show-current` is `26.4-vulkan` before making edits.
- Check `run/options.txt` line 16: `preferredGraphicsBackend:"default"` tests **Vulkan**; `"opengl"` tests **OpenGL** fallback.
- Quick progress metric command (Windows PowerShell):
  ```powershell
  (Get-ChildItem -Path 'src\client\java' -Recurse -Filter '*.java' | Select-String -Pattern 'import org\.lwjgl\.opengl\.|import com\.mojang\.renderpearl\.backend\.opengl\.' | Select-Object -ExpandProperty Path -Unique).Count
  ```
  Target at completion of Wave V5: **0**.
- After every code change, run `python tools/organize_imports.py <files>` and `.\gradlew.bat compileClientJava --console=plain` (or `.\gradlew.bat build --console=plain` at wave boundaries).
