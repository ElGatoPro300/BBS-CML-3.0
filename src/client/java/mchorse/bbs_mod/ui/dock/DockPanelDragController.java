package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller for dock panel dragging, floating ghost card rendering,
 * drop zone snapping preview, and tree mutation on drop.
 */
public class DockPanelDragController
{
    public static final float DRAG_HANDLE_HEIGHT_NORM = 0.02F;
    public static final float DRAG_HANDLE_TOP_OFFSET_NORM = 0.01F;
    public static final int DROP_ZONE_CENTER = -1;
    public static final float DROP_EDGE_MARGIN = 0.2F;

    private final FilmDockLayout layout;
    private final DockLayoutHost host;
    private final Map<String, UIDraggable> dragHandlesById = new LinkedHashMap<>();

    private String draggingPanelId;
    private String dropTargetPanelId;
    private int dropTargetZone = DROP_ZONE_CENTER;

    public DockPanelDragController(FilmDockLayout layout, DockLayoutHost host)
    {
        this.layout = layout;
        this.host = host;
    }

    public Map<String, UIDraggable> getDragHandlesById()
    {
        return this.dragHandlesById;
    }

    public String getDraggingPanelId()
    {
        return this.draggingPanelId;
    }

    public void installDragHandles()
    {
        UIElement editor = this.host.getDockParent();

        for (String id : this.host.getDockPanels().keySet())
        {
            this.registerPanel(id);
        }
    }

    public void registerPanel(String id)
    {
        if (!this.dragHandlesById.containsKey(id))
        {
            UIDraggable handle = this.createPanelDragHandle(id);
            this.dragHandlesById.put(id, handle);
            this.host.getDockParent().add(handle);
        }
    }

    public void unregisterPanel(String id)
    {
        UIDraggable handle = this.dragHandlesById.remove(id);
        if (handle != null)
        {
            handle.removeFromParent();
        }
    }

    public void applyDragHandleBoundsFromStacks(List<DockStackInfo> stackInfos)
    {
        for (UIDraggable handle : this.dragHandlesById.values())
        {
            handle.setVisible(false);
        }

        UIElement editor = this.host.getDockParent();

        for (DockStackInfo info : stackInfos)
        {
            UIDraggable handle = this.dragHandlesById.get(info.activePanelId);

            if (handle == null)
            {
                continue;
            }

            if (this.layout.hasHeader(info))
            {
                handle.relative(editor).x(info.x + info.w, -20).y(info.y).w(20).h(FilmDockLayout.DOCK_STACK_TABS_HEIGHT_PX);
            }
            else
            {
                handle.relative(editor).x(info.x).y(info.y + DRAG_HANDLE_TOP_OFFSET_NORM)
                    .w(info.w).h(DRAG_HANDLE_HEIGHT_NORM);
            }
            handle.setVisible(!this.host.isLayoutLocked());
        }
    }

    public void updateDragHandleVisibility(boolean contentActive)
    {
        for (Map.Entry<String, UIDraggable> entry : this.dragHandlesById.entrySet())
        {
            DockStackInfo stack = this.layout.getDockStackByPanelId().get(entry.getKey());
            boolean active = stack != null && entry.getKey().equals(stack.activePanelId);

            entry.getValue().setVisible(contentActive && !this.host.isLayoutLocked() && active);
        }
    }

    public void startPanelDrag(String panelId, int mouseX, int mouseY)
    {
        if (this.host.isLayoutLocked() || this.layout.isMaximized() || panelId == null)
        {
            return;
        }

        this.draggingPanelId = panelId;
        this.updatePanelDrag(mouseX, mouseY);
    }

