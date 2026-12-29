---
trigger: always_on
glob:
description: Part 2 of 2 of BBS CML 3.0 Engineering Standards — Greenfield architecture, Domain/Adapter separation, DRY, state management, and 3.0 standards.
---

# Feature Development Rules (Part 2/2) — Architecture Standards & Greenfield Principles

> [!IMPORTANT]
> **This is Part 2 of a 2-part engineering constitution for BBS CML EDITION 3.0.**
> - **Part 1**: `.agents/rules/feature-rules-protocol.md` — Planning protocol, AI agent behavior, and pre-implementation workflow.
> - **Part 2 (This document)**: `.agents/rules/feature-rules-architecture.md` — Architecture rules, centralization, state management, and 3.0 standards.
>
> **Both documents are mandatory and must be followed together for every code modification.**

---

## §1 — Domain / Adapter Separation (High-Level vs Low-Level)

The BBS CML 3.0 architecture strictly enforces a two-layer architectural boundary from day one:

### Domain Layer (High-Level — Engine-Agnostic)
- Contains data models, `Value` fields, timeline logic, keyframe interpolation, state machines, math algorithms, and command structures.
- **Rules**: Pure Java only. **Zero direct imports** from `net.minecraft.*`, `com.mojang.*`, `me.jellysquid.*`, or `net.irisshaders.*`.
- This layer must remain completely decoupled from game engine internals. **Design goal:** domain modules should be compilable and testable as pure Java (unit tests without Minecraft on the classpath) once a test suite exists. **Current repo state:** there is no automated test suite yet — primary verification remains `./gradlew runClient` (see `AGENTS.md`).

### Adapter Layer (Low-Level — Engine-Specific)
- Contains renderers, shaders, mixin hooks, `VertexConsumer` / `BufferBuilder` usage, `RenderSystem` calls, and Sodium/Iris integrations.
- **Rules**: All engine-specific and graphics calls must be isolated behind interfaces or adapter classes.

```java
/* WRONG — Domain logic directly coupled to Minecraft rendering API */
public class ColorMaskData
{
    public void apply(MatrixStack matrices, VertexConsumerProvider provider) { ... }
}

/* RIGHT — Domain defines pure data; Adapter executes low-level rendering */
public class ColorMaskData
{
    public ColorPassConfig buildPassConfig() { ... }  /* Pure data, no MC imports */
}

public class ColorMaskRenderer  /* Adapter layer handles OpenGL/Minecraft */
{
    public void execute(ColorPassConfig config, MatrixStack matrices, ...) { ... }
}
```

---

## §2 — Mandatory Centralization (DRY)

**If any logic or pattern appears in 2 or more places, extract it to a shared component.**

1. **Java Logic**: Common rendering pass sequences, matrix transformations, or uniform uploads must live in shared `*Helper`, `*Pipeline`, or `*Executor` classes. Never duplicate render sequences across renderers.
2. **GLSL Shaders**: Shared math, masking, and color operations must use includes (`#moj_import`) or shared utility files. Duplication across `.fsh` files is strictly prohibited.
3. **Search First**: Before creating any new helper, search existing utilities (`*Utils`, `*Helper`, `Draw`, and existing pipelines). Extend existing solutions instead of creating parallel helpers.

---

## §3 — State Management & Code Boundaries

### §3.1 — Zero Mutable Global State
- **Prohibited**: `public static` fields holding mutable rendering state, active colors, alpha multipliers, or flags (e.g., `BlockFormRenderer.color`).
- **Allowed**: `public static final` for immutable, compile-time constants only.
- **Rule**: All rendering parameters must travel explicitly via method arguments or scoped context objects (`RenderContext`, `DrawPassConfig`).

### §3.2 — Size and Responsibility Limits
- **Methods**: Maximum ~150 lines. Extract sub-routines with descriptive names.
- **Classes**: Soft limit of ~600–800 lines. Split multi-responsibility classes into focused components.
- **Shaders**: Avoid declaring unused uniforms (target ≤30 active uniforms per draw call).
- **God Objects**: Zero tolerance. Classes handling state, rendering, uniforms, and textures simultaneously must be decomposed.

