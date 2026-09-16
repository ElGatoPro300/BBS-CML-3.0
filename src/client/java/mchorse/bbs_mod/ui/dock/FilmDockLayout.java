package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared dock layout controller: splitter handles, stack tabs, panel drag/drop, and
 * panel bounds via {@link EditorLayoutApplier}. Editors implement {@link DockLayoutHost}.
 */
public class FilmDockLayout
{
    public static final float DRAG_HANDLE_HEIGHT_NORM = 0.02F;
    public static final float DRAG_HANDLE_TOP_OFFSET_NORM = 0.01F;
    public static final int SPLITTER_HANDLE_PX = 6;
    public static final int DROP_ZONE_CENTER = -1;
    public static final float DROP_EDGE_MARGIN = 0.2F;
    public static final int EDITOR_MIN_SIZE_FOR_PX_HANDLES = 10;
    public static final int DOCK_STACK_TABS_HEIGHT_PX = 20;

    private final DockLayoutHost host;
    private final Map<String, UIDraggable> dragHandlesById = new LinkedHashMap<>();
    private final List<UIDraggable> splitterHandles = new ArrayList<>();
    private final List<EditorLayoutNode.SplitterHandleInfo> splitterHandleInfos = new ArrayList<>();
    private final List<DockStackTabs> dockStackTabs = new ArrayList<>();
    private final Map<String, DockStackInfo> dockStackByPanelId = new HashMap<>();

    private String draggingPanelId;
    private String dropTargetPanelId;
    private int dropTargetZone = DROP_ZONE_CENTER;

    public FilmDockLayout(DockLayoutHost host)
    {
        this.host = host;
    }

    public Map<String, DockStackInfo> getDockStackByPanelId()
    {
        return this.dockStackByPanelId;
    }

    public List<DockStackTabs> getDockStackTabs()
    {
        return this.dockStackTabs;
    }

    public boolean isAnySplitterDragging()
    {
        for (UIDraggable handle : this.splitterHandles)
        {
            if (handle.isDragging())
            {
                return true;
            }
        }

        return false;
    }

    public void syncSplitterHandleBoundsIfReady()
    {
        UIElement editor = this.host.getDockParent();

        if (editor.area.w < EDITOR_MIN_SIZE_FOR_PX_HANDLES || editor.area.h < EDITOR_MIN_SIZE_FOR_PX_HANDLES)
        {
            return;
        }

        if (!this.host.isLayoutLocked() && this.splitterHandles.size() == this.splitterHandleInfos.size())
        {
            this.syncSplitterHandleBounds();
        }
    }

    public void installDragHandles()
    {
        UIElement editor = this.host.getDockParent();

        for (String id : this.host.getDockPanels().keySet())
        {
            UIDraggable handle = this.createPanelDragHandle(id);

            this.dragHandlesById.put(id, handle);
            editor.add(handle);
        }
    }

