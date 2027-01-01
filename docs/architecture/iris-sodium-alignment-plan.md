# Iris / Sodium — alignment plan (F7d / Phase D kickoff)

> **Purpose:** Roadmap to bring **Iris/Sodium adapter bridges, shadow-pass compliance, and shader-curve state** into clearer BBS CML 3.0 Adapter boundaries, as **F7d** of the film-shell track and the start of bootstrap **Phase D**.
>
> **Not in scope (first landings):** Full FPS profiling project; rewrite of `ModelFormRenderer` / VAO paths; new visual features. No `PROJECT-STRUCTURE` Iris entry until the developer asks.

**Normative references:** FEATURE-RULES Part 1–2 (esp. zero exposed mutable globals, Domain/Adapter), [`code-organization.md`](code-organization.md) (Iris/Sodium compliance note), [`bbs-3.0-bootstrap-plan.md`](bbs-3.0-bootstrap-plan.md) Phase D, [`film-shell.md`](film-shell.md).

**Prerequisite:** Film shell F0–F6 + F7a/F7b/F7c landed. Existing packages: `utils.iris.*`, `mixin.client.iris.*`, `utils.sodium.*`, `BBSRendering` Iris gates.

---

## 1. Goal

Keep **shader-pack curves, PBR texture wrappers, shadow skips, and Sodium vertex helpers** while restructuring so that:

1. Client code prefers **`BBSRendering`** as the Iris capability gate (`isIrisShadersEnabled`, `isIrisShadowPass`, uniforms/tangents/texture track).
2. Shader-curve runtime state is not a bare `public static` map.
3. Shadow / form render gates stay explicit and smoke-tested ON+OFF.
4. Later waves can add pass-pipeline notes / FPS without growing god-files.

**Non-goals:** Domain imports of Iris; copying 2.2 monoliths; full Phase D FPS deliverable in I0–I3 (executor deferred — see §I3).

---

## 2. Current gap summary (I0 inventory)

| Area | Status | Target |
|------|--------|--------|
| Mod presence gate | `BBSRendering` static `iris` + thin delegates to `IrisUtils` | Keep as **sole** gate for most call sites |
| `IrisUtils` | ~271 LOC; pack options, language map, uniforms, tangents, texture track | Adapter OK; peel only if >~800 or mixed UI |
| `ShaderCurves` | ~275 LOC; private registry + accessors | **I1 Done** |
| Mixins (`mixin.client.iris.*`) | Pack load reset, Jcpp source process, custom uniforms, UI sliders | Keep thin; document in inventory |
| Shadow | `FormRenderer` → `BBSRendering.shouldSkipFormInShadowPass` | **I2 Done** |
| Model world shader | `ModelFormRenderer` → `useIrisWorldEntityShader` | **I2 Done** |
| Pass pipeline executor | Target in `code-organization.md` §2.4; **deferred** (I3 notes) | Build only with FPS evidence |
| Sodium | `SodiumUtils`, buffer/color mixins, `RecolorVertexSodiumConsumer` | Leave unless bug-driven |

### I0 call-site clusters

| Cluster | Examples | Wave |
|---------|----------|------|
| Capability gate | `BBSRendering.isIris*`, form/VAO shader choice | Keep / document I1 |
| Curves parse + uniforms | `JcppProcessorMixin` → `processSource`; `CustomUniformsBuilderMixin` → `addUniforms` | I1 state API |
| Curves consumers | `UICurveClip`, `CurveClientClip`, `QueueMap` | I1 accessors |
| Shadow | `FormRenderer` | I2 |
| Texture / PBR | `IrisTextureWrapper*`, `trackTexture` | Later if needed |

---

## 3. Alignment waves

```mermaid
graph TD
    I0["I0: Guardrails & inventory"] --> I1["I1: Facade / curves state hygiene"]
    I1 --> I2["I2: Shadow & form gates"]
    I2 --> I3["I3: Optional FPS / pass notes"]
    I3 --> I4["I4: Docs optional"]
```

