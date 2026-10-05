# UI Creator & Inspector Subsystem

Technical architecture and functional specification for the **UI Creator & Playground** and **UI Inspector** subsystem in BBS CML EDITION 3.0.

---

## 1. Overview & Purpose

The **UI Creator** is a visual IDE and playground for building, inspecting, and experimenting with BBS UI layouts interactively in-game. Rather than manually writing hundreds of lines of UI layout coordinates and restarting the client, modders and developers can:

1. **Visually compose interfaces** using drag-and-drop primitives and BBS widgets.
2. **Manipulate element geometry** via an intuitive 8-handle 2D bounding box transform gizmo with magnetic snapping.
3. **Inspect and edit properties** live with type-specific property sections (geometry, colors, typography, textures, container layout modes).
4. **Capture live game UI** with 1-click screen capture to inspect and tweak active menus in real time.
5. **Round-trip code generation**: Export production-ready BBS Java code (`UIOverlayPanel`, `UIDashboardPanel`, `UISimpleContextMenu`, or freeform `UIElement`) with embedded lossless `MapType` metadata for continuous re-editing.

---

## 2. Functional Specification (Feature Breakdown)

### 2.1 UI Modes
The UI Creator supports 4 export and layout target modes:

| Mode | Target Class | Output Characteristics |
|------|-------------|------------------------|
| **Overlay Panel** (`MODE_PANEL`) | `UIOverlayPanel` | Modal popup dialog with title bar, close button, and inner content container. |
| **Dashboard Panel** (`MODE_DASHBOARD`) | `UIDashboardPanel` | Fullscreen or docked dashboard document integrated into `UIDashboardPanels`. |
| **Context Menu** (`MODE_CONTEXT_MENU`) | `UISimpleContextMenu` | Right-click action cascade menu with ordered actions and icons. |
| **Freeform** (`MODE_FREEFORM`) | `UIElement` | Standalone composite element with absolute or relative coordinates. |

### 2.2 Interactive Canvas Viewport
- **Pan & Zoom**: Smooth 2D panning (Middle-click / Shift+Drag) and scaling (Mouse wheel).
- **Aspect Ratio Boundaries**: Visual framing box matching target screens (16:9, 4:3, 21:9, 1:1, or custom pixel dimensions).
- **Grid & Magnetic Guides**: Configurable grid snapping (Off, 5px, 10px, 20px) and smart alignment lines aligning element edges and centers.

### 2.3 Component Palette
- **Buttons**: `UIButton` (text button), `UIIcon` (icon button), `UICirculate` (cycling value button), `UIToggle` (checkbox toggle).
- **Inputs**: `UITextbox` (single-line text), `UITrackpad` (numeric scrubbing & slider), `UIColor` (hex/RGB color picker), `UIKeybind` (shortcut recorder), `UIDropdown` (option selector).
- **Typography & Structure**: `UILabel` (plain label), `UIText` (multi-line wrapped text), `UISection` (collapsible accordion), `UITabStrip` (horizontal/vertical tab bar).
- **Primitives**: `UICreatorShape` (solid rectangle, gradients, outlines, separators, surface boxes, drop shadows), `UICreatorImage` (stretch, fit aspect ratio, tile repeat).
- **Containers**: `UICreatorContainer` with 3 layout engines: `Freeform`, `Row` (horizontal auto-flow), and `Column` (vertical auto-flow) with configurable margins and padding.

### 2.4 History & Clipboard
- **Undo / Redo**: 30-level state stack (`Ctrl+Z`, `Ctrl+Y`) tracking full hierarchy state.
- **Operations**: Duplicate (`Ctrl+D`), Delete (`Delete` / `Backspace`), Group into Container (`Ctrl+G`), Ungroup (`Ctrl+Shift+G`), Z-order adjustment (Bring Forward, Send Backward), and Alignment tools (Left, Center, Right, Top, Middle, Bottom).

---

