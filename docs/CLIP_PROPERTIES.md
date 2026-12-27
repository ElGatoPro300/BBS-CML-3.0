# Clip property editors

Clip property panels use the existing dock inspector in a single vertical stack. The arrangement does not change serialized clip fields, coordinate systems, units or the preview gizmo contract.

## Shared controls

- `UIClip` arranges its registered sections inside a vertical `UIScrollView` stretched to the inspector width.
- `UITransformRow` groups existing trackpads under localized axis labels. X, Y and Z use red, green and blue. It uses the shared responsive row/column layout and respects `responsive_ui_layout`. It does not own values, serialization, undo or coordinate conversion.
- `UIOverlayTransform` groups position, size, rotation, anchor and window reference for image, video and hotbar clips. Proportion locking and native size remain clip-specific callbacks. The existing image/video section fields still reference the corresponding nested sections.
- Overlay opacity controls display 0–100 percent consistently. Stored opacity and its keyframes retain their original 0–1 range.
- Camera point/angle modules, subtitle screen coordinates and spatial action parameters reuse axis rows. Camera angles retain pitch/yaw/roll semantics; FOV remains separate. World positions, block coordinates and velocity remain distinct properties.
- Action item properties use `UIInventorySlots` and the existing `UIItemStack.inventorySlot()` control. Item selection, tooltips, counts and context menus remain available.

## Value binding

`OverlayPropertyBinding.writeDouble(editor, channel, uniform, value)` and its typed `write(...)` variant update the existing selected `Value` paths. Each selected overlay keeps its own static/animated mode. Animated edits use the film cursor minus that clip's start tick, seed a baseline through the overlay contract and copy values through the channel factory.

`OverlayPropertyBinding.animate(editor, mode, enabled)` switches animation mode for the selected clips. Disabling animation snapshots the current channel values into uniforms without deleting animation tracks. Static edits mark the uniforms initialized so enabling animation does not replace an edited value with a legacy fallback.

Writes continue through the film delegate and the existing Value listeners, preserving undo/redo. Image/video media controls and hotbar content animation are separate from layout binding.

## Extending the editor

Register sections in the existing `UIClip.registerPanels()` method. Bind trackpads to the clip's existing Value fields, then compose `UITransformRow` for meaningful axes; do not introduce an artificial 3D `Transform` for screen coordinates or camera angles.

Section expansion reflows the vertical property scroll view automatically.

Use `UIKeys` for all built-in labels and tooltips. The shared transform heading references the existing `bbs.ui.keyframes.track_group.transforms` translation, already present in every supported locale.
