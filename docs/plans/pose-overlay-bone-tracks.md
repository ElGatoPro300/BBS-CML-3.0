# Pose layer bone tracks

## Scope and behavior

Keep the existing track appearance and the actual model skeleton. Each pose layer owns its own bone tracks: `pose`, `pose_overlay`, and the configured numbered overlays. A branch arrow folds descendants; hiding a bone hides its visual branch through the existing track filter without deleting channels. The existing filter panel restores individual tracks. The context menu can restore bone tracks or display only tracks containing keyframes, retaining ancestor rows for navigation.

## Implementation boundaries

- `PerLimbService.PoseBonePath` describes form path, pose layer and bone. Existing `pose.bones.*` identifiers and two-argument helpers remain supported; overlays use `pose_overlay*.bones.*`.
- `FormProperties` applies each bone channel to its addressed `ValuePose`. Runtime reset and copy on write operate independently per form and layer.
- `ReplayChannelSheetBuilder` generates a bone hierarchy beneath every pose sheet. `UIReplaysEditorUtils` keeps picking, pending frame creation and whole-pose conversion on the active layer. Animation-state tracks share the same generation and evaluation.
- `UIPoseTrackTree` owns visual parent links, collapsed branches and the animated-track visibility cache. `UIKeyframeDopeSheet` delegates branch visibility and arrows to it while keeping existing pose tabs and rendering.
- `PoseTrackMenus` reuses localized controls and the existing Values-backed disabled-sheet settings. Filters are global as before; folded branches are remembered per replay for the current editor session, alongside existing track-group state.
- `FilmGizmoDrag` resolves the edited pose layer for additive rotation; the bone matrix and skeleton hierarchy remain unchanged.

## Verification

Compile and run an isolated Minecraft client against a new flat 1.21.1 test world. Exercise legacy and nested channel paths, separate overlay evaluation without accumulation, serialization, numbered layers, fold state restoration, hide/show without data deletion, animated-only filtering, layer-aware picking and gizmo paths, whole-pose conversion, mob overlays and Spanish labels. Verify track rendering with and without Complementary. The fixture and logs are under ignored `build/pose-layer-check`; tracked Gradle configuration and user worlds remain unchanged.
