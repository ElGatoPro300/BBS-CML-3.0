# Dashboard shell

Orientation for the post-alignment CML dashboard UI (menu bar, home entry, overlays, listing chrome). Product UX came in with `9d8dabc` and follow-ups; Waves 1–7 restructured it under FEATURE-RULES without freezing that UX.

## Scope

| In | Out |
|----|-----|
| `UIDashboard`, `UIMenuBar`, selection home, open-asset / select-folder overlays | Full film timeline / replays / gizmos |
| Shared listing chrome (`ui.dashboard.listing`) | Second dock/splitter engine on dashboard |
| `ProjectTrail` + client `ContentType` routing | Iris / FPS Phase D |

## Layout of responsibilities

| Piece | Package / type | Role |
|-------|----------------|------|
| Dashboard | `ui.dashboard.UIDashboard` | Screen shell; opens panels / projects |
| Menu bar | `ui.dashboard.UIMenuBar` | File / recent / window menus |
| Home | `UISelectionScreen` + `panels.selection.*` | Orchestrator + collaborators (see home deep-dive) |
| Open asset | `UIOpenAssetOverlayPanel` + `openasset.*` | Overlay orchestrator (see asset-browser deep-dive) |
| Listing chrome | `ui.dashboard.listing.*` | Shared search/fade/bg/mosaic↔list |
| Trail | `mchorse.bbs_mod.projects.ProjectTrail` | Domain recent list (`typeId:id`) |
| Content routing | `ui.ContentType` | Client adapter: id → repo + panel |

## Rules of thumb

- Panels **orchestrate**; do not grow god-files in `UISelectionScreen` / `UIOpenAssetOverlayPanel` again.
- Dashboard stays full-bleed / flex for home; **do not** invent a private splitter/tab engine here — film uses `ui.dock`.
- UI strings: `IKey` / `UIKeys`. Persist via `Value` / `BBSSettings`.
- Porting from 2.2: `RecentProjects` was removed — use `ProjectTrail` (see alignment plan Wave 4 note).

## Related

- Alignment roadmap: [`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md)
- Home/selection: [`home-selection.md`](home-selection.md)
- Asset browser: [`asset-browser.md`](asset-browser.md)
- Shared dock: [`shared-dock.md`](shared-dock.md)
- Structure patterns: [`code-organization.md`](code-organization.md)