## 3. 3.0 Greenfield Architecture & Decomposition

In `bbs-VP2`, the creator was authored as a **4,057-line single monolithic class** (`UICreatorOverlayPanel.java`). Under **BBS CML 3.0 Architecture Standards** (§3.2 LOC limits & §4.2 Orchestrator pattern), the subsystem is decomposed into focused collaborators:

```
src/client/java/mchorse/bbs_mod/ui/utility/inspector/
├── UICreatorOverlayPanel.java     <-- Orchestrator: wires top bar, modal dialogues, and collaborators (~450 LOC)
├── UICreatorCanvas.java           <-- Viewport: pan/zoom, grid, ratio bounds, event dispatch (~500 LOC)
├── UICreatorPropertiesPanel.java  <-- Sidebar: context-sensitive property sections (~700 LOC)
├── UICreatorHierarchyPanel.java   <-- Tree view: depth indentation, BBS icons, reparenting (~350 LOC)
├── UICreatorPalette.java          <-- Toolbox: categorized widget spawn palette (~250 LOC)
├── UICreatorOperations.java       <-- Actions: alignment, duplicate, grouping, z-order (~250 LOC)
├── UICreatorGizmo.java            <-- 2D Transform Gizmo: 8 handles, multi-drag, magnetic snapping (~350 LOC)
├── UICreatorHistory.java          <-- Undo / Redo snapshot stack (~90 LOC)
├── UICreatorContainer.java        <-- Grouping container element (~90 LOC)
├── UICreatorImage.java            <-- Texture / image element (~160 LOC)
├── UICreatorShape.java            <-- Vector shape primitive element (~130 LOC)
├── UICreatorExporter.java         <-- Java code generation & MapType serializer (~800 LOC)
├── UICreatorImporter.java         <-- Java code parser, live screen capture, templates (~900 LOC)
├── UIOpenUIOverlayPanel.java      <-- Modal for saved projects, templates, and code paste (~450 LOC)
├── UIInspectorOverlayPanel.java   <-- Live screen element inspector sidebar (~250 LOC)
└── UIInspectorExporter.java       <-- Live element code snippet exporter (~80 LOC)
```

---

## 4. 2D Transform Gizmo (`UICreatorGizmo`)

The 2D Gizmo is a standalone, reusable manipulation engine designed cleanly from scratch for BBS CML 3.0 without relying on legacy code or external forks.

### Responsibilities
1. **Target Selection**: Single element target or multi-selection `Set<UIElement>`.
2. **8 Sizing Handles**:
   - Corner handles: NW, NE, SE, SW (bidirectional resizing).
   - Edge handles: N, S, E, W (cardinal single-axis resizing).
3. **Move Body**: Dragging within the selection boundary translates the selection.
4. **Magnetic Snapping**:
   - Calculates candidate alignment lines against canvas bounds and sibling element boundaries.
   - Snaps element bounds when within threshold distance (default 5px) and renders dynamic cyan/magenta alignment guide lines.
5. **Multi-Selection Transform**: Computes an aggregate bounding box enclosing all selected elements; resizing or moving scales and shifts child positions proportionally.
6. **Container Reordering**: When dragging an element over an auto-layout container (`Row` or `Column`), computes insertion drop slots and displays drop-indicator lines.

---

## 5. Persistence & Project Workflow

- **Export Folder**: `run/bbs_export/` in the local game environment.
- **File Format**: Generates `.java` files containing compilation-ready BBS UI code.
- **Embedded Metadata**: Appends a trailing block comment with encoded `MapType` JSON:
  ```java
  /* BBS_UI_CREATOR_DATA:{"elements":[...],"mode":1,"title":"MyPanel","ratio":0} */
  ```
- **Live Re-import**: Opening a saved `.java` file immediately extracts the metadata block for 100% lossless reconstruction of component trees and settings. If metadata is absent (e.g. hand-written code), the fallback AST/Regex parser reconstructs recognizable BBS elements.
