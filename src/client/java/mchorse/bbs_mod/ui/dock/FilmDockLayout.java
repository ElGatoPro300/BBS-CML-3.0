package mchorse.bbs_mod.ui.dock;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.ui.DockPlacementMath;
import mchorse.bbs_mod.settings.values.ui.EditorLayoutNode;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UIDraggable;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/**
 * Shared dock layout controller: splitter handles, stack tabs, panel drag/drop, and
 * panel bounds via {@link EditorLayoutApplier}. Editors implement {@link DockLayoutHost}.
 */
public class FilmDockLayout
{
    public static final int SPLITTER_HANDLE_PX = 6;
    private static final int LAYOUT_UNDO_CAP = 32;
    static final int PANEL_HALF_GAP = 1;
    public static final int EDITOR_MIN_SIZE_FOR_PX_HANDLES = 10;
    public static final int DOCK_STACK_TABS_HEIGHT_PX = 20;

    private final DockLayoutHost host;
    private final DockPanelDragController dragController;
    private final List<UIDraggable> splitterHandles = new ArrayList<>();
    private final List<EditorLayoutNode.SplitterHandleInfo> splitterHandleInfos = new ArrayList<>();
    private final List<DockStackTabs> dockStackTabs = new ArrayList<>();
    private final Map<String, DockStackInfo> dockStackByPanelId = new HashMap<>();

    private int viewportWidth = -1;
    private int viewportHeight = -1;

    private final List<DockLayoutSnapshot> layoutUndo = new ArrayList<>();
    private EditorLayoutNode splitterDragUndoRoot;
    private String maximizedPanelId;
    private final DockPlacementMath.SplitterDrag splitterDrag = new DockPlacementMath.SplitterDrag();

    public FilmDockLayout(DockLayoutHost host)
    {
        this.host = host;
        this.dragController = new DockPanelDragController(this, host);
    }

    public DockLayoutHost getHost()
    {
        return this.host;
    }

    public DockPanelDragController getDragController()
    {
        return this.dragController;
    }

    public boolean isLayoutLocked()
    {
        return this.host.isLayoutLocked();
    }

    public boolean isMaximized()
    {
        return this.maximizedPanelId != null;
    }

    /** Call before preset/reset/hide mutations so layout undo can restore the prior state. */
    public void pushLayoutUndoSnapshot()
    {
        this.pushLayoutUndo(this.host.getLayoutRoot());
    }

    public boolean undoLayout()
    {
        if (this.layoutUndo.isEmpty())
        {
            return false;
        }

        DockLayoutSnapshot snapshot = this.layoutUndo.remove(this.layoutUndo.size() - 1);

        this.maximizedPanelId = null;
        this.clearPanelDragState();
        this.clearSplitterDragUndo();
        this.host.setHiddenDockPanels(new HashSet<>(snapshot.hidden));
        this.host.setLayoutRoot(snapshot.root);
        this.setup(true);

        return true;
    }

    public boolean toggleMaximizeUnderCursor()
    {
        if (!this.host.isDockLayoutInteractionEnabled())
        {
            return false;
        }

        if (this.maximizedPanelId != null)
        {
            this.toggleMaximizePanel(this.maximizedPanelId);

            return true;
        }

        UIContext context = this.host.getDockContext();

        if (context == null)
        {
            return false;
        }

        for (Map.Entry<String, UIElement> entry : this.host.getDockPanels().entrySet())
        {
            UIElement panel = entry.getValue();

            if (panel.isVisible() && panel.area.isInside(context.mouseX, context.mouseY))
            {
                this.toggleMaximizePanel(entry.getKey());

                return true;
            }
        }

        return false;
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
        this.dragController.installDragHandles();
    }

    public void renderDropZoneHighlight(UIContext context)
    {
        this.renderPanelSeparators(context);
        this.dragController.render(context);
    }

    public void clearPanelDragState()
    {
        this.dragController.clearPanelDragState();
    }

    public void startPanelDrag(String panelId, int mouseX, int mouseY)
    {
        this.dragController.startPanelDrag(panelId, mouseX, mouseY);
    }

