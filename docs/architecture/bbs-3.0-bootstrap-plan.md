# BBS CML 3.0 — Architecture Bootstrap & Implementation Plan

> [!NOTE]
> **Project Lineage:** This repository is the official home of **BBS CML EDITION 3.0**. It represents the direct generation upgrade and continuation of **BBS CML Edition** (advancing from version 2.2 to 3.0).
> The decision to rewrite the codebase from scratch was made specifically to achieve total system optimization, eliminate technical debt/god objects accumulated across the 2.x lifecycle, and enforce clean Domain/Adapter separation — while fully preserving the mod's identity, rich features, and user workflows.

This document establishes the strategic roadmap, dependency order, and definition of done for the **BBS CML 3.0 greenfield rewrite**.

**Companion Documents:**

- `[code-organization.md](code-organization.md)` — Structural design patterns, orchestrators, dock layout, and pass pipelines.
- `.cursor/rules/FEATURE-RULES-PROTOCOL.mdc` (or `.agents/rules/feature-rules-protocol.md` for other agents different from cursor) — Mandatory pre-implementation planning protocol.
- `.cursor/rules/FEATURE-RULES-ARCHITECTURE.mdc` (or `.agents/rules/feature-rules-architecture.md` for other agents different from cursor) — Greenfield architecture standards and Domain/Adapter separation.

---



## 1. The 4-Phase Bootstrap Roadmap

Building BBS CML 3.0 follows a strict dependency order. Subsystems in later phases must not be built before earlier foundational phases are stable.

```mermaid
graph TD
    A["Phase A: Shell & Core Foundation"] --> B["Phase B: Domain Infrastructure"]
    B --> C["Phase C: Feature Reimplementation"]
    C --> D["Phase D: Hardening & Performance"]
```




| Phase                                 | Core Objective                                                                                                | What is NOT in Scope                                       |
| ------------------------------------- | ------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------- |
| **Phase A: Shell & Core Foundation**  | Clean UI framework, unified dock/layout engine, panel orchestrator base, event bus, theme/localization hooks. | High-level feature parity with 2.2 (clips, complex forms). |
| **Phase B: Domain Infrastructure**    | Pure Java Value system, timeline models, keyframe interpolation, command bus, undo/redo, file I/O.            | Minecraft rendering passes, GL state.                      |
| **Phase C: Feature Reimplementation** | Reimplementing core features (Clips, Forms, Replays, Actor Mode) decomposed into 3.0 patterns.                | Copy-pasting old monolithic 2.2 classes.                   |
| **Phase D: Hardening & Performance**  | Iris/Sodium shader pipelines, shadow pass compliance, memory optimization, visual parity sweep.               | Introducing new unverified features.                       |


**North Star:** The 3.0 codebase must remain clean, modular, and maintainable **as features are added**, not just when the repository is empty.

---



## 2. Sources of Truth

When designing or implementing subsystems in BBS CML 3.0:


| Source                                         | Role                                                                                                                                                                                         |
| ---------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **BBS CML 3.0 Repository**                     | The target architecture, clean code standards, and single source of truth for implementation. This project is the official 3.0 repository.                                                   |
| **BBS CML 2.2**                                | **Functional Specification ONLY**: Reference for product behavior, user experience, math formulas, and feature completeness. Source repository at: `https://github.com/ElGatoPro300/BBS-CML` |
| `[code-organization.md](code-organization.md)` | Blueprint for class structure (Orchestrators, Dock, Passes, Processors).                                                                                                                     |
| `FEATURE-RULES-*`                              | Mandatory engineering constitution (Plan before code, Domain/Adapter separation, DRY, limits).                                                                                               |
| `CONTRIBUTING.md`                              | Code formatting rules (`this.`, braces on new lines, `/* */` comments, capitalized literal suffixes).                                                                                        |


> [!WARNING]
> **Never treat BBS CML 2.2 as a code clipboard.** 
> You may inspect 2.2 to understand algorithms, formulas, and UX behavior, but every class in 3.0 must be architected from scratch using 3.0 patterns.

---



## 3. Reimplementation Dependency Order

Do not build by "largest feature first." Follow the dependency tree:

1. **Shared UI Framework**: `UIElement`, context hierarchy, unified `UIDockLayout` / dock tree, theme system, localization hooks (`IKey`).
2. **Registration & Configuration**: Central event bus (`EventBus`), addon registration hooks, `BBSSettings`, and feature gate system (`BBSFeatures`).
3. **Domain Layer Models**: Pure Java `Value` system (`ValueFloat`, `ValueGroup`, etc.), timeline ticks/frames math, interpolation channels, and keyframe factories.
4. **Film Editor Shell**: `UIFilmPanel` as an orchestrator only; preview viewport, transport controls, timeline canvas, and properties panels as separate collaborating classes mounted into the dock.
5. **Replays Subsystem**: Replay data structures, motion channels, stub entity management, zero-UI batch processors, and properties editor panels.
6. **Clips Subsystem**: Clip base classes, timeline rendering, camera clips (Path, Dolly, Keyframe, Idle, Look, Orbit), and action clips registry.
7. **Forms & Render Pipeline**: Form data models, editor panels, and pass-based render executors (`ModelFormRenderer`, `BlockFormRenderer`, etc.) decomposing geometry from effect overlays.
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
- [ ] Classes stay under ~600–800 LOC; methods stay under ~150 LOC.
- [ ] No `public static` mutable variables are used for passing state.



### Product & Data Contracts

- [ ] All user-facing text uses `IKey` / `UIKeys` resolved from localization files (no hardcoded English).
- [ ] All persistent properties use the `Value` system (no manual NBT/JSON serialization).
- [ ] Features register via event hooks (`RegisterFormsEvent`, etc.), maintaining the addon API contract.
- [ ] In-progress or experimental features are protected behind a `BBSFeatures` flag (default off).



### Correctness & Verification

- [ ] Functional behavior matches or improves upon BBS CML 2.2 specifications.
- [ ] Verified in-game via `./gradlew runClient` for the happy path and potential edge cases.
- [ ] Rendering passes verified both with shaders ON (Iris/Sodium) and shaders OFF (vanilla).

---



## 5. What to Preserve from BBS CML 2.2

Preserve the following capabilities and semantics from BBS CML 2.2:

- **Event-Driven Registration & Addons**: The flexible addon API surface (`docs/ADDONS.md`).
- **Actor Mode Semantics**: The dual-representation concept (stub in film vs real actor in world).
- **Timeline & Frame Conversion**: The tickFloat and videoFPS timeline calculation model (`docs/FILM_FRAME_TIMELINE.md`).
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
2. Review `[code-organization.md](code-organization.md)` for expected component decomposition.
3. Follow the mandatory **Phase 0–4 planning protocol** from `FEATURE-RULES-PROTOCOL`:
  - Complete Impact Analysis and submit Blueprint.
  - Clarify all unknowns and edge cases before writing code.
  - Wait for approval before coding.
4. Implement incrementally in small, testable commits adhering to `CONTRIBUTING.md`.