### Wave I0 — Guardrails & inventory

- Freeze new Iris feature logic into scattered call sites without going through `BBSRendering` / `utils.iris` (bugfixes OK).
- Written inventory (this file).

**DoD:** Inventory + status table; no behavior change required alone.

### Wave I1 — Facade / curves state hygiene (**first landing**)

- Make `ShaderCurves` variable registry **private**; expose `getVariable`, `getVariables` (unmodifiable view), keep `reset` / `addUniforms` / `processSource`.
- Update consumers (`UICurveClip`, `CurveClientClip`, `QueueMap`).
- Document on `BBSRendering` that Iris capability checks belong there.
- Do **not** rewrite form/VAO renderers.

**DoD:** No `public static` mutable map on `ShaderCurves`; `./gradlew compileClientJava` clean.

### Wave I2 — Shadow & form gates

- Centralize form shadow skip and Iris world entity-shader choice on `BBSRendering`.
- Wire `FormRenderer` + `ModelFormRenderer` (×3) through those helpers.
- Leave Trail/Particle/Billboard early-outs unchanged (different semantics).
- Land shaders ON/OFF smoke checklist (below).

**DoD:** Helpers live on `BBSRendering`; form/model call sites use them; smoke checklist written; `./gradlew compileClientJava` clean.

#### Smoke checklist (I2)

`./gradlew runClient`:

| Case | Expect |
|------|--------|
| Shaders OFF | Forms render in world/UI; film preview OK |
| Iris ON, form `shaderShadow` ON | Form appears in shadow map |
| Iris ON, form `shaderShadow` OFF | Form skipped in shadow; still draws in main pass |
| Iris ON, world model with VAO | Entity translucent path when world+Iris |
| Iris ON, film preview / curve clip pick | No regression vs I1 |
| Trail / particles | Still skip or special-case shadow as before |

### Wave I3 — Optional FPS / pass notes (**landed as notes; no executor code**)

**Defaults chosen:** document hot paths + Phase D deferrals; **do not** invent a `PassPipelineExecutor` until profiling shows a real need.

#### Current gate surface (after I1–I2)

| Gate | API | Used for |
|------|-----|----------|
| Pack active | `BBSRendering.isIrisShadersEnabled()` | VAO / billboard / extruded / models |
| Shadow pass | `BBSRendering.isIrisShadowPass()` | Film/camera mixins, particles, trails |
| Form shadow flag | `BBSRendering.shouldSkipFormInShadowPass(boolean)` | `FormRenderer` |
| World entity shader | `BBSRendering.useIrisWorldEntityShader(boolean)` | `ModelFormRenderer` |
| Curves registry | `ShaderCurves.getVariable` / `getVariables` | Clips + uniforms |

Feature code should keep calling these instead of Iris APIs directly.

#### Hot paths (manual FPS focus later)

| Path | Why it matters | Notes |
|------|----------------|-------|
| `ModelFormRenderer` + VAO | Per-entity world draws with Iris | Entity shader vs `BBSPrograms.getModel` already gated |
| `BOBJModelVAO` / `ModelVAO` | Geometry upload / draw | Iris-aware bind paths |
| `FormRenderer` body parts | Recursive draws + stencil | Shadow skip at root |
| Film `renderInWorld` / preview | Extra passes while editing | Skip heavy UI work on shadow (`UIFilmPanel`) |
| `ShaderCurves.processSource` | Pack load time | Not per-frame |

#### Pass pipeline executor (target vs now)

[`code-organization.md`](code-organization.md) §2.4 describes renderers as coordinators of named passes with Iris/Sodium handled in a **pass pipeline executor**.

**Now:** no unified executor class; compliance is via `BBSRendering` gates + per-renderer early returns.

