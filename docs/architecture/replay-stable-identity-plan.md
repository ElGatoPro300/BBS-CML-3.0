# Replay stable identity for collaboration addons

2026-10-21. User authorized addon plus minimal core extensions and continuation. Base194f9e7a3, isolated assemble/stable-actor-ids worktree. This applies the previously reviewed stable-ID proposal; no renderer/network/Gradle changes.

Phase0: Replay uses registered Values and replay numeric id is an index. Existing ValueString imported. Search identified ONLY ReplayListActions.dupeReplay and pasteReplay as exact native new-copy sites; generic Replay.copy must preserve identity for serialization/undo/refill. Existing source/API guides read (bootstrap/code organization/UI alignment/map).

Phase1 API: add public final ValueString stableId = new ValueString("stable_id", "") registered in Replay constructor. Native duplicate/paste reset it to empty after importing/copying. Empty means unassigned legacy/new identity; core does not assign UUIDs or validate collaboration membership. Addon assigns and validates persistent UUIDs at host/collaborative creation. All unrelated replay data and standard copy semantics remain intact.

Phase2: no user-facing text or shader behavior changes. Older data loads empty default; roundtrip and generic copy preserve nonempty value. Any stable_id unknown data previously authored becomes a registered string; addon activation validates canonical UUID, cannot silently normalize duplicates. Native creation resets are not a collaborative hook; addon uses explicit structural commands and guards unsupported native edits.

Phase3-4: apply tiny patch, organize imports on both files, build, run actual isolated Minecraft through Assemble fixture against this source checkout. Verify registered persistence, full Film/store roundtrip, generic copy preserving ID, real native dupe/paste resetting new actors while source IDs survive. No pushes. Source master integration only after reviewed tests and clean unchanged master check.
