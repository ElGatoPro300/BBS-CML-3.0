# Asset browser (Open Asset)

Overlay for browsing repository / assets folders: path crumbs, mosaic/list, create/rename/move/delete, drag.

## Orchestrator

`UIOpenAssetOverlayPanel` wires sources and listing; keep IO and presentation in `ui.dashboard.openasset.*`.

| Collaborator | Responsibility |
|--------------|----------------|
| `OpenAssetSource` / `OpenAssetRepositorySource` / `OpenAssetAssetsSource` | Listing + file/repo operations |
| `OpenAssetListingView` / `OpenAssetListingPane` / `OpenAssetMosaic` | Presentation |
| `OpenAssetChrome` | Overlay chrome; uses `ListingChrome` (`RECESSED`) + aurora surface |
| `OpenAssetDragController` | Move/rename via drag |
| `OpenAssetActions` / layout / path list helpers | Actions and layout constants |
| `OpenAssetSourceHost` | Host callbacks into the overlay |

Select-folder (`UISelectFolderOverlayPanel`) shares listing chrome patterns; it is a lighter consumer, not a second browser engine.

## Shared chrome

Home wash vs open/select recessed look is **parametrized** via `ListingSurfaceStyle` — do not force one visual or fork fade/search helpers.

## Do not

- Grow a private mosaic/list engine parallel to `ListingViewMode` / `ListingChrome`.
- Block the render thread on network (banners are unrelated; asset IO should stay off hot paths where possible).
- Copy monolithic open-asset panels from BBS CML 2.2.

## Smoke

Open model/audio/film assets → rename / move / delete → mosaic toggle → cancel/confirm.

## Related

- Dashboard shell: [`dashboard-shell.md`](dashboard-shell.md)
- Home selection (CRUD facades / trail): [`home-selection.md`](home-selection.md)
- Alignment plan Waves 2–3: [`ui-shell-alignment-plan.md`](ui-shell-alignment-plan.md)
