# BBS CML 3.0 — Architecture Bootstrap & Implementation Plan

> [!NOTE]
> **Project Lineage:** This repository is the official home of **BBS CML EDITION 3.0**. It represents the direct generation upgrade and continuation of **BBS CML Edition** (advancing from version 2.2 to 3.0).
> The decision to rewrite the codebase from scratch was made specifically to achieve total system optimization, eliminate technical debt/god objects accumulated across the 2.x lifecycle, and enforce clean Domain/Adapter separation.
>
> **Architectural Synthesis:** BBS CML 3.0 unites the **rich product feature set of BBS CML Edition** with the **clean, modular UI architecture inspired by the [BBS FS](https://github.com/Wemppy4/bbs-fs) fork**.

This document establishes the strategic roadmap, dependency order, and definition of done for the **BBS CML 3.0 greenfield rewrite**.

**Companion Documents:**

- [`code-organization.md`](code-organization.md) — Structural design patterns, orchestrators, dock layout, pass pipelines, and lessons from BBS FS.
- [`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md) — Wave plan to align the post-`9d8dabc` dashboard / CML UI shell with 3.0 rules.
- [`film-shell-alignment-plan.md`](film-shell-alignment-plan.md) — Wave plan to thin `UIFilmPanel` into an orchestrator (post shell alignment).
- [`README.md`](README.md) — Index of architecture docs and links to 2.2 functional specs.
- `.cursor/rules/PROJECT-STRUCTURE.mdc` (or `.agents/rules/project-structure.md`) — Short feature map (populated over time when the developer asks).
- `.cursor/rules/FEATURE-RULES-PROTOCOL.mdc` (or `.agents/rules/feature-rules-protocol.md`) — Mandatory pre-implementation planning protocol.
- `.cursor/rules/FEATURE-RULES-ARCHITECTURE.mdc` (or `.agents/rules/feature-rules-architecture.md`) — Greenfield architecture standards and Domain/Adapter separation.

---

## 1. The 4-Phase Bootstrap Roadmap

Building BBS CML 3.0 follows a strict dependency order. Subsystems in later phases must not be built before earlier foundational phases are stable.

```mermaid
graph TD
    A["Phase A: Shell & Core Foundation"] --> B["Phase B: Domain Infrastructure"]
    B --> C["Phase C: Feature Reimplementation"]
    C --> D["Phase D: Hardening & Performance"]
```

| Phase | Core Objective | What is NOT in Scope |
|---|---|---|
| **Phase A: Shell & Core Foundation** | Clean UI framework, unified dock/layout engine (FS-inspired), panel orchestrator base, event bus, theme/localization hooks. | High-level feature parity with 2.2 (clips, complex forms). |
| **Phase B: Domain Infrastructure** | Pure Java Value system, timeline models, keyframe interpolation, command bus, undo/redo, file I/O. | Minecraft rendering passes, GL state. |
| **Phase C: Feature Reimplementation** | Reimplementing core features (Clips, Forms, Replays, Actor Mode) decomposed into 3.0 patterns. | Copy-pasting old monolithic 2.2 classes. |
| **Phase D: Hardening & Performance** | Iris/Sodium shader pipelines, shadow pass compliance, memory optimization, visual parity sweep. | Introducing new unverified features. |

**North Star:** The 3.0 codebase must remain clean, modular, and maintainable **as features are added**, not just when the repository is empty.

---

## 2. Sources of Truth & Architectural Benchmarks

When designing or implementing subsystems in BBS CML 3.0:

| Source | Role |
|---|---|
| **BBS CML 3.0 Repository** | The target architecture, clean code standards, and single source of truth for implementation. This project is the official 3.0 repository. |
| **BBS CML 2.2** | **Functional Specification ONLY**: Reference for product behavior, user experience, math formulas, and feature completeness. Source repository at: `https://github.com/ElGatoPro300/BBS-CML-EDITION` |
| **BBS FS Fork** | **Structural & Modularity Benchmark**: Architectural reference for clean UI shell design, unified dock layout, and finished extractions (`https://github.com/Wemppy4/bbs-fs`). |
| [`code-organization.md`](code-organization.md) | Blueprint for class structure (Orchestrators, Dock, Passes, Processors, and comparison with FS). |
| `PROJECT-STRUCTURE` | Short feature map (`.cursor/rules/PROJECT-STRUCTURE.mdc` / `.agents/rules/project-structure.md`); populated over time when documenting landed subsystems. |
| `FEATURE-RULES-*` | Mandatory engineering constitution (Plan before code, Domain/Adapter separation, DRY, limits). |
| `CONTRIBUTING.md` | Code formatting rules (`this.`, braces on new lines, `/* */` comments, capitalized literal suffixes). |

> [!WARNING]
> **Never treat BBS CML 2.2 as a code clipboard.** 
> You may inspect 2.2 to understand algorithms, formulas, and UX behavior, but every class in 3.0 must be architected from scratch using 3.0 patterns.

---

## 3. Reimplementation Dependency Order

Do not build by "largest feature first." Follow the dependency tree.

> **Naming note:** Identifiers such as `UIElement`, `UIDockLayout`, `UIFilmPanel`, `BBSFeatures`, `RegisterFormsEvent`, or `ModelFormRenderer` are **2.2 / FS-shaped reference names** for roles and equivalents. 3.0 may use different package or class names; reimplement the *responsibility*, do not treat these strings as a frozen public API.

1. **Shared UI Framework**: Widget base, context hierarchy, unified dock / layout tree (FS-inspired), theme system, localization hooks (`IKey`).
2. **Registration & Configuration**: Central event bus, addon registration hooks, settings, and feature-gate system.
3. **Domain Layer Models**: Pure Java `Value` system, timeline ticks/frames math, interpolation channels, and keyframe factories.
4. **Film Editor Shell**: Film panel as an **orchestrator only**; preview viewport, transport controls, timeline canvas, and properties panels as separate collaborators mounted into the dock.
5. **Replays Subsystem**: Replay data structures, motion channels, stub entity management, zero-UI batch processors, and properties editor panels.
6. **Clips Subsystem**: Clip base classes, timeline rendering, camera clips (Path, Dolly, Keyframe, Idle, Look, Orbit), and action clips registry.
7. **Forms & Render Pipeline**: Form data models, editor panels, and pass-based render executors (model / block / etc.) decomposing geometry from effect overlays.
8. **Actor Mode & Entity Sync**: Client stub vs world entity dual-representation, puppeteer controls, onion skinning, and synchronization.
9. **CML Product Layers**: Timeline toolbar, home/dashboard document tabs, cross-world film browser, audio waveform visualizer — implemented as isolated modules.
10. **Shader & Hardware Hardening**: Iris/Sodium adapter bridges, shadow pass integration, and performance profiling.

---

## 4. Definition of Done (DoD) per Subsystem

A subsystem or feature is considered complete only when **all** items in this checklist are met:

### Architecture & Modularity
- [ ] UI panels act strictly as orchestrators; layout geometry is handled exclusively by the unified dock.
- [ ] Pure logic, math, and batch operations live in zero-UI processor classes (see `code-organization.md`).
- [ ] Domain logic has zero imports from `net.minecraft.*` (Domain/Adapter separation).
- [ ] Classes stay under ~600-800 LOC; methods stay under ~150 LOC.
- [ ] No `public static` mutable variables are used for passing state.

### Product & Data Contracts
- [ ] All user-facing text uses `IKey` / `UIKeys` resolved from localization files (no hardcoded English).
- [ ] All persistent properties use the `Value` system (no manual NBT/JSON serialization).
- [ ] Features register via event hooks (addon-ready registration), maintaining the addon API contract (see 2.2 [ADDONS.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md) as functional spec).
- [ ] In-progress or experimental features are protected behind a feature gate (default off).

### Correctness & Verification
- [ ] Functional behavior matches or improves upon BBS CML 2.2 specifications.
- [ ] Verified in-game via `./gradlew runClient` for the happy path and potential edge cases.
- [ ] Rendering passes verified both with shaders ON (Iris/Sodium) and shaders OFF (vanilla).

---

## 5. What to Preserve from BBS CML 2.2

Preserve the following capabilities and semantics from BBS CML 2.2 (specs live in the **2.2 repo** until 3.0 documents its own deep-dives):
- **Event-Driven Registration & Addons**: Addon API surface — see [docs/ADDONS.md in 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md).
- **Actor Mode Semantics**: Stub in film vs real actor in world — see [actor-mode.md in 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/actor-mode.md).
- **Timeline & Frame Conversion**: tickFloat / videoFPS model — see [FILM_FRAME_TIMELINE.md in 2.2](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/FILM_FRAME_TIMELINE.md).
- **Product Ergonomics**: Timeline toolbars, cross-world navigation, rich clip types, and audio waveform displays.
- **Localization Discipline**: Centralized translation keys for all user-facing UI.

---

## 6. Anti-Patterns & Rejection Criteria

Submissions that exhibit any of the following anti-patterns must be rejected:

1. **"Paste and clean later"**: Copying a 2.2 class with the promise of refactoring later. Extractions must happen *before* or *during* implementation.
2. **Second layout engine**: Creating a custom splitter, floating window, or tab engine beside the shared dock.
3. **Utils as decoration**: Creating a `*Utils` class that is barely called while the original caller keeps duplicate code.
4. **God-file reintroduction**: Allowing any class to absorb multiple unrelated responsibilities (e.g. rendering + state + networking + layout).
5. **Direct engine coupling in domain**: Calling Minecraft methods directly inside timeline, keyframe, or data model classes.
6. **Ungated WIP**: Exposing unfinished or broken UI to users without a feature flag.

---

## 7. Contributor & AI Agent Workflow

When implementing any feature in BBS CML 3.0:

1. Consult this bootstrap plan to confirm which phase and dependency step the feature belongs to.
2. Review [`code-organization.md`](code-organization.md) for expected component decomposition and lessons from BBS FS.
3. If the subsystem already has an entry in `PROJECT-STRUCTURE`, read its deep-dive before changing it. Do **not** add map entries unless the developer asks.
4. Follow the mandatory **Phase 0-4 planning protocol** from `FEATURE-RULES-PROTOCOL`:
   - Complete Impact Analysis and submit Blueprint.
   - Clarify all unknowns and edge cases before writing code.
   - Wait for approval before coding.
5. Implement incrementally in small, testable commits adhering to `CONTRIBUTING.md`.