**Update:** the soft (translucent) queue and the post-composite (No shading) queue now exist as `client.rendering.soft` (see [soft-transparency-iris-improvements-blueprint.md](soft-transparency-iris-improvements-blueprint.md)); they are queues with a scheduler, not a general pass executor, so the deferral below still stands.

**Defer:** introducing `PassPipelineExecutor` (or similar) until Phase D has measured FPS evidence and a concrete multi-pass form feature that needs shared deferral/post-deferred queueing. Building it empty would be architecture theater.

#### Manual profiling checklist (when chasing FPS)

1. `./gradlew runClient` with Iris ON and a heavy film (many model forms).
2. Compare shaders OFF vs ON on the same scene (same camera).
3. Toggle form `shaderShadow` and confirm shadow cost changes.
4. Use Iris / Spark (or equivalent) only when investigating a user-reported stall — capture notes under a future Phase D PR, not here.

#### Sodium

Leave `utils.sodium` + vertex mixins as-is unless a concrete color/buffer bug appears. No F7d coupling change in I3.

**DoD:** Notes above landed; no new executor type; `compileClientJava` not required for docs-only (run if any code touched — none).

### Wave I4 — Docs optional

- Extend [`film-shell.md`](film-shell.md) / README with F7d outcomes.
- Mark F7d closed on [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md).
- **PROJECT-STRUCTURE** entry only if developer asks.

**DoD:** Status tables + shell deep-dive reflect I1–I3; no code change required. **Met** (I4 landed with this close-out).

---

## 4. Per-wave DoD (common)

- [ ] Phase 0–2 for non-trivial PRs (unless developer skips planning).
- [ ] Smoke with shaders OFF and Iris ON when render paths change.
- [ ] No gradle config edits; no god-file paste from 2.2.
- [ ] Prefer extending `BBSRendering` / `utils.iris` over parallel Iris helpers.
- [ ] Domain layer: zero Iris/Sodium imports.

---

## 5. Suggested PR slicing

| PR | Wave | Notes |
|----|------|-------|
| PR-I0/I1 | I0 + I1 | Plan + curves encapsulation |
| PR-I2 | I2 | Shadow audit |
| PR-I3 | I3 | Optional |
| PR-I4 | I4 | Docs |
| PR-D0/D1 | D0 + D1 | Phase D plan + recolor ThreadLocal |
| PR-D2 | D2 | ModelForm peel + IrisVertexAttributes |
| PR-D3 | D3 | MobPoseRenderContext + ParticleManager revision |
| PR-D4 | D4 | ThreadLocal RenderLayer hijack + try/finally |
| PR-D5 | D5 | MorphRenderer film hidePlayer accessors |
| PR-D7 | D7 | Docs: hygiene checklist close-out (D6 skipped) |

---

## 6. Status (F7d kickoff)

| Wave | Status |
|------|--------|
| I0 Inventory | Done (with I1) |
| I1 Facade / curves state | Done (`ShaderCurves` private registry + accessors; `BBSRendering` gate javadoc) |
| I2 Shadow & form gates | Done (`shouldSkipFormInShadowPass` / `useIrisWorldEntityShader`; Form + ModelForm wired; smoke checklist) |
| I3 Optional FPS / pass notes | Done (hot-path + deferral notes; **no** PassPipelineExecutor code) |
| I4 Docs optional | Done (plans + `film-shell.md` / README; no PROJECT-STRUCTURE Iris map entry unless asked) |

Update this table when waves merge.

---

## 7. Phase D waves (post-F7d)

Bootstrap **Phase D** continues after F7d. **Hygiene track (D0–D7):** closed — see wave table. Do **not** invent an empty `PassPipelineExecutor` until measured FPS need (§I3). No PROJECT-STRUCTURE Iris map entry unless the developer asks.

### Gate audit rule

- New Iris **capability** checks → `BBSRendering.isIris*` / helpers only.
- New Iris **API** imports → `utils.iris` or `mixin.client.iris` only (plus existing thin Sodium mixins / `utils.sodium`).
- Feature renderers must not import `net.irisshaders.*` directly.

