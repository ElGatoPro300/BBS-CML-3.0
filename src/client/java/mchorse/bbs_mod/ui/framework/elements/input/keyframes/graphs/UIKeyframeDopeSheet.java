package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIPoseTrackTree;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.IKeyframeShapeRenderer;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.KeyframeShapeRenderers;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix3x2fc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class UIKeyframeDopeSheet implements IUIKeyframeGraph
{
    public final UIPoseTrackTree poseTree = new UIPoseTrackTree();

    private Predicate<UIKeyframeSheet> poseEyeApplies;
    private Predicate<UIKeyframeSheet> poseEyeOn;
    private Consumer<UIKeyframeSheet> poseEyeToggle;
    private UIKeyframes keyframes;

    private final List<UIKeyframeElement> elements = new ArrayList<>();
    private final List<UIKeyframeSheet> sheets = new ArrayList<>();
    private UIKeyframeSheet lastSheet;

    private final DopeSheetHierarchy hierarchy;
    private final DopeSheetLabelRenderer labelRenderer;
    private final DopeSheetGraphRenderer graphRenderer;
    private final DopeSheetInputHandler inputHandler;

    private Scroll dopeSheet;
    private double trackHeight;
    private Map<String, Map<Integer, Integer>> externalHighlights = Collections.emptyMap();

    public static IKeyframeShapeRenderer renderShape(Keyframe frame, UIContext context, VertexConsumer builder, Matrix3x2fc matrix, int x, int y, int offset, int c)
    {
        KeyframeShape keyframeShape = frame.getShape();
        IKeyframeShapeRenderer shape = KeyframeShapeRenderers.SHAPES.get(keyframeShape);

        shape.renderKeyframe(context, builder, matrix, x, y, offset, c);

        return shape;
    }

    /**
     * Whether given mouse coordinates are near the given point?
     */
    public static boolean isNear(double x, double y, int mouseX, int mouseY, boolean checkOnlyX)
    {
        if (checkOnlyX)
        {
            return Math.pow(mouseX - x, 2) < 25D;
        }

        return Math.pow(mouseX - x, 2) + Math.pow(mouseY - y, 2) < 25D;
    }

    public UIKeyframeDopeSheet(UIKeyframes keyframes)
    {
        this.keyframes = keyframes;
        this.dopeSheet = new Scroll(this.keyframes.contentArea);
        this.hierarchy = new DopeSheetHierarchy(this, this.poseTree);
        this.labelRenderer = new DopeSheetLabelRenderer(this, this.hierarchy);
        this.graphRenderer = new DopeSheetGraphRenderer(this, this.hierarchy);
        this.inputHandler = new DopeSheetInputHandler(this, this.hierarchy);

        this.setTrackHeight(16);
    }

    public double getTrackHeight()
    {
        return this.trackHeight;
    }

    public void setTrackHeight(double height)
    {
        this.trackHeight = MathUtils.clamp(height, 8D, 100D);
        this.dopeSheet.scrollSpeed = (int) this.trackHeight * 2;
        this.updateScrollSize();

        this.dopeSheet.clamp();
    }

    void updateScrollSize()
    {
        this.poseTree.updateAnimated();
        this.hierarchy.sheetYCache.clear();
        this.hierarchy.groupYCache.clear();
        this.dopeSheet.scrollSize = this.hierarchy.calculateLayout(this.elements, 0) + this.getTopMargin();
    }

    public List<UIKeyframeElement> getElements()
    {
        return this.elements;
    }

    public int measureElementHeight(UIKeyframeElement element)
    {
        return this.hierarchy.getElementHeight(element);
    }

    List<UIKeyframeSheet> getInteractiveSheets()
    {
        return this.hierarchy.getInteractiveSheets(this.sheets);
    }

    /* Graphing */

    public Scroll getYAxis()
    {
        return this.dopeSheet;
    }

    private int getTopMargin()
    {
        return Math.max(0, TOP_MARGIN - (this.keyframes.contentArea.y - this.keyframes.area.y));
    }

    public int getDopeSheetY()
    {
        return this.keyframes.contentArea.y + this.getTopMargin() - (int) this.dopeSheet.getScroll();
    }

    public int getDopeSheetY(int sheet)
    {
        return this.getDopeSheetY(this.sheets.get(sheet));
    }

    public int getDopeSheetY(UIKeyframeSheet sheet)
    {
        Integer y = this.hierarchy.sheetYCache.get(sheet);

        return this.getDopeSheetY() + (y == null ? 0 : y);
    }

    public UIKeyframes getKeyframes()
    {
        return this.keyframes;
    }

    /** Whether the track has a row: it is not inside something folded. */
    public boolean isRowVisible(UIKeyframeSheet sheet)
    {
        return this.hierarchy.isVisible(sheet);
    }

    /** A ghost keyframe on a track, to show where one would land. */
    public void renderPreviewKeyframe(UIContext context, UIKeyframeSheet sheet, double tick, int color)
    {
        this.graphRenderer.renderPreviewKeyframe(context, sheet, tick, color);
    }

    public int getCollabRowY(float row)
    {
        return this.getDopeSheetY() + Math.round(row * (float) this.trackHeight);
    }

    public void setExternalHighlights(Map<String, Map<Integer, Integer>> highlights)
    {
        this.externalHighlights = highlights == null ? Collections.emptyMap() : highlights;
    }

    Map<String, Map<Integer, Integer>> getExternalHighlights()
    {
        return this.externalHighlights;
    }

    /* Sheet management */

    @Override
    public void resetView()
    {
        this.keyframes.resetViewX();
    }

    @Override
    public UIKeyframeSheet getLastSheet()
    {
        List<UIKeyframeSheet> sheets = this.getInteractiveSheets();

        if (this.lastSheet != null && sheets.contains(this.lastSheet))
        {
            return this.lastSheet;
        }

        return CollectionUtils.getSafe(sheets, 0);
    }

    @Override
    public List<UIKeyframeSheet> getSheets()
    {
        return this.sheets;
    }

    public void configurePoseTabs(Map<UIKeyframeSheet, List<UIKeyframeSheet>> tabs, Map<UIKeyframeSheet, TreeGuides.Meta> metas, Set<String> expandedPoseIds)
    {
        this.hierarchy.configurePoseTabs(tabs, metas, expandedPoseIds);
        this.updateScrollSize();
    }

    /**
     * Nests the tracks that carry a {@link UIKeyframeSheet#boneMeta} (the bones of a Pose Overlay) under the one above them with a lower
     * depth: the guides, the indentation and the fold of the branches are the ones of the bone tracks of a replay.
     */
    public void configureBoneTrees()
    {
        if (this.hierarchy.configureBoneTrees(this.elements))
        {
            this.updateScrollSize();
        }
    }

    public Set<String> getExpandedPoseTabIds()
    {
        return this.hierarchy.getExpandedPoseTabIds();
    }

    public void removeAllSheets()
    {
        this.keyframes.getInteractions().cancel();
        this.elements.clear();
        this.sheets.clear();
        this.hierarchy.clearPoseState();
        this.updateScrollSize();
    }

    public void addSheet(UIKeyframeSheet sheet)
    {
        this.elements.add(sheet);
        this.sheets.add(sheet);
        this.updateScrollSize();
    }

    public void addElement(UIKeyframeElement element)
    {
        this.elements.add(element);
        this.flatten(element);
        this.updateScrollSize();
    }

    public void replaceElements(List<UIKeyframeElement> elements)
    {
        this.keyframes.getInteractions().cancel();
        this.elements.clear();
        this.sheets.clear();

        for (UIKeyframeElement element : elements)
        {
            this.elements.add(element);
            this.flatten(element);
        }

        this.updateScrollSize();
    }

    @Override
    public void clearSelection()
    {
        for (UIKeyframeSheet sheet : this.getInteractiveSheets())
        {
            sheet.selection.clear();
        }

        this.pickKeyframe(null);
    }

    @Override
    public void selectAll()
    {
        for (UIKeyframeSheet sheet : this.getInteractiveSheets())
        {
            sheet.selection.all();
        }

        this.pickSelected();
    }

    @Override
    public void selectAfter(float tick, int direction)
    {
        for (UIKeyframeSheet sheet : this.getInteractiveSheets())
        {
            sheet.selection.after(tick, direction);
        }

        this.pickSelected();
    }

    @Override
    public Keyframe getSelected()
    {
        for (UIKeyframeSheet sheet : this.getInteractiveSheets())
        {
            Keyframe first = sheet.selection.getFirst();

            if (first != null)
            {
                return first;
            }
        }

        return null;
    }

    @Override
    public UIKeyframeSheet getSheet(String id)
    {
        for (UIKeyframeSheet sheet : this.getInteractiveSheets())
        {
            if (sheet.id.equals(id))
            {
                return sheet;
            }
        }

        return null;
    }

    @Override
    public UIKeyframes getKeyframesView()
    {
        return this.keyframes;
    }

    @Override
    public void removeKeyframe(Keyframe keyframe)
    {
        UIKeyframeSheet sheet = this.getSheet(keyframe);

        if (sheet == null || keyframe == null || this.keyframes == null)
        {
            IUIKeyframeGraph.super.removeKeyframe(keyframe);

            return;
        }

        /* Pin selection so the undo expander snapshots the full column. */
        int index = sheet.channel.getKeyframes().indexOf(keyframe);

        if (index < 0)
        {
            return;
        }

        sheet.selection.clear();
        sheet.selection.add(index);

        this.keyframes.cacheKeyframes();

        List<UIKeyframeSheet> removedSheets = new ArrayList<>();
        List<Keyframe> removed = new ArrayList<>();

        removedSheets.add(sheet);
        removed.add(keyframe);

        sheet.remove(keyframe, false);
        this.clearSelection();
        this.pickKeyframe(null);
        this.notifySelectedTickRemoves(removedSheets, removed);
        this.keyframes.submitKeyframes();
    }

    @Override
    public void removeSelected()
    {
        List<UIKeyframeSheet> sheets = this.getInteractiveSheets();
        List<Keyframe> removed = new ArrayList<>();
        List<UIKeyframeSheet> removedSheets = new ArrayList<>();

        for (UIKeyframeSheet sheet : sheets)
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                removedSheets.add(sheet);
                removed.add(keyframe);
            }
        }

        if (removed.isEmpty())
        {
            return;
        }

        if (this.keyframes != null)
        {
            this.keyframes.cacheKeyframes();
        }

        for (UIKeyframeSheet sheet : sheets)
        {
            sheet.selection.removeSelected(false);
        }

        this.pickKeyframe(null);
        this.notifySelectedTickRemoves(removedSheets, removed);

        if (this.keyframes != null)
        {
            this.keyframes.submitKeyframes();
        }
    }

    private void flatten(UIKeyframeElement element)
    {
        if (element instanceof UIKeyframeSheet sheet)
        {
            this.sheets.add(sheet);
        }
        else if (element instanceof UIKeyframeGroup group)
        {
            if (group.packageSheet != null)
            {
                this.sheets.add(group.packageSheet);
            }

            for (UIKeyframeElement child : group.children)
            {
                this.flatten(child);
            }
        }
    }

    /* Selection */

    @Override
    @SuppressWarnings("rawtypes")
    public void selectByX(int mouseX)
    {
        for (int i = 0; i < this.sheets.size(); i++)
        {
            UIKeyframeSheet sheet = this.sheets.get(i);
            List keyframes = sheet.channel.getKeyframes();

            for (int j = 0; j < keyframes.size(); j++)
            {
                Keyframe keyframe = (Keyframe) keyframes.get(j);
                int x = this.keyframes.toGraphX(keyframe.getTick());
                int y = this.getDopeSheetY(sheet) + (int) this.trackHeight / 2;

                if (isNear(x, y, mouseX, 0, true))
                {
                    sheet.selection.add(j);
                }
            }
        }

        this.pickSelected();
    }

    @Override
    @SuppressWarnings("rawtypes")
    public void selectInArea(Area area)
    {
        List<UIKeyframeSheet> sheets = this.getInteractiveSheets();

        for (int i = 0; i < sheets.size(); i++)
        {
            UIKeyframeSheet sheet = sheets.get(i);
            List keyframes = sheet.channel.getKeyframes();

            for (int j = 0; j < keyframes.size(); j++)
            {
                Keyframe keyframe = (Keyframe) keyframes.get(j);
                int x = this.keyframes.toGraphX(keyframe.getTick());
                int y = this.getDopeSheetY(sheet) + (int) this.trackHeight / 2;

                if (area.isInside(x, y))
                {
                    sheet.selection.add(j);
                }
            }
        }

        this.pickSelected();
    }

    @Override
    public UIKeyframeSheet getSheet(int mouseY)
    {
        return this.hierarchy.getSheetAtY(mouseY);
    }

    public UIKeyframeGroup getGroup(int mouseY)
    {
        return this.hierarchy.getGroupAtY(mouseY);
    }

    @Override
    public boolean addKeyframe(int mouseX, int mouseY)
    {
        float tick = (float) this.keyframes.fromGraphX(mouseX);
        UIKeyframeSheet sheet = this.getSheet(mouseY);

        if (!Window.isShiftPressed())
        {
            tick = Math.round(tick);
        }

        if (sheet != null)
        {
            this.addKeyframe(sheet, tick, null);
        }

        return sheet != null;
    }

    @Override
    public void afterKeyframeInserted(UIKeyframeSheet sheet, Keyframe keyframe)
    {
        if (this.keyframes != null && keyframe != null)
        {
            this.keyframes.notifyKeyframeInserted(sheet, keyframe.getTick());
        }
    }

    @Override
    public void notifySelectedTickMoves(float diff)
    {
        if (this.keyframes == null || Math.abs(diff) <= 1.0E-4F)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                float fromTick = keyframe.getTick();

                this.keyframes.notifyKeyframeMoved(sheet, fromTick, fromTick + diff);
            }
        }
    }

    @Override
    public void notifySelectedTickMovesCommitted(float diff, boolean dirty)
    {
        if (this.keyframes == null || Math.abs(diff) <= 1.0E-4F)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.getSheets())
        {
            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                float toTick = keyframe.getTick();

                this.keyframes.notifyKeyframeMovedCommitted(sheet, toTick - diff, toTick, dirty);
            }
        }
    }

    @Override
    public void notifySelectedTickRemoves(List<UIKeyframeSheet> sheets, List<Keyframe> keyframes)
    {
        if (this.keyframes == null || sheets == null || keyframes == null)
        {
            return;
        }

        int n = Math.min(sheets.size(), keyframes.size());

        for (int i = 0; i < n; i++)
        {
            Keyframe keyframe = keyframes.get(i);

            if (keyframe != null)
            {
                this.keyframes.notifyKeyframeRemoved(sheets.get(i), keyframe.getTick());
            }
        }
    }

    @Override
    @SuppressWarnings("rawtypes")
    public Pair<Keyframe, KeyframeType> findKeyframe(int mouseX, int mouseY)
    {
        UIKeyframeSheet sheet = this.getSheet(mouseY);

        if (sheet == null)
        {
            return null;
        }

        List keyframes = sheet.channel.getKeyframes();

        for (int j = 0; j < keyframes.size(); j++)
        {
            Keyframe keyframe = (Keyframe) keyframes.get(j);
            int x = this.keyframes.toGraphX(keyframe.getTick());
            int y = this.getDopeSheetY(sheet) + (int) this.trackHeight / 2;

            if (isNear(x, y, mouseX, mouseY, false))
            {
                return new Pair<>(keyframe, KeyframeType.REGULAR);
            }
        }

        return null;
    }

    @Override
    public void onCallback(Keyframe keyframe)
    {
        UIKeyframeSheet sheet = this.getSheet(keyframe);

        if (sheet != null)
        {
            this.lastSheet = sheet;
        }
    }

    @Override
    public void pickKeyframe(Keyframe keyframe)
    {
        this.keyframes.pickKeyframe(keyframe);
    }

    @Override
    public void selectKeyframe(Keyframe keyframe)
    {
        this.clearSelection();

        UIKeyframeSheet sheet = this.getSheet(keyframe);

        if (sheet != null)
        {
            sheet.selection.add(keyframe);
            this.pickKeyframe(keyframe);

            double x = keyframe.getTick();
            Integer sheetY = this.hierarchy.sheetYCache.get(sheet);
            int y = (sheetY == null ? 0 : sheetY) + this.getTopMargin();

            this.keyframes.getXAxis().shiftIntoMiddle(x);
            this.dopeSheet.scrollTo((int) (y - (this.dopeSheet.area.h - this.trackHeight) / 2));
        }
    }

    @Override
    public void resize()
    {
        this.dopeSheet.clamp();
    }

    /* Input handling */

    @Override
    public boolean mouseClicked(UIContext context)
    {
        return this.inputHandler.mouseClicked(context);
    }

    @Override
    public void mouseReleased(UIContext context)
    {
        this.dopeSheet.mouseReleased(context);
    }

    @Override
    public void mouseScrolled(UIContext context)
    {
        this.inputHandler.mouseScrolled(context);
    }

    @Override
    public void handleMouse(UIContext context, int lastX, int lastY)
    {
        this.inputHandler.handleMouse(context, lastX, lastY);
    }

    @Override
    public void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV)
    {
        this.inputHandler.dragKeyframes(context, type, originalX, originalY, originalT, originalV);
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        this.labelRenderer.beginFrame();
        this.renderGrid(context);
        this.renderGraph(context);
        this.labelRenderer.finishFrame();
    }

    protected void renderGrid(UIContext context)
    {
        this.graphRenderer.renderGrid(context);
    }

    protected void renderGraph(UIContext context)
    {
        this.graphRenderer.renderGraph(context);
    }

    /**
     * Puts an eye on the pose tracks the host says it applies to (the one that lists the hidden bones of a form).
     */
    public void configurePoseEye(Predicate<UIKeyframeSheet> applies, Predicate<UIKeyframeSheet> on, Consumer<UIKeyframeSheet> toggle)
    {
        this.poseEyeApplies = applies;
        this.poseEyeOn = on;
        this.poseEyeToggle = toggle;
    }

    boolean hasPoseEye(UIKeyframeSheet sheet)
    {
        boolean root = this.hierarchy.poseTabParents.contains(sheet) || (sheet.boneMeta != null && sheet.boneMeta.depth() == 0);

        return this.poseEyeApplies != null && root && this.poseEyeApplies.test(sheet);
    }

    boolean isPoseEyeOn(UIKeyframeSheet sheet)
    {
        return this.poseEyeOn.test(sheet);
    }

    void togglePoseEye(UIKeyframeSheet sheet)
    {
        this.poseEyeToggle.accept(sheet);
    }

    @Override
    public void postRender(UIContext context)
    {
        this.labelRenderer.renderAllLabels(context, this.elements);

        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();

        if (chrome != null && chrome.isDragging())
        {
            chrome.renderDragOverlay(context, this.keyframes.area, this.trackHeight);
        }

        this.dopeSheet.renderScrollbar(context.batcher);
        this.graphRenderer.renderCollabPresence(context);
    }

    /* State recovery */

    @Override
    public void revealSelection()
    {
        Keyframe selected = this.getSelected();
        UIKeyframeSheet sheet = selected == null ? null : this.getSheet(selected);

        if (sheet != null)
        {
            this.revealAt(sheet, selected.getTick());
        }
    }

    @Override
    public void revealAt(UIKeyframeSheet sheet, float tick)
    {
        this.keyframes.getXAxis().centerIfOutside(tick);

        Integer sheetY = this.hierarchy.sheetYCache.get(sheet);
        int y = (sheetY == null ? 0 : sheetY) + this.getTopMargin();

        if (y < this.dopeSheet.getScroll() || y + this.trackHeight > this.dopeSheet.getScroll() + this.dopeSheet.area.h)
        {
            this.dopeSheet.setScroll((int) (y - (this.dopeSheet.area.h - this.trackHeight) / 2));
        }
    }

    @Override
    public void saveState(MapType extra)
    {
        extra.putDouble("track_height", this.trackHeight);
        extra.putDouble("scroll", this.dopeSheet.getScroll());
    }

    @Override
    public void restoreState(MapType extra)
    {
        this.setTrackHeight(extra.getDouble("track_height"));
        this.dopeSheet.setScroll(extra.getDouble("scroll"));
    }
}
