---
trigger: always_on
glob:
description: BBS CML 3.0 agent map — short feature orientation; populated as subsystems are documented.
---

# BBS CML 3.0 — agent map

You are an expert developer for **BBS CML EDITION 3.0**, the greenfield rewrite of BBS CML Edition (from 2.2). This file is a **short always-on map**. It starts mostly empty and is **populated over time** as subsystems are implemented and the developer asks to document them.

## How to use this document

1. Use any paragraphs below to recognize which subsystem a request touches.
2. **Before changing a documented area**, open the linked deep-dive under `docs/architecture/`.
3. For roadmap and structure (always): `docs/architecture/bbs-3.0-bootstrap-plan.md` and `docs/architecture/code-organization.md`.
4. Obey FEATURE-RULES Part 1 + Part 2 (`.cursor/rules/` or `.agents/rules/`).
5. BBS CML 2.2 is a **functional specification only** — never copy-paste monoliths into 3.0.

Operational checklists live in deep-dives — keep them out of this file.

## Populating this map (important)

- **Do not** invent feature-map entries or deep-dives on your own for unfinished work.
- Add a feature section **only when the developer explicitly asks** to document a concrete subsystem (usually while it is being implemented or after a first landing).
- For each new entry: a short orientation paragraph (2–4 lines) + `Detail: docs/architecture/<name>.md`, then create that deep-dive if missing.
- Keep this file a map, not a second bootstrap plan.

## Hard rules (always)

- UI strings use `IKey` / `UIKeys`; never hardcode user-facing text.
- Domain layer: pure Java, **zero** `net.minecraft.*` / engine imports; adapters own rendering, networking, mixins.
- Persistent data uses the `Value` system; registration prefers event/addon hooks.
- Editors share **one** docking/layout system — no private splitter/tab engines per panel.
- Panels orchestrate; layout geometry belongs in the shared dock; heavy logic in zero-UI processors.
- No god-file paste from BBS CML 2.2; class ~600–800 LOC, methods ~150 LOC (see Part 2).
- Unfinished UI stays behind feature gates when applicable.

Details:

- Bootstrap / order → `docs/architecture/bbs-3.0-bootstrap-plan.md`
- Structure patterns → `docs/architecture/code-organization.md`
- UI shell alignment (post-dashboard refactor) → `docs/architecture/ui-shell-alignment-plan.md`
- Folder index → `docs/architecture/README.md`

---

## Feature map

*No feature sections yet.* As 3.0 subsystems land and the developer requests documentation, add entries here in this form:

```markdown
### Example subsystem

Short orientation: what it is, what not to break, where it sits in the editor/runtime.

Detail: `docs/architecture/example-subsystem.md`
```

Suggested future topics (do not pre-fill until asked): UI framework / dock, Values & registration, Film shell, Replays, Clips, Forms / ModelForm, Actor Mode, Keyframes, Keybinds, rendering / Iris.

---

## How-tos

*None yet.* When how-to guides exist under `docs/architecture/`, list them here (e.g. new UI element, new Form, new Clip).

---

## Related docs

- `docs/architecture/bbs-3.0-bootstrap-plan.md` — phases, dependency order, DoD
- `docs/architecture/code-organization.md` — orchestrators, dock, processors, passes
- `docs/architecture/ui-shell-alignment-plan.md` — align dashboard/UI shell with 3.0 rules
- `AGENTS.md` — build, style, Domain vs Adapter overview
- `CONTRIBUTING.md` — contribution and style enforcement
- Functional spec (2.2): https://github.com/ElGatoPro300/BBS-CML-EDITION
- Structural benchmark (FS): https://github.com/Wemppy4/bbs-fs