### Wave table

| Wave | Goal | Status |
|------|------|--------|
| **D0** | Document Phase D waves + gate audit (this section) | Done |
| **D1** | Drop `RecolorVertexConsumer` / `BlockFormRenderer.color` public static mutable tint channels; Iris/Sodium mixins read `ThreadLocal` active color | Done |
| **D2** | Peel `ModelFormRenderer` world vs UI; move `Attributes` Iris attribute indices behind `utils.iris` | Done |
| **D3** | Mob pose pass state (`MobPoseRenderContext`) + particle scheme revision on `ParticleManager` | Done |
| **D4** | `CustomVertexConsumerProvider` layer hijack → ThreadLocal + try/finally at writers | Done |
| **D5** | Encapsulate `MorphRenderer` film `hidePlayer` session flag | Done |
| **D6** | Peel `BBSRendering` frame flags (`canRender` / `renderingWorld` / …) | **Skipped** (bug-driven only; no issues after D0–D5 smoke) |
| **D7** | Short visual-parity + light memory checklist (docs close-out; no new abstractions) | Done (developer smoke OK) |

**Phase D hygiene (forms/film render globals):** **Done** — D0–D5 landed; D6 skipped; D7 checklist closed. Bootstrap Phase D items that remain evidence-driven (`PassPipelineExecutor`, heavy FPS profiling, full memory project) stay deferred below.

### D1 detail

**Problem:** `RecolorVertexConsumer.newColor` and `BlockFormRenderer.color` are cross-draw mutable globals (FEATURE-RULES Part 2 §3.1). Iris `EntityVertexMixin` and Sodium `ColorAttributeMixin` tint via that static.

**Approach:** `RecolorVertexConsumer` owns a `ThreadLocal<Color>` (`setActiveColor` / `getActiveColor` / `clearActiveColor`). Ctors set active color; `CustomVertexConsumerProvider.setSubstitute(null)` clears. Mixins read `getActiveColor()`. Item/Block forms use method-local `Color` for context×form tint.

**D1 smoke DoD:**

1. `./gradlew compileClientJava`
2. Shaders OFF — Item / Block / Model forms with non-white color tint OK
3. Iris ON — same tints; `shaderShadow` ON/OFF still behaves
4. Sodium ON (if present) — item/block recolor path OK
5. Film preview open — no tint bleed across forms

### D2 detail

**Approach:** `forms/renderers/model/` collaborators — `ModelFormDrawPipeline`, `ModelFormUiPreview`, `ModelFormWorldDraw`. `ModelFormRenderer` keeps animator/pose/bones/`collectMatrices`. Iris GL slots 8–9 live in `utils.iris.IrisVertexAttributes`; `Attributes` is vanilla-only.

**D2 smoke DoD:**

1. `./gradlew compileClientJava`
2. Shaders OFF — model in UI panel + world + film preview
3. Iris ON — VAO models / entity shader path
4. First-person arm (`renderArm`)
5. Body parts + items/armor in UI and world

### D3 detail

**Mob:** `MobPoseRenderContext` ThreadLocal for pose / overlay / part-transform cache; `MobFormRenderer.render3D` uses `enter`/`exit` (try/finally). `LivingEntityRendererMixin` reads the context. `parts` memo stays on `MobFormRenderer` (shared reflection cache, not per-draw).

**Particles:** `ParticleManager.markDirty()` / `getRevision()`; `UIParticleSchemePanel.forceSave` calls `markDirty()`; `ParticleFormRenderer` drops `public static lastUpdate`.

**D3 smoke DoD:**

1. `./gradlew compileClientJava`
2. Mob world pose + overlay; two mob forms same frame — no pose bleed
3. Mob UI / film preview — no regression (UI still does not push pose into mixin)
4. Player slim/wide mob forms
5. Particle scheme save → live particle form reloads emitter
6. Iris ON + OFF — mob + particle OK

