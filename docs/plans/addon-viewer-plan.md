# Addon viewer

Approved scope: Tools > Addons opens a searchable, read-only viewer of this CML
runtime's addons. Show metadata, icons, common/client entrypoints, initialization
status and diagnostic details. Ordinary Fabric mods are excluded.

## Boundaries and impact

- `AddonCatalog`: pure Java, immutable snapshots, synchronized lifecycle updates.
  Each EventBus owns its catalog; no additional global registry.
- `AddonLoader`: Fabric metadata and initialization/shutdown reporting. Record
  discovery before resolving an entrypoint so constructor failures remain visible.
  Keep individual entrypoints distinct, including multiple entries on one side.
- `AddonIconSourcePack`: client adapter reads packaged icons through Fabric paths;
  reuse the existing asset provider and texture cache, with a generic fallback.
- `UIAddonsOverlayPanel` and `UIAddonList`: orchestrate existing overlay, search,
  list and scroll components. No installation, unloading or arbitrary file actions.
- `UIMenuBar`: expose the viewer independently of the active editor.
- `UIKeys` and all supported locale files: localize authored interface text;
  preserve external addon metadata and diagnostic messages as data.

Catalog API: discover(metadata, side) returns an entrypoint token; update(token,
state, requiredApiVersion, error) reports lifecycle results; snapshot() returns
detached immutable entries. Successful initialization is not a guarantee that
every subsequent addon callback succeeds. Common means shared code, not a remote
server's installed-mod list.

## Verification

Build without changing Gradle configuration; exercise success, constructor/API
failure, multiple entrypoints, shutdown and snapshot isolation. Test the viewer
in an isolated client, including search, empty state, diagnostics, icon fallback,
small viewport and language switching. Organize imports, validate localization
JSON and placeholder parity. No legacy 2.x code is copied.

## Results

- Complete Gradle build passes; no Gradle configuration changes.
- Isolated Fabric fixtures: common/client aggregation, multiple entrypoints,
  API mismatch, constructor failure, shutdown success/failure, metadata and
  packaged icon access. Ordinary mods are excluded; snapshots are detached.
- Client checks: search by name, ID and author; no search matches; all 15 new
  keys resolve in all 22 supported languages without replacement characters.
- Inspected the viewer at 854x480 and in the actual dashboard. Corrected the
  diagnostics scroll viewport to prevent text escaping the overlay.
- Tested menu opening outside Films, empty catalog, and the overlay with
  shaders disabled and BSL enabled. Tests use an isolated copied fixture world.
- Normalize CRLF and tab indentation for readable diagnostics with the UI font.

Test artifacts and fixture addons remain under ignored `build/addon-viewer/`;
they are not included in the release JAR.
