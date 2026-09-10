# BBS CML 3.0 — Code Organization & Structural Architecture

This document defines the structural patterns, architectural boundaries, and class responsibilities for **BBS CML EDITION 3.0**. 

BBS CML 3.0 is the direct continuation and ground-up rewrite of **BBS CML Edition** (evolving from version 2.2 to 3.0 for total optimization).

Code style formatting (`this.`, braces, `/* */`, generic diamond syntax) is governed by `CONTRIBUTING.md`. This document governs **software architecture, modularity, and maintainability**.

---

## 1. Core Architectural Principle

Treat large editors, controllers, and renderers as **Orchestrators**. 

Orchestrators wire panels, controllers, and pass pipelines together; they **never** own layout geometry math, vertex batching, sheet construction, or multi-hundred-line rendering logic.

In the BBS CML 2.2 lifecycle, classes gradually accumulated technical debt and became god objects (e.g., `UIFilmPanel` exceeding thousands of lines with inline layout math, or `BlockEffectOverlayUniforms` handling state, shaders, textures, and math simultaneously). BBS CML 3.0 eliminates god objects by strictly enforcing modular decomposition from day one.

---

## 2. Structural Patterns

### 2.1 Panel = Orchestrator

* **Single Responsibility**: An editor panel owns **visibility, mode, and orchestration** (what is active and how collaborators interact).
* **Collaborators in Dedicated Classes**: Subsystems live in focused classes/packages: preview viewport, transport/recorder, selection manager, properties panel, timeline controller, and context menus.
* **Layout Belongs in the Dock**: The constructor of an orchestrator wires its collaborators and mounts them into the unified docking system (`UIDockLayout`). It **never** implements manual splitters, drop-zone geometry, or floating panel coordinate math inline.

### 2.2 Shared Layout Once (Unified Dock)

* **Single Dock Subsystem**: A single, robust docking/layout subsystem serves the film editor, particle editor, model editor, and any future panels.
* **Zero Layout Duplication**: Never reimplement private splitters, floating containers, or tab stacks inside individual feature panels.
* **Modular Chrome**: Editor-specific chrome (e.g., timeline toolbar, status bar) lives in dedicated packages and mounts into the dock without forking layout geometry.

### 2.3 Pure Logic in Processors and Utilities

* **Zero-UI Processing**: Heavy computational, math, and batch operations live in zero-UI processor classes (e.g., `KeyframeSheetBuilder`, `GizmoDragHelper`, `ReplayBatchProcessor`), completely decoupled from widget trees.
* **Finished Extractions**: Utilities must have their call sites fully migrated. Creating a `*Utils` class while leaving old duplicate logic in the caller is strictly prohibited.
* **Domain Math**: Geometry calculations, bezier evaluations, and spatial transformations belong in pure Java domain packages.

### 2.4 Renderers as Pipelines of Passes

* **Coordinator Pattern**: Renderers (`ModelFormRenderer`, `BlockFormRenderer`, etc.) are thin coordinators that sequence named pass descriptors (e.g., base geometry pass, overlay mask pass, glow emission pass, soft opacity pass).
* **Isolated Passes**: Each pass encapsulates its specific blend mode, depth state, shader setup, and cleanup.
* **Iris / Sodium Compliance**: Deferrals, post-deferred queueing, and shadow passes are handled within the pass pipeline executor, keeping individual feature renderers clean and readable.

### 2.5 Domain Packages by Role

When a subsystem grows, organize by role rather than dumping all classes in a flat directory:
* `config/` — Configuration, values, and serializable options.
* `model/` — Domain data structures and value objects (pure Java).
* `runtime/` — Execution state machines and timeline controllers.
* `solver/` — Pure math algorithms, IK solvers, and interpolation.
* `io/` — Serialization, deserialization, and asset loading.
* `ui/` — Widgets, panels, and viewports.

### 2.6 Event-Driven Registration & Modularity

* **Event Bus**: All forms, clips, actions, and UI panels register through central event hooks (`RegisterFormsEvent`, client registration events, etc.).
* **Addon-Ready**: The internal architecture uses the exact same extension points documented in `docs/ADDONS.md`, ensuring internal features and third-party addons share a uniform API.
* **Feature Gates**: Incomplete or experimental subsystems must be guarded behind `BBSFeatures` flags until verified.

---

## 3. Size Heuristics & Class Boundaries

BBS CML 3.0 strictly enforces size limits to prevent the formation of god-files:

| Metric | Limit | Mandatory Action |
|---|---|---|
| Method length | ~150 LOC | Extract sub-routines with descriptive names. |
| Class length | ~600–800 LOC | Decompose into collaborating classes. |
| Responsibilities per class | 1 cohesive role | Split unrelated concerns (e.g., separate state from rendering). |
| Shader uniforms | ≤30 active per draw | Group uniforms or split specialized shader passes. |

*Exception*: Core framework engines (such as a unified dock layout engine or keyframe curve canvas) may legitimately reach ~800–1000 LOC if and only if their internal scope is singular and highly cohesive.

---

## 4. Relationship with BBS CML 2.2

| From BBS CML 2.2 | Relationship in BBS CML 3.0 |
|---|---|
| **Project Identity** | **Direct Continuation**: BBS CML 3.0 is the official continuation of **BBS CML Edition** (advancing from v2.2 to v3.0). The rewrite from scratch is an engineering decision to achieve total optimization without sacrificing identity. |
| **Product Behavior** | **Preserve as Specification**: Timeline controls, Actor Mode semantics, keyframe interpolation modes, toolbars, and export frame models define *what* the mod does for users. |
| **Addon & Event System** | **Preserve & Refine**: Retain event-driven registration and clean public API contracts. |
| **Old Monolith Code** | **DO NOT COPY**: Dumping 2.2 `UIFilmPanel`, monolithic renderers, or manual GL state managers into 3.0 is strictly prohibited. |
| **Decomposed Domain Logic** | **Port Cleanly**: Pure Java math, Molang parsers, and value definitions that follow Domain/Adapter separation can be adapted into 3.0 domain packages. |

---

## 5. Quick Verification Checklist

Before submitting code:
- [ ] Panel class is an orchestrator; layout math is delegated to the dock system.
- [ ] Non-UI logic lives in zero-UI processor/utility classes.
- [ ] Renderer logic is organized as composable pass executors.
- [ ] Class length is under ~800 LOC; methods are under ~150 LOC.
- [ ] No `public static` mutable variables are used for passing state.
- [ ] Domain logic has zero `net.minecraft.*` imports.