    public void updatePanelDrag(int mouseX, int mouseY)
    {
        if (this.draggingPanelId == null)
        {
            return;
        }

        this.dropTargetPanelId = null;
        this.dropTargetZone = DROP_ZONE_CENTER;

        for (DockStackTabs tabs : this.layout.getDockStackTabs())
        {
            if (tabs.isVisible() && tabs.area.isInside(mouseX, mouseY))
            {
                String targetPanelId = tabs.getPanelIdAt(mouseX);

                if (targetPanelId != null && !targetPanelId.equals(this.draggingPanelId))
                {
                    this.dropTargetPanelId = targetPanelId;
                    this.dropTargetZone = DROP_ZONE_CENTER;

                    return;
                }
            }
        }

        for (Map.Entry<String, UIElement> e : this.host.getDockPanels().entrySet())
        {
            if (!e.getValue().isVisible() || e.getKey().equals(this.draggingPanelId))
            {
                continue;
            }

            if (e.getValue().area.isInside(mouseX, mouseY))
            {
                this.dropTargetPanelId = e.getKey();
                this.dropTargetZone = this.computeDropZone(e.getValue().area, mouseX, mouseY);

                return;
            }
        }
    }

    public void endPanelDrag()
    {
        if (this.draggingPanelId != null && this.dropTargetPanelId != null && !this.draggingPanelId.equals(this.dropTargetPanelId))
        {
            this.applyPanelDropResult(this.draggingPanelId, this.dropTargetPanelId, this.dropTargetZone);
        }

        this.clearPanelDragState();
    }

    public void clearPanelDragState()
    {
        this.draggingPanelId = null;
        this.dropTargetPanelId = null;
        this.dropTargetZone = DROP_ZONE_CENTER;
    }

    public void render(UIContext context)
    {
        if (this.host.isLayoutLocked() || this.layout.isMaximized() || this.draggingPanelId == null)
        {
            return;
        }

        if (this.dropTargetPanelId != null)
        {
            UIElement target = this.host.getDockPanels().get(this.dropTargetPanelId);

            if (target != null)
            {
                Area a = target.area;
                int border = BBSSettings.primaryColor(Colors.A100);
                int fill = BBSSettings.primaryColor(Colors.A25);

                if (this.dropTargetZone == DROP_ZONE_CENTER)
                {
                    this.renderDropZoneRect(context, a, border, fill);
                }
                else
                {
                    float m = DROP_EDGE_MARGIN;
                    int strip = 2;

                    switch (this.dropTargetZone)
                    {
                        case EditorLayoutNode.EDGE_LEFT:
                            context.batcher.box(a.x, a.y, a.x + (int) (a.w * m), a.ey(), fill);
                            context.batcher.box(a.x + (int) (a.w * m) - strip, a.y, a.x + (int) (a.w * m) + strip, a.ey(), border);
                            break;
                        case EditorLayoutNode.EDGE_RIGHT:
                            context.batcher.box(a.ex() - (int) (a.w * m), a.y, a.ex(), a.ey(), fill);
                            context.batcher.box(a.ex() - (int) (a.w * m) - strip, a.y, a.ex() - (int) (a.w * m) + strip, a.ey(), border);
                            break;
                        case EditorLayoutNode.EDGE_TOP:
                            context.batcher.box(a.x, a.y, a.ex(), a.y + (int) (a.h * m), fill);
                            context.batcher.box(a.x, a.y + (int) (a.h * m) - strip, a.ex(), a.y + (int) (a.h * m) + strip, border);
                            break;
                        case EditorLayoutNode.EDGE_BOTTOM:
                            context.batcher.box(a.x, a.ey() - (int) (a.h * m), a.ex(), a.ey(), fill);
                            context.batcher.box(a.x, a.ey() - (int) (a.h * m) - strip, a.ex(), a.ey() - (int) (a.h * m) + strip, border);
                            break;
                        default:
                            this.renderDropZoneRect(context, a, border, fill);
                            break;
                    }
                }
            }
        }

        this.renderFloatingPanelGhost(context);
    }

