# BBS CML 3.0 — Code Organization & Structural Architecture

This document defines the structural patterns, architectural boundaries, and class responsibilities for **BBS CML EDITION 3.0**. 

BBS CML 3.0 is the direct continuation and ground-up rewrite of **BBS CML Edition** (advancing from version 2.2 to 3.0 for total optimization).

The structural patterns documented here are directly informed by lessons learned from comparing BBS CML with the modular architecture of the [BBS FS](https://github.com/Wemppy4/bbs-fs) fork.

Code style formatting (`this.`, braces, `/* */`, generic diamond syntax) is governed by `CONTRIBUTING.md`. This document governs **software architecture, modularity, and maintainability**.

---

## 1. Core Architectural Principle

Treat large editors, controllers, and renderers as **Orchestrators**. 

Orchestrators wire panels, controllers, and pass pipelines together; they **never** own layout geometry math, vertex batching, sheet construction, or multi-hundred-line rendering logic.

### Lessons from BBS FS

Comparing BBS CML 2.2 with [BBS FS](https://github.com/Wemppy4/bbs-fs) reveals why FS stays cleaner and easier to maintain:
1. **Finished Extractions**: FS stays smaller not only because it has fewer features, but because it **completes its extractions**. In CML 2.2, abstractions existed (`UIDockLayout`, `UIReplaysEditorUtils`, render utils) but were underused (e.g., film panel layout was still hardcoded inline; replay utils were barely called). In BBS CML 3.0, extractions are strictly finished and enforced.
2. **Unified Docking**: In FS, panels do not calculate their own splitters or windows; they mount into a shared dock system.
3. **Thin Coordinators**: Complex renderers and editors act purely as coordinators of decoupled sub-components.

BBS CML 3.0 takes this architectural elegance from FS while retaining the complete, rich feature set and product identity of CML Edition.

---

## 2. Structural Patterns

### 2.1 Panel = Orchestrator

* **Single Responsibility**: An editor panel owns **visibility, mode, and orchestration** (what is active and how collaborators interact).
* **Collaborators in Dedicated Classes**: Subsystems live in focused classes/packages: preview viewport, transport/recorder, selection manager, properties panel, timeline controller, and context menus.
* **Layout Belongs in the Dock**: The constructor of an orchestrator wires its collaborators and mounts them into the unified docking system (FS-inspired dock / layout tree; class names may differ from 2.2’s `UIDockLayout`). It **never** implements manual splitters, drop-zone geometry, or floating panel coordinate math inline.
* If a constructor only instantiates collaborators and mounts them into the dock, that is healthy. If it implements drop zones and mosaic math inline, extract immediately.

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
  * **Current (F7d landed):** no unified executor yet — capability/shadow/world gates live on `BBSRendering`; see [`iris-sodium-alignment-plan.md`](iris-sodium-alignment-plan.md) §I3. Introduce a shared executor only when Phase D has measured need.

### 2.5 Domain Packages by Role

When a subsystem grows, organize by role rather than dumping all classes in a flat directory (following the package shape seen in clean systems like FS under `cubic/ik/`):
* `config/` — Configuration, values, and serializable options.
* `model/` — Domain data structures and value objects (pure Java).
* `runtime/` — Execution state machines and timeline controllers.
* `solver/` — Pure math algorithms, IK solvers, and interpolation.
* `io/` — Serialization, deserialization, and asset loading.
* `ui/` — Widgets, panels, and viewports.

### 2.6 Event-Driven Registration & Modularity

* **Event Bus**: All forms, clips, actions, and UI panels register through central event hooks (`RegisterFormsEvent`, client registration events, etc.).
* **Addon-Ready**: Internal features and third-party addons should share the same extension points. Until 3.0 publishes its own addon guide, use [docs/ADDONS.md in BBS CML 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md) as the **functional** contract to reimplement (not code to paste).
* **Feature Gates**: Incomplete or experimental subsystems must be guarded behind feature flags until verified.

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

## 4. Balancing CML Features with FS Architecture

BBS CML 3.0 unites the **feature completeness of CML Edition** with the **architectural discipline of BBS FS**:

### What BBS CML 3.0 Keeps from CML 2.2
* **Full Product Capabilities**: Timeline toolbar, home/dashboard document tabs, cross-world film browser, rich clip types, and audio waveform displays.
* **Addon & Event Registration**: Extensible event/addon contracts — functional spec: [ADDONS.md in 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md).
* **Actor Mode Semantics**: Dual representation (recording/stub vs physical world actor) — [actor-mode.md in 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/actor-mode.md).
* **Timeline/FPS Model**: Sub-tick interpolation and export frame math — [FILM_FRAME_TIMELINE.md in 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/FILM_FRAME_TIMELINE.md).
* **Feature Gates**: Flags for safe in-progress development.

### What BBS CML 3.0 Adopts from BBS FS
* **Orchestrator Panel Pattern**: Splitting editor monoliths into small collaborators wired to a shared dock.
* **Unified Dock Layout**: Single docking subsystem shared across all editors.
* **Finished Extractions**: Dedicated zero-UI processor classes instead of cluttering UI panels.
* **Clean Package Partitioning**: Partitioning complex subsystems by role (`model`, `runtime`, `solver`, `ui`).

### What NOT to Copy Blindly from BBS FS
* ❌ **Do not drop CML product features**: FS has fewer features; never delete CML tools, clips, or UI features just to make code look artificially smaller.
* ❌ **Do not use sparse registration**: Do not adopt FS's hardcoded or thinner `BBSMod` registration if it degrades addon extensibility.
* ❌ **Do not replace CML systems wholesale without design**: Keep CML's proven algorithms (Actor Mode, limb opacity, custom timeline math) while rewriting their structural organization cleanly.

---

## 5. Quick Verification Checklist

Before submitting code:
- [ ] Panel class is an orchestrator; layout math is delegated to the dock system.
- [ ] Non-UI logic lives in zero-UI processor/utility classes.
- [ ] Renderer logic is organized as composable pass executors.
- [ ] Class length is under ~800 LOC; methods are under ~150 LOC.
- [ ] No `public static` mutable variables are used for passing state.
- [ ] Domain logic has zero `net.minecraft.*` imports.