### D4 detail

**Problem:** `CustomVertexConsumerProvider.runnables` was a process-wide `Consumer<RenderLayer>` read by `RenderLayerMixin`; a missed `clearRunnables()` (or exception) could leave blend/picker/texture hooks for later draws.

**Approach:** ThreadLocal `RUNNABLES` (`hijackVertexFormat` / `drawLayer` / `clearRunnables`). Writers wrap hijack→draw in try/finally: Block, Item, Label, Mob (UI + 3D), `ModelFormDrawPipeline` armor/items.

**D4 smoke DoD:**

1. `./gradlew compileClientJava`
2. Shaders OFF — Block / Item / Label / Mob / Model in UI + world + film
3. Iris ON — same; picking on block/item/mob
4. Two mob forms same frame — no texture/shader bleed
5. Open film, edit forms, close — no stale blend/shader on next world draw

### D5 detail

**Problem:** `MorphRenderer.hidePlayer` was a public static mutable session flag (FEATURE-RULES §3.1).

**Approach:** private `hidePlayerForFilm` + `setHidePlayerForFilm` / `isHidePlayerForFilm`. `FilmLifecycleController` appear/close/disappear call the setter. `renderPlayer` skip semantics unchanged.

**D5 smoke DoD:**

1. `./gradlew compileClientJava`
2. Open film with non-player mob morph — vanilla player body skipped
3. Player morph / no morph — vanilla body still renders as before
4. Close / disappear film — hide flag cleared
5. Iris ON + OFF — same morph hide behavior

### D6 — skipped

**Intent (if ever needed):** encapsulate or narrow `BBSRendering` public frame gates (`canRender`, `renderingWorld`, `lastAction`, captured model blocks, etc.).

**Decision:** Skip. Those flags are intentional frame/export lifecycle state. No bug or crash observed after D0–D5 in-game smoke. Reopen only if a concrete bleed/race appears.

### D7 detail — hygiene close-out checklist

**Purpose:** Close Phase D **hygiene** with a short manual parity/memory pass. No `PassPipelineExecutor`, no new helpers, no speculative caches.

**Visual parity (shaders OFF and Iris ON where noted):**

1. Film — open / play / scrub; preview vs player view
2. Forms — Model / Mob / Item / Block / Label / Particle in UI list + world
3. Film morph — non-player mob morph hides vanilla body (D5); player/no morph OK; close clears flag
4. Form `shaderShadow` ON/OFF under Iris
5. Category card `+N` overflow (including mob-only cards)
6. Particle scheme save in dashboard → live particle form reloads emitter

**Light memory / session hygiene:**

1. Open/close film panel several times — no obvious stutter climb or sticky GL/hijack state
2. Scene with many forms — leave film/home — no obvious leak symptom (subjective; Spark only if something feels wrong)

**Outcome (this close-out):** Developer ran the mod after D0–D5; no errors, crashes, or inconsistencies reported. Checklist treated as **met**; Phase D hygiene closed.

### Deferred (beyond hygiene — unchanged from §I3)

- `PassPipelineExecutor` / unified pass coordinator
- Full FPS profiling project
- PROJECT-STRUCTURE Iris feature map entry

---

## 8. Agent / contributor workflow

1. Read this file + [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md) §F7d + FEATURE-RULES Part 1–2.
2. Confirm which **I-wave** or **D-wave** is in scope.
3. Run Phase 0–2 before coding.
4. Do not add PROJECT-STRUCTURE Iris entry unless asked.

---

## Related

- Film shell plan: [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md)
- Film shell deep-dive: [`film-shell.md`](film-shell.md)
- Bootstrap Phase D: [`bbs-3.0-bootstrap-plan.md`](bbs-3.0-bootstrap-plan.md)
- Structure: [`code-organization.md`](code-organization.md)
