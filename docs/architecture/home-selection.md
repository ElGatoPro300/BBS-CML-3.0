# Home / selection

Film (and similar) **home** surface: recent trail, mosaic/list, CRUD, community banner, actions column.

## Orchestrator

`UISelectionScreen` wires collaborators; it must stay thin. Prefer editing `panels.selection.*` over stuffing logic back into the screen.

| Collaborator | Responsibility |
|--------------|----------------|
| `SelectionCrudController` (+ `SelectionCrudHost`) | New / dupe / rename / delete / clipboard; updates `ProjectTrail` |
| `SelectionListingView` | Mosaic vs list, search filter, context menu hooks |
| `SelectionCardChrome` | Card surface; delegates wash/search/fade to `ListingChrome` (`HOME_WASH`) |
| `SelectionBannerHost` | Banner strip; requires `Banners.ensureLoaded()` (called from selection ctor) |
| `SelectionActionsColumn` / rows | Left action column |
| `SelectionLayout` | Layout constants (banner height, gutters, etc.) |

## Data flow

- Listing ids come from `ProjectTrail` + known repository paths; `ContentType` resolves which editor opens.
- CRUD goes through repositories on `ContentType`; trail mutations use **string type ids** (`type.getId()`), not domain imports of UI types.
- Open Asset and other callers still use thin public facades on `UISelectionScreen` (`dupeData`, `renameData`, …) that delegate to the CRUD controller.

## Do not

- Duplicate list background / scroll fade / search chrome — use `ui.dashboard.listing`.
- Put Minecraft/`UIDashboard` imports into `ProjectTrail`.
- Reintroduce `mchorse.bbs_mod.ui.utils.RecentProjects`.

## Smoke

Open dashboard home → create / rename / delete → open film from recent → mosaic↔list toggle.

## Related

- Dashboard shell: [`dashboard-shell.md`](dashboard-shell.md)
- Asset browser (shares listing chrome + CRUD facades): [`asset-browser.md`](asset-browser.md)
- Alignment plan Waves 1, 3–5: [`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md)