    public void updatePanelDrag(int mouseX, int mouseY)
    {
        this.dragController.updatePanelDrag(mouseX, mouseY);
    }

    public void endPanelDrag()
    {
        this.dragController.endPanelDrag();
    }

    public void activateDockStackTab(String stackPanelId, String panelId)
    {
        if (stackPanelId == null || panelId == null)
        {
            return;
        }

        this.host.onDockPanelActivated(panelId);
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

        return this.cycleStack(stack, offset);
    }

    /**
     * Cycle the stack under the cursor, or fall back to the first visible stacked group in the
     * layout (useful when the cursor sits over an unstacked preview viewport).
     */
    public boolean cycleAnyDockStackTab(int offset)
    {
        if (offset == 0)
        {
            return false;
        }

        if (this.cycleDockStackTab(offset))
        {
            return true;
        }

        for (DockStackTabs tabs : this.dockStackTabs)
        {
            if (!tabs.isVisible())
            {
                continue;
            }

            DockStackInfo stack = this.dockStackByPanelId.get(tabs.getAnchorPanelId());

            if (this.cycleStack(stack, offset))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Activate {@code panelId} inside whichever dock stack owns it (if stacked),
     * or simply focus it when it is mounted as a standalone dock cell.
     */
    public boolean activatePanelInDock(String panelId)
    {
        if (panelId == null)
        {
            return false;
        }

        DockStackInfo stack = this.dockStackByPanelId.get(panelId);

        if (stack == null)
        {
            return false;
        }

        if (stack.isStacked())
        {
            this.activateDockStackTab(stack.getAnchorPanelId(), panelId);
        }
        else
        {
            this.host.onDockPanelActivated(panelId);
        }

        return true;
    }

    /**
     * Return all panel IDs currently mounted in the active dock tree in their visual leaf/tab order.
     */
    public List<String> getOrderedPanelIds()
    {
        List<String> ordered = new ArrayList<>();
        EditorLayoutNode root = this.effectiveLayoutTree(this.host.getLayoutRoot());

        if (root == null)
        {
            return ordered;
        }

        for (DockStackInfo stack : DockStackCollector.collect(root))
        {
            ordered.addAll(stack.panelIds);
        }

        return ordered;
    }

    private boolean cycleStack(DockStackInfo stack, int offset)
    {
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

        EditorLayoutNode passRoot = this.effectiveLayoutTree(root);
        List<EditorLayoutNode.SplitterNode> splitters = new ArrayList<>();

        EditorLayoutNode.collectSplitters(passRoot, splitters);
        UIElement editor = this.host.getDockParent();
        Map<String, UIElement> panels = this.host.getDockPanels();

        if (!this.host.isLayoutLocked() && !this.isMaximized() && resize && this.matchesSplitterAxes(splitters))
        {
            this.updateBoundsOnly(root, passRoot);
            this.host.requestDockResize();

            return;
        }

        List<DockStackInfo> stackInfos = DockStackCollector.collect(passRoot);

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

        for (UIDraggable h : this.dragController.getDragHandlesById().values())
        {
            h.resetFlex();
        }

        this.applyPanelBoundsFromStacks(passRoot, stackInfos);
        this.rebuildDockStackTabs(stackInfos);
        this.splitterHandleInfos.clear();
        EditorLayoutNode.computeSplitterHandles(passRoot, 0F, 0F, 1F, 1F, this.splitterHandleInfos);

        if (this.host.isLayoutLocked() || this.isMaximized())
        {
            for (UIDraggable h : this.dragController.getDragHandlesById().values())
            {
                h.setVisible(false);
            }
        }
        else
        {
            for (int i = 0; i < splitters.size(); i++)
            {
                final int index = i;
                EditorLayoutNode.SplitterHandleInfo handleInfo = this.splitterHandleInfos.get(index);
                UIDraggable handle = new UIDraggable((context) ->
                {
                    float ratio = this.getSplitterRatioFromMouse(index, context.mouseX, context.mouseY);

                    if (ratio >= 0F && ratio != this.splitterHandleInfos.get(index).splitter.getRatio())
                    {
                        if (this.splitterDragUndoRoot == null)
                        {
                            this.splitterDragUndoRoot = this.host.getLayoutRoot();
                        }

                        this.host.setSplitterRatio(index, ratio);
                        this.setup(true);
                    }
                });

                handle.hoverOnly().dragEnd(() ->
                {
                    this.finishSplitterDragUndo();
                    this.host.onSplitterDragEnd();
                });
                handle.reference(() -> this.getSplitterHandleReferencePosition(index, splitters));
                handle.referenceAxis(!handleInfo.horizontal, handleInfo.horizontal);
                handle.cursors(
                    handleInfo.horizontal ? InputCodes.VRESIZE_CURSOR : InputCodes.HRESIZE_CURSOR,
                    handleInfo.horizontal ? InputCodes.VRESIZE_CURSOR : InputCodes.HRESIZE_CURSOR
                );
                handle.rendering((context) -> this.renderSplitter(context, index));
                this.applySplitterHandleBounds(handle, handleInfo);
                this.splitterHandles.add(handle);

                IUIElement insertAfter = index == 0
                    ? this.host.getSplitterInsertAnchor()
                    : this.splitterHandles.get(index - 1);

                editor.addAfter(insertAfter, handle);
            }

            this.dragController.applyDragHandleBoundsFromStacks(stackInfos);
        }

        this.host.onDockLayoutApplied();

        if (resize)
        {
            this.host.requestDockResize();
        }
    }

    public void updateDragHandleVisibility(boolean contentActive)
    {
        this.dragController.updateDragHandleVisibility(contentActive);

        for (DockStackTabs tabs : this.dockStackTabs)
        {
            tabs.setVisible(contentActive);
        }
    }

    public boolean isDockPanelActive(String panelId)
    {
        if (BBSModClient.getWindows().isDetached(this.host, panelId))
        {
            return true;
        }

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

    private void updateBoundsOnly(EditorLayoutNode root, EditorLayoutNode passRoot)
    {
        List<DockStackInfo> stackInfos = DockStackCollector.collect(passRoot);

        this.applyPanelBoundsFromStacks(passRoot, stackInfos);

        if (!this.updateDockStackTabsBoundsOnly(stackInfos))
        {
            this.rebuildDockStackTabs(stackInfos);
        }

        this.splitterHandleInfos.clear();
        EditorLayoutNode.computeSplitterHandles(passRoot, 0F, 0F, 1F, 1F, this.splitterHandleInfos);
        this.syncSplitterHandleBounds();
        this.dragController.applyDragHandleBoundsFromStacks(stackInfos);
        this.host.onDockLayoutApplied();
    }

    public void refreshViewport()
    {
        UIElement parent = this.host.getDockParent();

        if (this.viewportWidth != parent.area.w || this.viewportHeight != parent.area.h)
        {
            this.viewportWidth = parent.area.w;
            this.viewportHeight = parent.area.h;
            EditorLayoutNode root = this.host.getLayoutRoot();

            this.updateBoundsOnly(root, this.effectiveLayoutTree(root));
        }
    }

    private void applyPanelBoundsFromStacks(EditorLayoutNode passRoot, List<DockStackInfo> stackInfos)
    {
        this.dockStackByPanelId.clear();

        Map<String, Integer> topInsets = new HashMap<>();

        for (DockStackInfo info : stackInfos)
        {
            int topOffset = this.hasHeader(info) ? DOCK_STACK_TABS_HEIGHT_PX : 0;

            for (String panelId : info.panelIds)
            {
                this.dockStackByPanelId.put(panelId, info);

                if (topOffset != 0)
                {
                    topInsets.put(panelId, topOffset);
                }
            }
        }

        Map<String, UIElement> panels = this.host.getDockPanels();

        for (Map.Entry<String, UIElement> entry : panels.entrySet())
        {
            DockStackInfo stack = this.dockStackByPanelId.get(entry.getKey());
            boolean active = stack != null && entry.getKey().equals(stack.activePanelId);

            entry.getValue().setVisible(active);
        }

        EditorLayoutApplier.apply(passRoot, this.host.getDockParent(), panels, topInsets, PANEL_HALF_GAP);
    }

    private EditorLayoutNode effectiveLayoutTree(EditorLayoutNode root)
    {
        if (this.maximizedPanelId != null)
        {
            Map<String, UIElement> panels = this.host.getDockPanels();

            if (!panels.containsKey(this.maximizedPanelId) || this.host.getHiddenDockPanels().contains(this.maximizedPanelId))
            {
                this.maximizedPanelId = null;
            }
        }

        EditorLayoutNode result = this.maximizedPanelId == null ? root : new EditorLayoutNode.PanelNode(this.maximizedPanelId);

        return BBSModClient.getWindows().dockTree(this.host, result);
    }

    private void toggleMaximizePanel(String panelId)
    {
        this.maximizedPanelId = panelId.equals(this.maximizedPanelId) ? null : panelId;
        this.clearPanelDragState();
        this.clearSplitterDragUndo();
        this.setup(true);
    }

    private void pushLayoutUndo(EditorLayoutNode root)
    {
        this.layoutUndo.add(new DockLayoutSnapshot(root, new HashSet<>(this.host.getHiddenDockPanels())));

        while (this.layoutUndo.size() > LAYOUT_UNDO_CAP)
        {
            this.layoutUndo.remove(0);
        }
    }

    private void finishSplitterDragUndo()
    {
        if (this.splitterDragUndoRoot != null && this.splitterDragUndoRoot != this.host.getLayoutRoot())
        {
            this.pushLayoutUndo(this.splitterDragUndoRoot);
        }

        this.clearSplitterDragUndo();
    }

    private void clearSplitterDragUndo()
    {
        this.splitterDragUndoRoot = null;
    }

    private boolean matchesSplitterAxes(List<EditorLayoutNode.SplitterNode> splitters)
    {
        if (splitters.size() != this.splitterHandles.size() || splitters.size() != this.splitterHandleInfos.size())
        {
            return false;
        }
        for (int i = 0; i < splitters.size(); i++)
        {
            if (splitters.get(i).isHorizontal() != this.splitterHandleInfos.get(i).horizontal)
            {
                return false;
            }
        }
        return true;
    }

    boolean hasHeader(DockStackInfo info)
    {
        if (info == null)
        {
            return false;
        }

        if (info.isStacked())
        {
            return true;
        }

        return !this.host.isLayoutLocked() && this.host.showStandalonePanelHeaders();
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
            if (!this.hasHeader(info))
            {
                continue;
            }

            DockStackTabs tabs = new DockStackTabs(this, this::activateDockStackTab, this.host::getDockPanelIcon, this.host::getDockPanelLabel);

            tabs.configure(info);
            EditorLayoutApplier.applyCell(tabs, editor, new float[] {info.x, info.y, info.w, info.h}, 0, PANEL_HALF_GAP);
            tabs.h(DOCK_STACK_TABS_HEIGHT_PX);
            this.dockStackTabs.add(tabs);
            editor.add(tabs);
        }
    }

    private boolean updateDockStackTabsBoundsOnly(List<DockStackInfo> stackInfos)
    {
        List<DockStackInfo> stackedInfos = new ArrayList<>();

        for (DockStackInfo info : stackInfos)
        {
            if (this.hasHeader(info))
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
            EditorLayoutApplier.applyCell(tabs, editor, new float[] {info.x, info.y, info.w, info.h}, 0, PANEL_HALF_GAP);
            tabs.h(DOCK_STACK_TABS_HEIGHT_PX);
        }

        return true;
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
            float splitterY = info.sy + info.splitter.getRatio() * info.sh;
            float hyNew = splitterY - (SPLITTER_HANDLE_PX / (2F * eh));

            handle.relative(editor).x(info.sx).y(hyNew).w(info.sw).h(SPLITTER_HANDLE_PX);
        }
        else
        {
            float splitterX = info.sx + info.splitter.getRatio() * info.sw;
            float hxNew = splitterX - (SPLITTER_HANDLE_PX / (2F * ew));

            handle.relative(editor).x(hxNew).y(info.sy).w(SPLITTER_HANDLE_PX).h(info.sh);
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
        int ew = Math.max(1, editor.area.w);
        int eh = Math.max(1, editor.area.h);
        float input = info.horizontal ? mouseY : mouseX;
        float extent = info.horizontal ? info.sh * eh : info.sw * ew;
        return this.splitterDrag.update(input, extent, Window.isShiftPressed(), Window.isCtrlPressed());
    }

    private Vector2i getSplitterHandleReferencePosition(int index, List<EditorLayoutNode.SplitterNode> splitters)
    {
        UIElement editor = this.host.getDockParent();

        if (index < 0 || index >= this.splitterHandleInfos.size() || index >= splitters.size())
        {
            return new Vector2i(editor.area.x, editor.area.y);
        }

        EditorLayoutNode.SplitterHandleInfo info = this.splitterHandleInfos.get(index);
        float r = info.splitter.getRatio();
        int ex = editor.area.x;
        int ey = editor.area.y;
        int ew = Math.max(1, editor.area.w);
        int eh = Math.max(1, editor.area.h);
        int hx = ex + (int) ((info.sx + (info.horizontal ? info.sw * 0.5F : r * info.sw)) * ew);
        int hy = ey + (int) ((info.sy + (info.horizontal ? r * info.sh : info.sh * 0.5F)) * eh);

        this.splitterDrag.begin(r, info.horizontal ? hy : hx);

        return new Vector2i(hx, hy);
    }

    private void renderPanelSeparators(UIContext context)
    {
        UIElement editor = this.host.getDockParent();

        context.batcher.clip(editor.area, context);

        for (int i = 0; i < this.splitterHandleInfos.size(); i++)
        {
            if (i < this.splitterHandles.size())
            {
                UIDraggable handle = this.splitterHandles.get(i);

                if (handle.isDragging() || handle.area.isInside(context))
                {
                    continue;
                }
            }

            EditorLayoutNode.SplitterHandleInfo info = this.splitterHandleInfos.get(i);
            int x = editor.area.x + (int) (info.sx * editor.area.w);
            int y = editor.area.y + (int) (info.sy * editor.area.h);
            int w = (int) (info.sw * editor.area.w);
            int h = (int) (info.sh * editor.area.h);

            if (info.horizontal)
            {
                int center = editor.area.y + (int) ((info.sy + info.splitter.getRatio() * info.sh) * editor.area.h);

                context.batcher.box(x, center - PANEL_HALF_GAP, x + w, center + PANEL_HALF_GAP, 0xff0e131b);
                context.batcher.box(x, center, x + w, center + 1, 0xff202731);
            }
            else
            {
                int center = editor.area.x + (int) ((info.sx + info.splitter.getRatio() * info.sw) * editor.area.w);

                context.batcher.box(center - PANEL_HALF_GAP, y, center + PANEL_HALF_GAP, y + h, 0xff0e131b);
                context.batcher.box(center, y, center + 1, y + h, 0xff202731);
            }
        }

        context.batcher.unclip(context);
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
        int lineColor = active ? BBSSettings.primaryColor(Colors.A100) : 0xff202731;

        if (active)
        {
            context.batcher.box(splitter.area.x, splitter.area.y, splitter.area.ex(), splitter.area.ey(), BBSSettings.primaryColor(Colors.A25));
        }

        if (info.horizontal)
        {
            int cy = splitter.area.y + splitter.area.h / 2;

            context.batcher.box(splitter.area.x, cy, splitter.area.ex(), cy + 1, lineColor);
        }
        else
        {
            int cx = splitter.area.x + splitter.area.w / 2;

            context.batcher.box(cx, splitter.area.y, cx + 1, splitter.area.ey(), lineColor);
        }
    }
}