    private void renderFloatingPanelGhost(UIContext context)
    {
        Icon icon = this.host.getDockPanelIcon(this.draggingPanelId);
        IKey labelKey = this.host.getDockPanelLabel(this.draggingPanelId);
        String label = labelKey != null ? labelKey.get() : this.draggingPanelId;
        FontRenderer font = context.batcher.getFont();
        int textWidth = font.getWidth(label);
        int cardWidth = Math.max(120, textWidth + 36);
        int cardHeight = 22;
        int x = context.mouseX - cardWidth / 2;
        int y = context.mouseY - cardHeight / 2;

        context.batcher.box(x + 2, y + 2, x + cardWidth + 2, y + cardHeight + 2, 0x66000000);
        context.batcher.box(x, y, x + cardWidth, y + cardHeight, 0xee222222);

        int border = BBSSettings.primaryColor(Colors.A100);

        context.batcher.box(x, y, x + cardWidth, y + 1, border);
        context.batcher.box(x, y + cardHeight - 1, x + cardWidth, y + cardHeight, border);
        context.batcher.box(x, y, x + 1, y + cardHeight, border);
        context.batcher.box(x + cardWidth - 1, y, x + cardWidth, y + cardHeight, border);

        if (icon != null)
        {
            context.batcher.icon(icon, Colors.WHITE, x + 11, y + cardHeight / 2, 0.5F, 0.5F);
        }

        context.batcher.text(label, x + 23, y + (cardHeight - font.getHeight()) / 2, Colors.WHITE);
    }

    private void applyPanelDropResult(String dragId, String targetId, int zone)
    {
        EditorLayoutNode root = this.host.getLayoutRoot();
        EditorLayoutNode newRoot = zone == DROP_ZONE_CENTER
            ? EditorLayoutNode.copyWithInsertStackAt(root, targetId, dragId)
            : EditorLayoutNode.copyWithInsertSplitAt(root, targetId, dragId, zone);

        if (newRoot != null && newRoot != root)
        {
            this.layout.pushLayoutUndoSnapshot();
            newRoot = EditorLayoutNode.copyWithStackActivePanel(newRoot, targetId, dragId);
            this.host.setLayoutRoot(newRoot);
            this.layout.setup(true);
            this.layout.activateDockStackTab(targetId, dragId);
        }
    }

    private UIDraggable createPanelDragHandle(String panelId)
    {
        UIDraggable handle = new UIDraggable((context) ->
        {
            if (this.draggingPanelId == null)
            {
                this.startPanelDrag(panelId, context.mouseX, context.mouseY);
            }
            else
            {
                this.updatePanelDrag(context.mouseX, context.mouseY);
            }
        });

        handle.dragEnd(this::endPanelDrag);
        handle.hoverOnly().rendering((context) -> this.renderPanelDragHandle(context, handle));

        return handle;
    }

    private void renderPanelDragHandle(UIContext context, UIDraggable handle)
    {
        boolean active = handle.area.isInside(context) || handle.isDragging();
        int color = active ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.6F);
        int cx = handle.area.mx();
        int cy = handle.area.my();

        context.batcher.icon(Icons.ALL_DIRECTIONS, color, cx, cy, 0.5F, 0.5F);
    }

    private int computeDropZone(Area area, int mouseX, int mouseY)
    {
        int ax = area.x;
        int ay = area.y;
        int aw = area.w;
        int ah = area.h;
        float nx = aw <= 0 ? 0.5F : (mouseX - ax) / (float) aw;
        float ny = ah <= 0 ? 0.5F : (mouseY - ay) / (float) ah;

        if (nx < DROP_EDGE_MARGIN)
        {
            return EditorLayoutNode.EDGE_LEFT;
        }

        if (nx > 1F - DROP_EDGE_MARGIN)
        {
            return EditorLayoutNode.EDGE_RIGHT;
        }

        if (ny < DROP_EDGE_MARGIN)
        {
            return EditorLayoutNode.EDGE_TOP;
        }

        if (ny > 1F - DROP_EDGE_MARGIN)
        {
            return EditorLayoutNode.EDGE_BOTTOM;
        }

        return DROP_ZONE_CENTER;
    }

    private void renderDropZoneRect(UIContext context, Area a, int border, int fill)
    {
        context.batcher.box(a.x, a.y, a.ex(), a.ey(), fill);

        int t = 2;

        context.batcher.box(a.x, a.y, a.ex(), a.y + t, border);
        context.batcher.box(a.x, a.ey() - t, a.ex(), a.ey(), border);
        context.batcher.box(a.x, a.y, a.x + t, a.ey(), border);
        context.batcher.box(a.ex() - t, a.y, a.ex(), a.ey(), border);
    }
}