    public void renderDropZoneHighlight(UIContext context)
    {
        if (this.host.isLayoutLocked() || this.draggingPanelId == null || this.dropTargetPanelId == null)
        {
            return;
        }

        UIElement target = this.host.getDockPanels().get(this.dropTargetPanelId);

        if (target == null)
        {
            return;
        }

        Area a = target.area;
        int border = BBSSettings.primaryColor(Colors.A50);
        int fill = BBSSettings.primaryColor(Colors.A25);

        if (this.dropTargetZone == DROP_ZONE_CENTER)
        {
            this.renderDropZoneRect(context, a, border, fill);

            return;
        }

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

    public void clearPanelDragState()
    {
        this.draggingPanelId = null;
        this.dropTargetPanelId = null;
        this.dropTargetZone = DROP_ZONE_CENTER;
    }

    public void activateDockStackTab(String stackPanelId, String panelId)
    {
        if (stackPanelId == null || panelId == null)
        {
            return;
        }

        EditorLayoutNode root = this.host.getLayoutRoot();
        EditorLayoutNode next = EditorLayoutNode.copyWithStackActivePanel(root, stackPanelId, panelId);

        if (next != root)
        {
            this.host.setLayoutRoot(next);
            this.setup(true);
        }
    }

    public boolean cycleDockStackTab(int offset)
    {
        if (offset == 0)
        {
            return false;
        }

        DockStackInfo stack = this.resolveDockStackForKeyboardCycle();

        if (stack == null || !stack.isStacked() || stack.panelIds.isEmpty())
        {
            return false;
        }

        int currentIndex = stack.panelIds.indexOf(stack.activePanelId);

        if (currentIndex < 0)
        {
            currentIndex = 0;
        }

        int size = stack.panelIds.size();
        int nextIndex = (currentIndex + offset) % size;

        if (nextIndex < 0)
        {
            nextIndex += size;
        }

        this.activateDockStackTab(stack.getAnchorPanelId(), stack.panelIds.get(nextIndex));

        return true;
    }

    public void setup(boolean resize)
    {
        EditorLayoutNode originalRoot = this.host.getLayoutRoot();
        EditorLayoutNode root = this.host.ensureRequiredPanels(originalRoot);

        if (root != originalRoot)
        {
            this.host.setLayoutRoot(root);
        }

        List<EditorLayoutNode.SplitterNode> splitters = this.host.getSplitters();
        UIElement editor = this.host.getDockParent();
        Map<String, UIElement> panels = this.host.getDockPanels();

        if (!this.host.isLayoutLocked() && resize && splitters.size() == this.splitterHandles.size())
        {
            this.updateBoundsOnly(root);
            this.host.requestDockResize();

            return;
        }

        List<DockStackInfo> stackInfos = DockStackCollector.collect(root);

        for (UIElement el : panels.values())
        {
            el.resetFlex();
        }

        for (UIDraggable h : this.splitterHandles)
        {
            h.removeFromParent();
        }

        this.splitterHandles.clear();

        for (DockStackTabs tabs : this.dockStackTabs)
        {
            tabs.removeFromParent();
        }

        this.dockStackTabs.clear();
        this.dockStackByPanelId.clear();

        for (UIDraggable h : this.dragHandlesById.values())
        {
            h.resetFlex();
        }

        this.applyPanelBoundsFromStacks(root, stackInfos);
        this.rebuildDockStackTabs(stackInfos);

        if (this.host.isLayoutLocked())
        {
            for (UIDraggable h : this.dragHandlesById.values())
            {
                h.setVisible(false);
            }
        }
        else
        {
            this.splitterHandleInfos.clear();
            EditorLayoutNode.computeSplitterHandles(root, 0F, 0F, 1F, 1F, this.splitterHandleInfos);

            for (int i = 0; i < splitters.size(); i++)
            {
                final int index = i;
                UIDraggable handle = new UIDraggable((context) ->
                {
                    float ratio = this.getSplitterRatioFromMouse(index, context.mouseX, context.mouseY);

                    if (ratio >= 0F)
                    {
                        this.host.setSplitterRatio(index, ratio);
                        this.setup(true);
                    }
                });

                handle.hoverOnly().dragEnd(this.host::onSplitterDragEnd);
                handle.reference(() -> this.getSplitterHandleReferencePosition(index, splitters));
                handle.rendering((context) -> this.renderSplitter(context, index));
                this.applySplitterHandleBounds(handle, this.splitterHandleInfos.get(index));
                this.splitterHandles.add(handle);

                IUIElement insertAfter = index == 0
                    ? this.host.getSplitterInsertAnchor()
                    : this.splitterHandles.get(index - 1);

                editor.addAfter(insertAfter, handle);
            }

            this.applyDragHandleBoundsFromStacks(stackInfos);
        }

        this.host.onDockLayoutApplied();

        if (resize)
        {
            this.host.requestDockResize();
        }
    }

    public void updateDragHandleVisibility(boolean contentActive)
    {
        for (Map.Entry<String, UIDraggable> entry : this.dragHandlesById.entrySet())
        {
            DockStackInfo stack = this.dockStackByPanelId.get(entry.getKey());
            boolean active = stack != null && entry.getKey().equals(stack.activePanelId);

            entry.getValue().setVisible(contentActive && !this.host.isLayoutLocked() && active);
        }

        for (DockStackTabs tabs : this.dockStackTabs)
        {
            tabs.setVisible(contentActive);
        }
    }

    public boolean isDockPanelActive(String panelId)
    {
        DockStackInfo stack = this.dockStackByPanelId.get(panelId);

        return stack != null && panelId.equals(stack.activePanelId);
    }

    private DockStackInfo resolveDockStackForKeyboardCycle()
    {
        UIContext context = this.host.getDockContext();

        if (context == null)
        {
            return null;
        }

        for (DockStackTabs tabs : this.dockStackTabs)
        {
            if (!tabs.isVisible() || !tabs.area.isInside(context.mouseX, context.mouseY))
            {
                continue;
            }

            DockStackInfo hoveredStack = this.dockStackByPanelId.get(tabs.getAnchorPanelId());

            if (hoveredStack != null && hoveredStack.isStacked())
            {
                return hoveredStack;
            }
        }

        for (Map.Entry<String, UIElement> entry : this.host.getDockPanels().entrySet())
        {
            UIElement panel = entry.getValue();

            if (!panel.isVisible() || !panel.area.isInside(context.mouseX, context.mouseY))
            {
                continue;
            }

            DockStackInfo stack = this.dockStackByPanelId.get(entry.getKey());

            if (stack != null && stack.isStacked())
            {
                return stack;
            }
        }

        return null;
    }

    private void updateBoundsOnly(EditorLayoutNode root)
    {
        List<DockStackInfo> stackInfos = DockStackCollector.collect(root);

        this.applyPanelBoundsFromStacks(root, stackInfos);

        if (!this.updateDockStackTabsBoundsOnly(stackInfos))
        {
            this.rebuildDockStackTabs(stackInfos);
        }

        this.splitterHandleInfos.clear();
        EditorLayoutNode.computeSplitterHandles(root, 0F, 0F, 1F, 1F, this.splitterHandleInfos);
        this.syncSplitterHandleBounds();
        this.applyDragHandleBoundsFromStacks(stackInfos);
        this.host.onDockLayoutApplied();
    }

    private void applyPanelBoundsFromStacks(EditorLayoutNode root, List<DockStackInfo> stackInfos)
    {
        this.dockStackByPanelId.clear();

        Map<String, Integer> topInsets = new HashMap<>();

        for (DockStackInfo info : stackInfos)
        {
            int topOffset = info.isStacked() ? DOCK_STACK_TABS_HEIGHT_PX : 0;

            for (String panelId : info.panelIds)
            {
                this.dockStackByPanelId.put(panelId, info);

                if (topOffset != 0)
                {
                    topInsets.put(panelId, topOffset);
                }
            }
        }

        EditorLayoutApplier.apply(root, this.host.getDockParent(), this.host.getDockPanels(), topInsets);
    }

    private void rebuildDockStackTabs(List<DockStackInfo> stackInfos)
    {
        UIElement editor = this.host.getDockParent();

        for (DockStackTabs tabs : this.dockStackTabs)
        {
            tabs.removeFromParent();
        }

        this.dockStackTabs.clear();

        for (DockStackInfo info : stackInfos)
        {
            if (!info.isStacked())
            {
                continue;
            }

            DockStackTabs tabs = new DockStackTabs(this::activateDockStackTab, this.host::getDockPanelIcon);

            tabs.configure(info);
            tabs.relative(editor).x(info.x).y(info.y).w(info.w).h(DOCK_STACK_TABS_HEIGHT_PX);
            this.dockStackTabs.add(tabs);
            editor.add(tabs);
        }
    }

    private boolean updateDockStackTabsBoundsOnly(List<DockStackInfo> stackInfos)
    {
        List<DockStackInfo> stackedInfos = new ArrayList<>();

        for (DockStackInfo info : stackInfos)
        {
            if (info.isStacked())
            {
                stackedInfos.add(info);
            }
        }

        if (stackedInfos.size() != this.dockStackTabs.size())
        {
            return false;
        }

        for (int i = 0; i < stackedInfos.size(); i++)
        {
            if (!this.dockStackTabs.get(i).matches(stackedInfos.get(i)))
            {
                return false;
            }
        }

        UIElement editor = this.host.getDockParent();

        for (int i = 0; i < stackedInfos.size(); i++)
        {
            DockStackTabs tabs = this.dockStackTabs.get(i);
            DockStackInfo info = stackedInfos.get(i);

            tabs.configure(info);
            tabs.relative(editor).x(info.x).y(info.y).w(info.w).h(DOCK_STACK_TABS_HEIGHT_PX);
        }

        return true;
    }

    private void applyDragHandleBoundsFromStacks(List<DockStackInfo> stackInfos)
    {
        for (UIDraggable handle : this.dragHandlesById.values())
        {
            handle.setVisible(false);
        }

        UIElement editor = this.host.getDockParent();
        int editorHeight = Math.max(1, editor.area.h);

        for (DockStackInfo info : stackInfos)
        {
            UIDraggable handle = this.dragHandlesById.get(info.activePanelId);

            if (handle == null)
            {
                continue;
            }

            float tabsOffset = info.isStacked() ? (float) DOCK_STACK_TABS_HEIGHT_PX / editorHeight : 0F;

            handle.relative(editor)
                .x(info.x)
                .y(info.y + tabsOffset + DRAG_HANDLE_TOP_OFFSET_NORM)
                .w(info.w)
                .h(DRAG_HANDLE_HEIGHT_NORM);
            handle.setVisible(!this.host.isLayoutLocked());
        }
    }

    private void applySplitterHandleBounds(UIDraggable handle, EditorLayoutNode.SplitterHandleInfo info)
    {
        UIElement editor = this.host.getDockParent();
        int ew = editor.area.w;
        int eh = editor.area.h;

        if (ew < EDITOR_MIN_SIZE_FOR_PX_HANDLES || eh < EDITOR_MIN_SIZE_FOR_PX_HANDLES)
        {
            handle.relative(editor).x(info.hx).y(info.hy).w(info.hw).h(info.hh);

            return;
        }

        if (info.horizontal)
        {
            float centerY = info.hy + info.hh * 0.5F;
            float hyNew = centerY - (SPLITTER_HANDLE_PX / (2F * eh));

            handle.relative(editor).x(info.hx).y(hyNew).w(info.hw).h(SPLITTER_HANDLE_PX);
        }
        else
        {
            float centerX = info.hx + info.hw * 0.5F;
            float hxNew = centerX - (SPLITTER_HANDLE_PX / (2F * ew));

            handle.relative(editor).x(hxNew).y(info.hy).w(SPLITTER_HANDLE_PX).h(info.hh);
        }
    }

    private void syncSplitterHandleBounds()
    {
        for (int i = 0; i < this.splitterHandles.size() && i < this.splitterHandleInfos.size(); i++)
        {
            this.applySplitterHandleBounds(this.splitterHandles.get(i), this.splitterHandleInfos.get(i));
        }
    }

    private float getSplitterRatioFromMouse(int index, int mouseX, int mouseY)
    {
        if (index < 0 || index >= this.splitterHandleInfos.size())
        {
            return -1F;
        }

        EditorLayoutNode.SplitterHandleInfo info = this.splitterHandleInfos.get(index);
        UIElement editor = this.host.getDockParent();
        int ex = editor.area.x;
        int ey = editor.area.y;
        int ew = Math.max(1, editor.area.w);
        int eh = Math.max(1, editor.area.h);
        float ratio = info.horizontal
            ? (mouseY - (ey + info.py * eh)) / (info.ph * eh)
            : (mouseX - (ex + info.px * ew)) / (info.pw * ew);

        return MathUtils.clamp(ratio, 0.05F, 0.95F);
    }

    private Vector2i getSplitterHandleReferencePosition(int index, List<EditorLayoutNode.SplitterNode> splitters)
    {
        UIElement editor = this.host.getDockParent();

        if (index < 0 || index >= this.splitterHandleInfos.size() || index >= splitters.size())
        {
            return new Vector2i(editor.area.x, editor.area.y);
        }

        EditorLayoutNode.SplitterHandleInfo info = this.splitterHandleInfos.get(index);
        float r = splitters.get(index).getRatio();
        int ex = editor.area.x;
        int ey = editor.area.y;
        int ew = Math.max(1, editor.area.w);
        int eh = Math.max(1, editor.area.h);
        int hx = ex + (int) ((info.px + (info.horizontal ? info.pw * 0.5F : r * info.pw)) * ew);
        int hy = ey + (int) ((info.py + (info.horizontal ? r * info.ph : info.ph * 0.5F)) * eh);

        return new Vector2i(hx, hy);
    }

    private void renderSplitter(UIContext context, int index)
    {
        if (index < 0 || index >= this.splitterHandles.size() || index >= this.splitterHandleInfos.size())
        {
            return;
        }

        UIDraggable splitter = this.splitterHandles.get(index);
        EditorLayoutNode.SplitterHandleInfo info = this.splitterHandleInfos.get(index);
        boolean active = splitter.area.isInside(context) || splitter.isDragging();
        int lineColor = active ? BBSSettings.primaryColor(Colors.A50) : 0x22ffffff;

        if (active)
        {
            context.batcher.box(splitter.area.x, splitter.area.y, splitter.area.ex(), splitter.area.ey(), lineColor);
        }

        if (info.horizontal)
        {
            int cy = splitter.area.y + splitter.area.h / 2;

            context.batcher.box(splitter.area.x, cy - 1, splitter.area.ex(), cy + 1, lineColor);
        }
        else
        {
            int cx = splitter.area.x + splitter.area.w / 2;

            context.batcher.box(cx - 1, splitter.area.y, cx + 1, splitter.area.ey(), lineColor);
        }
    }

    private void applyPanelDropResult(String dragId, String targetId, int zone)
    {
        EditorLayoutNode root = this.host.getLayoutRoot();
        EditorLayoutNode newRoot = zone == DROP_ZONE_CENTER
            ? EditorLayoutNode.copyWithInsertStackAt(root, targetId, dragId)
            : EditorLayoutNode.copyWithInsertSplitAt(root, targetId, dragId, zone);

        if (newRoot != null && newRoot != root)
        {
            this.host.setLayoutRoot(newRoot);
            this.setup(true);
        }
    }

    private UIDraggable createPanelDragHandle(String panelId)
    {
        UIDraggable handle = new UIDraggable((context) ->
        {
            if (this.draggingPanelId == null)
            {
                this.draggingPanelId = panelId;
            }

            this.dropTargetPanelId = null;
            this.dropTargetZone = DROP_ZONE_CENTER;

            for (DockStackTabs tabs : this.dockStackTabs)
            {
                if (tabs.isVisible() && tabs.area.isInside(context.mouseX, context.mouseY))
                {
                    String targetPanelId = tabs.getPanelIdAt(context.mouseX);

                    if (targetPanelId != null)
                    {
                        this.dropTargetPanelId = targetPanelId;
                        this.dropTargetZone = DROP_ZONE_CENTER;

                        return;
                    }

                    break;
                }
            }

            for (Map.Entry<String, UIElement> e : this.host.getDockPanels().entrySet())
            {
                if (!e.getValue().isVisible())
                {
                    continue;
                }

                if (e.getValue().area.isInside(context.mouseX, context.mouseY))
                {
                    this.dropTargetPanelId = e.getKey();
                    this.dropTargetZone = this.computeDropZone(e.getValue().area, context.mouseX, context.mouseY);

                    break;
                }
            }
        });

        handle.dragEnd(() ->
        {
            if (this.draggingPanelId == null || this.dropTargetPanelId == null || this.draggingPanelId.equals(this.dropTargetPanelId))
            {
                this.clearPanelDragState();

                return;
            }

            this.applyPanelDropResult(this.draggingPanelId, this.dropTargetPanelId, this.dropTargetZone);
            this.clearPanelDragState();
        });
        handle.hoverOnly().rendering((context) -> this.renderPanelDragHandle(context, handle));

        return handle;
    }

    private void renderPanelDragHandle(UIContext context, UIDraggable handle)
    {
        boolean active = handle.area.isInside(context) || handle.isDragging();
        int color = active ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.6F);
        int cx = handle.area.mx();
        int cy = handle.area.y + handle.area.h / 2 + 4;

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