### §3.3 — Persistence & Localization
- **Data Persistence**: All persistent form, clip, or replay data **must** use the `Value` system (`ValueFloat`, `ValueBoolean`, `ValueGroup`). Never use raw fields with manual NBT/JSON serialization.
- **UI Strings**: All developer-authored user-facing text must resolve through `UIKeys` / `IKey` and localization JSON files. Hardcoded labels, tooltips, messages, defaults, and English fallbacks (including literal `IKey.raw(...)`) are forbidden. Every added or changed key must exist and be meaningfully translated into every supported locale in the same change. Copying English into other locales, empty values, and placeholder translations do not satisfy this requirement. Review terminology, grammar, script, and placeholders for each target language; key parity alone does not prove translation quality. User-authored/imported text and non-display serialization identifiers remain literal data. See `AGENTS.md` for mandatory localization verification.

### §3.4 — Import Organization (Mandatory)
- **Strict Import Ordering**: Every modified or newly created Java file **must** have its imports formatted and ordered according to project standards.
- **Enforcement**: Always run `tools/target/release/bbs-tools organize-imports` (built from `tools/Cargo.toml`) on every code modification. Never commit unorganized or messy imports. If Rust (`cargo`/`rustc`) is not installed, ask the user whether they want you to install Rust or if they prefer to install it manually.

---

## §4 — Greenfield Reimplementation Principles (BBS CML 2.2 → BBS CML 3.0)

**BBS CML 3.0 is the direct continuation of BBS CML Edition**, advancing from version 2.2 to 3.0. The decision to write 3.0 from scratch is an engineering optimization to eliminate legacy technical debt, eliminate spaghetti code, and achieve maximum runtime efficiency while preserving the mod's identity.

To guide this greenfield rewrite, two reference codebases are defined:
1. **Functional Specification**: [BBS CML Edition 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION) (what features, math, and workflows exist).
2. **Structural Benchmark**: [BBS FS](https://github.com/Wemppy4/bbs-fs) (clean modular UI shell, finished extractions, and unified dock layout).

### §4.1 — Specification vs Clipboard
- **BBS CML 2.2 is a functional specification, NOT a clipboard**: Refer to the 2.2 repository to understand feature behavior, math formulas, and UX, but reimplement every subsystem in 3.0 using clean Domain/Adapter separation and orchestrator patterns.
- **Never copy-paste monoliths**: Bringing monolithic files (`UIFilmPanel`, monolithic renderers, etc.), inline layouts, or unmaintainable structures from 2.2 defeats the purpose of the 3.0 optimization rewrite.

### §4.2 — Structural Patterns to Enforce (from `code-organization.md`)
- **Panel = Orchestrator**: Panels wire collaborators (preview, recorder, list, properties) and manage mode/visibility. They do not own layout geometry.
- **Unified Dock Layout**: All editors share a single docking/layout system (inspired by BBS FS). No private splitters or tab implementations.
- **Renderers as Pipelines**: Renderers sequence lightweight pass classes rather than writing giant multi-hundred-line draw loops.
- **Pure Logic in Processors**: Gizmo drag math, keyframe sheet construction, and batch operations live in zero-UI processor/utility classes.

---

## §5 — Architecture Quick Checklist

Before any commit or PR:

- [ ] Domain logic has zero direct Minecraft/Fabric/Sodium/Iris imports.
- [ ] No duplicated render loops or shader routines across classes.
- [ ] No `public static` mutable variables used for passing state.
- [ ] All persistent data uses the `Value` system.
- [ ] All UI strings use `IKey` / `UIKeys`.
- [ ] Imports organized cleanly on every changed file (`tools/target/release/bbs-tools organize-imports`).
- [ ] Methods are under ~150 lines; classes under ~800 lines.
- [ ] No god-file or monolith copy-pasted from BBS CML 2.2.
- [ ] Layout uses the shared docking system without duplicate engines.