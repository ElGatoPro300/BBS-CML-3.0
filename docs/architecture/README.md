# Architecture docs (BBS CML 3.0)

Agent / contributor reference for the greenfield rewrite. Always-on orientation: `.cursor/rules/PROJECT-STRUCTURE.mdc` (and `.agents/rules/project-structure.md`).

**Usage:** treat `PROJECT-STRUCTURE` as the feature map (grows over time); use the docs below for roadmap and structure. **Do not** invent deep-dives until the developer asks to document a landed subsystem.

## Planning & structure (current)

| Doc | Topic |
|-----|--------|
| [bbs-3.0-bootstrap-plan.md](bbs-3.0-bootstrap-plan.md) | Phases A–D, dependency order, DoD, anti-patterns |
| [code-organization.md](code-organization.md) | Orchestrators, unified dock, processors, pass pipelines |
| [ui-shell-alignment-plan.md](ui-shell-alignment-plan.md) | Align post-`9d8dabc` dashboard/UI shell with 3.0 rules (waves + DoD). Wave 4: `RecentProjects` → `ProjectTrail`. Wave 6: `EditorLayoutApplier` dock foundation. |

## Feature deep-dives

*None yet.* When a subsystem is documented, add `docs/architecture/<name>.md` here and a short paragraph under the feature map in `PROJECT-STRUCTURE`.

## Functional specs (live in BBS CML 2.2)

Until 3.0 reimplements and documents these locally, use the 2.2 repository as specification only (not a code clipboard):

- [ADDONS.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/ADDONS.md)
- [FILM_FRAME_TIMELINE.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/FILM_FRAME_TIMELINE.md)
- [actor-mode.md](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/docs/architecture/actor-mode.md)
- Broader map: [PROJECT-STRUCTURE.mdc](https://github.com/ElGatoPro300/BBS-CML-EDITION/blob/master/.cursor/rules/PROJECT-STRUCTURE.mdc) / `docs/architecture/` in 2.2

## Other

- `AGENTS.md`, `CONTRIBUTING.md`
- Structural benchmark: [BBS FS](https://github.com/Wemppy4/bbs-fs)
