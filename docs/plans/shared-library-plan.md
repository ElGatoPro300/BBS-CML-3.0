# Shared BBS library

Approved scope: multiple local Minecraft installations use one existing BBS root;
films/replays remain world-owned. Shared preferences support per-value local
overrides. The connection is a separate Settings module and applies after restart.
The integration fixture is Animaciones/config/bbs, never an implicit default.

## Boundaries and integration

- `StorageConnection`: local Value-backed Settings module, loaded before resources.
- `LibraryPaths`: pure Java canonical root validation, versioned manifest and local
  runtime/cache paths. No Minecraft or loader dependencies.
- `AtomicFiles`: unique temporary files, per-target OS locks and atomic replacement.
- `PreferenceStore`: shared settings plus library-specific local overrides;
  three-way merge preserves unknown keys and rejects conflicting concurrent edits.
- `BBSMod`: owns the resolved paths and configures existing providers/managers.
- Settings UI: connection folder picker and per-value local/shared scope controls.
- Existing audio consumers use the central asset resolver. Runtime logs, caches,
  screenshots and exports remain local. Existing world asset overrides are retained.

Public contracts: `LibraryPaths.open(localRoot, selectedRoot)`, `assets()`,
`settings()`, `runtime()`, `PreferenceStore.load/save`, `setLocal(value, boolean)`.
Connection state is not stored in shared preferences. Invalid/missing roots and
unsupported manifest versions abort connection rather than silently falling back.
No live library switching; no network-folder support or automatic data migration.
Legacy is behavioral reference only; no implementation is copied. Gradle unchanged.

## Risks and verification

This spans initialization, persistence, resources and UI (>5 files). Validate default
local mode, aliases, inaccessible roots, manifest compatibility, unknown preference
keys, local overrides, concurrent writes and stale edits. Verify actual client
startup, Settings/language switching and shared assets using the specified master.
Multiple BBS clients can share reads and serialized writes; arbitrary external
editors/legacy versions do not participate in the locking protocol. New data is not
automatically down-converted for older BBS versions.

## Verification results

- `python tools/check_shared_library.py`: passed. Covers local/default roots,
  canonical aliases, missing and future-format libraries, isolated caches and
  overrides, unknown settings preservation, independent concurrent edits, rejected
  stale edits, local-only byte preservation, conflict recovery and 60 transactions
  from two JVM processes.
- Actual `runClient` with `SharedLibraryClientCheck` (since removed): passed against
  `C:/Users/PC/AppData/Roaming/ModrinthApp/profiles/Animaciones/config/bbs`.
  Verified provider paths, instance-local connection/cache, local preference edits,
  restoring shared values and color-list scope changes. Captured Settings after
  22 live language switches under `build/shared-library-client/`.
- All 23 original master settings JSON documents match their pre-test SHA-256.
  The master gained only library metadata/transaction artifacts. The development
  instance retains its connection in ignored `run/config/bbs/storage.json`.
- Nine new localization keys exist in all 22 locales, with valid JSON and no new
  placeholder differences. Full `organize_lang.py --parity` still reports the
  pre-existing missing Iris/depth/opacity keys; this change does not alter them.
- Gradle configuration is unchanged. Films and recorded replay storage remain
  world-scoped. Shared-folder access does not convert world dependencies or make
  older ports understand the new connection file.

## Operational limits

The selected root must exist and be writable; invalid connections fail explicitly
at startup. Change or clear `library.path` in the instance's `storage.json` to
recover a missing root. Library changes require restart. No automatic migration,
network-drive guarantee, or schema conversion is provided. Transaction/revision
checks cover preferences and text documents using the common IO boundary; binary
editors, filesystem deletions and third-party direct writes retain their existing
behavior and are not a collaborative document-locking system.
