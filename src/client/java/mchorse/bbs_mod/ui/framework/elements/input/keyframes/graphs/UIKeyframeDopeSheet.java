package mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.collab.presence.CollabTimelineCursorRenderer;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIPoseTrackTree;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.IKeyframeShapeRenderer;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.shapes.KeyframeShapeRenderers;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scale;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeShape;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class UIKeyframeDopeSheet implements IUIKeyframeGraph
{
    /* Narrowest a track name is cut to when the icons leave no room (Alt + hover shows it in full) */
    private static final int MIN_LABEL_WIDTH = 12;

    /** The gradient of a row at rest, in every timeline: the one of the hover (0.35 to 0.08), softer. */
    private static final float REST_TINT_START = 0.16F;
    private static final float REST_TINT_END = 0.03F;
    /** The rows that hang from another one (see {@link UIKeyframeElement#child}) take a softer tint and bar */
    private static final float CHILD_TINT_START = 0.08F;
    private static final float CHILD_TINT_END = 0.015F;
    private static final float CHILD_HOVER_START = 0.22F;
    private static final float CHILD_HOVER_END = 0.05F;
    private static final float CHILD_BAR = 0.5F;

    public final UIPoseTrackTree poseTree = new UIPoseTrackTree();
    /* The eye of a pose track: whether it applies to a sheet, whether it is on, and what clicking it does (none for the hosts without it) */
    private Predicate<UIKeyframeSheet> poseEyeApplies;
    private Predicate<UIKeyframeSheet> poseEyeOn;
    private boolean eyeHovered;
    private Consumer<UIKeyframeSheet> poseEyeToggle;
    private UIKeyframes keyframes;

    private List<UIKeyframeElement> elements = new ArrayList<>();
    private List<UIKeyframeSheet> sheets = new ArrayList<>();
    private Map<UIKeyframeSheet, Integer> sheetYCache = new HashMap<>();
    private Map<UIKeyframeGroup, Integer> groupYCache = new HashMap<>();
    private UIKeyframeSheet lastSheet;
    private Map<UIKeyframeSheet, UIKeyframeSheet> poseTabRoots = new HashMap<>();
    private Map<UIKeyframeSheet, TreeGuides.Meta> poseTabMetas = new HashMap<>();
    private Set<UIKeyframeSheet> poseTabParents = new HashSet<>();
    private Set<UIKeyframeSheet> expandedPoseTabs = new HashSet<>();

    private Scroll dopeSheet;
    private double trackHeight;
    private Map<String, Map<Integer, Integer>> externalHighlights = Collections.emptyMap();

    public static IKeyframeShapeRenderer renderShape(Keyframe frame, UIContext context, BufferBuilder builder, Matrix4f matrix, int x, int y, int offset, int c)
    {
        KeyframeShape keyframeShape = frame.getShape();
        IKeyframeShapeRenderer shape = KeyframeShapeRenderers.SHAPES.get(keyframeShape);

        shape.renderKeyframe(context, builder, matrix, x, y, offset, c);

        return shape;
    }

    public UIKeyframeDopeSheet(UIKeyframes keyframes)
    {
        this.keyframes = keyframes;
        this.dopeSheet = new Scroll(this.keyframes.contentArea);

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

    private void updateScrollSize()
    {
        this.poseTree.updateAnimated();
        this.sheetYCache.clear();
        this.groupYCache.clear();
        this.dopeSheet.scrollSize = this.calculateLayout(this.elements, 0) + this.getTopMargin();
    }

    private int calculateLayout(List<UIKeyframeElement> elements, int y)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeSheet sheet)
            {
                if (!this.isVisible(sheet))
                {
                    continue;
                }

                this.sheetYCache.put(sheet, y);
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.groupYCache.put(group, y);

                if (group.packageSheet != null)
                {
                    this.sheetYCache.put(group.packageSheet, y);
                }
            }

            y += (int) this.trackHeight;

            if (element instanceof UIKeyframeGroup group)
            {
                y = this.calculateLayout(group.getVisibleChildren(), y);
            }
        }

        return y;
    }

    public List<UIKeyframeElement> getElements()
    {
        return this.elements;
    }

    public int measureElementHeight(UIKeyframeElement element)
    {
        return this.getElementHeight(element);
    }

    private int getElementHeight(UIKeyframeElement element)
    {
        if (element instanceof UIKeyframeSheet sheet && !this.isVisible(sheet))
        {
            return 0;
        }

        if (element instanceof UIKeyframeGroup group)
        {
            int h = (int) this.trackHeight;

            for (UIKeyframeElement child : group.getVisibleChildren())
            {
                h += this.getElementHeight(child);
            }

            return h;
        }

        return (int) this.trackHeight;
    }

    private boolean isVisible(UIKeyframeSheet sheet)
    {
        UIKeyframeSheet root = this.poseTabRoots.get(sheet);

        return (root == null || this.expandedPoseTabs.contains(root)) && this.poseTree.isVisible(sheet) && !this.isInCollapsedGroup(this.elements, sheet);
    }

    private boolean isInCollapsedGroup(List<UIKeyframeElement> elements, UIKeyframeSheet sheet)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeGroup group)
            {
                if (group.collapsed && this.containsSheet(group.children, sheet)
                    && !this.containsSheet(group.getVisibleChildren(), sheet))
                {
                    return true;
                }

                if (this.isInCollapsedGroup(group.getVisibleChildren(), sheet))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean containsSheet(List<UIKeyframeElement> elements, UIKeyframeSheet sheet)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element == sheet)
            {
                return true;
            }

            if (element instanceof UIKeyframeGroup group
                && (group.packageSheet == sheet || this.containsSheet(group.children, sheet)))
            {
                return true;
            }
        }

        return false;
    }

    private int getSheetIndent(UIKeyframeSheet sheet)
    {
        if (!this.poseTabRoots.containsKey(sheet) && !this.poseTabMetas.containsKey(sheet))
        {
            return 0;
        }

        TreeGuides.Meta meta = this.poseTabMetas.get(sheet);
        int depth = meta == null ? 1 : Math.max(0, meta.depth());

        return depth * TreeGuides.DEFAULT_INDENT;
    }

    private boolean isPoseTabParent(UIKeyframeSheet sheet)
    {
        return this.poseTabParents.contains(sheet) || this.poseTree.hasChildren(sheet);
    }

    /** The cut label under the cursor while Alt is held: drawn in full over the tracks after the labels (see {@link #renderExpandedLabel}). */
    private String expandedLabel;
    private UIKeyframeElement expandedElement;
    private int expandedOffset;
    private int expandedX;
    private int expandedY;
    private int expandedTextX;
    private int expandedTrailing;

    private List<UIKeyframeSheet> getInteractiveSheets()
    {
        List<UIKeyframeSheet> sheets = new ArrayList<>();

        for (UIKeyframeSheet sheet : this.sheets)
        {
            if (this.isVisible(sheet))
            {
                sheets.add(sheet);
            }
        }

        return sheets;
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
        Integer y = this.sheetYCache.get(sheet);

        return this.getDopeSheetY() + (y == null ? 0 : y);
    }

    public UIKeyframes getKeyframes()
    {
        return this.keyframes;
    }

    public int getCollabRowY(float row)
    {
        return this.getDopeSheetY() + Math.round(row * (float) this.trackHeight);
    }

    public void setExternalHighlights(Map<String, Map<Integer, Integer>> highlights)
    {
        this.externalHighlights = highlights == null ? Collections.emptyMap() : highlights;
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
        this.poseTabRoots.clear();
        this.poseTabMetas.clear();
        this.poseTabParents.clear();
        this.expandedPoseTabs.clear();

        for (Map.Entry<UIKeyframeSheet, List<UIKeyframeSheet>> entry : tabs.entrySet())
        {
            UIKeyframeSheet parent = entry.getKey();

            this.poseTabParents.add(parent);

            if (expandedPoseIds.contains(parent.id))
            {
                this.expandedPoseTabs.add(parent);
            }

            for (UIKeyframeSheet child : entry.getValue())
            {
                this.poseTabRoots.put(child, parent);
                this.poseTabMetas.put(child, metas.getOrDefault(child, new TreeGuides.Meta(1, 0, false)));
            }
        }

        this.poseTree.configure(tabs, metas);
        this.updateScrollSize();
    }

    /**
     * Nests the tracks that carry a {@link UIKeyframeSheet#boneMeta} (the bones of a Pose Overlay) under the one above them with a lower
     * depth: the guides, the indentation and the fold of the branches are the ones of the bone tracks of a replay.
     */
    public void configureBoneTrees()
    {
        List<UIKeyframeSheet> bones = new ArrayList<>();
        Map<UIKeyframeSheet, TreeGuides.Meta> metas = new HashMap<>();

        this.collectBoneTracks(this.elements, bones);

        for (UIKeyframeSheet bone : bones)
        {
            metas.put(bone, bone.boneMeta);
            this.poseTabMetas.put(bone, bone.boneMeta);
        }

        if (!bones.isEmpty())
        {
            this.poseTree.configure(Map.of(bones.get(0), bones), metas, true);
            this.updateScrollSize();
        }
    }

    private void collectBoneTracks(List<UIKeyframeElement> elements, List<UIKeyframeSheet> out)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeSheet sheet)
            {
                if (sheet.boneMeta != null)
                {
                    out.add(sheet);
                }
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.collectBoneTracks(group.children, out);
            }
        }
    }

    /** The tip of the eye of a pose track, next to the mouse. */
    private static final class EyeTooltip implements ITooltip
    {
        private final IKey label;

        private EyeTooltip(IKey label)
        {
            this.label = label;
        }

        @Override
        public IKey getLabel()
        {
            return this.label;
        }

        @Override
        public void renderTooltip(UIContext context)
        {
            context.batcher.textCard(this.label.get(), context.mouseX + 12, context.mouseY + 8);
        }
    }

    public Set<String> getExpandedPoseTabIds()
    {
        Set<String> expandedIds = new HashSet<>();

        for (UIKeyframeSheet sheet : this.expandedPoseTabs)
        {
            expandedIds.add(sheet.id);
        }

        return expandedIds;
    }

    public void removeAllSheets()
    {
        this.elements.clear();
        this.sheets.clear();
        this.poseTree.configure(Map.of(), Map.of());
        this.poseTabRoots.clear();
        this.poseTabMetas.clear();
        this.poseTabParents.clear();
        this.expandedPoseTabs.clear();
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
    public void selectByX(int mouseX)
    {
        for (int i = 0; i < sheets.size(); i++)
        {
            UIKeyframeSheet sheet = sheets.get(i);
            List keyframes = sheet.channel.getKeyframes();

            for (int j = 0; j < keyframes.size(); j++)
            {
                Keyframe keyframe = (Keyframe) keyframes.get(j);
                int x = this.keyframes.toGraphX(keyframe.getTick());
                int y = this.getDopeSheetY(sheet) + (int) this.trackHeight / 2;

                if (this.isNear(x, y, mouseX, 0, true))
                {
                    sheet.selection.add(j);
                }
            }
        }

        this.pickSelected();
    }

    @Override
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
        if (mouseY < this.keyframes.contentArea.y || mouseY >= this.keyframes.contentArea.ey())
        {
            return null;
        }

        int relY = mouseY - this.getDopeSheetY();

        for (Map.Entry<UIKeyframeSheet, Integer> entry : this.sheetYCache.entrySet())
        {
            int y = entry.getValue();

            if (relY >= y && relY < y + this.trackHeight)
            {
                return entry.getKey();
            }
        }

        return null;
    }

    public UIKeyframeGroup getGroup(int mouseY)
    {
        if (mouseY < this.keyframes.contentArea.y || mouseY >= this.keyframes.contentArea.ey())
        {
            return null;
        }

        int relY = mouseY - this.getDopeSheetY();

        for (Map.Entry<UIKeyframeGroup, Integer> entry : this.groupYCache.entrySet())
        {
            int y = entry.getValue();

            if (relY >= y && relY < y + this.trackHeight)
            {
                return entry.getKey();
            }
        }

        return null;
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

            if (this.isNear(x, y, mouseX, mouseY, false))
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
            Integer sheetY = this.sheetYCache.get(sheet);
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
        if (this.dopeSheet.mouseClicked(context))
        {
            return true;
        }

        if (context.mouseButton == 0 && this.keyframes.contentArea.isInside(context))
        {
            if (context.mouseX > this.keyframes.area.x + this.keyframes.getLabelWidth())
            {
                return false;
            }

            int y = this.getDopeSheetY();

            return this.clickElements(context, this.elements, 0, y);
        }

        return false;
    }

    private boolean clickElements(UIContext context, List<UIKeyframeElement> elements, int offset, int y)
    {
        int labelWidth = this.keyframes.getLabelWidth();
        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();

        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeGroup group)
            {
                if (context.mouseY >= y && context.mouseY < y + this.trackHeight)
                {
                    if (chrome != null && chrome.applies(group))
                    {
                        if (this.handleChromeClick(context, chrome, group, y, labelWidth))
                        {
                            return true;
                        }

                        /* Clicking the title folds / unfolds the group, like any other group. */
                        if (!group.children.isEmpty()
                            && (this.isGroupFoldArrowHit(context, y, labelWidth)
                                || context.mouseX < this.keyframes.area.x + labelWidth))
                        {
                            group.collapsed = !group.collapsed;
                            this.keyframes.notifyGroupCollapsed(group);
                            this.updateScrollSize();

                            return true;
                        }

                        return true;
                    }

                    group.collapsed = !group.collapsed;
                    this.keyframes.notifyGroupCollapsed(group);
                    this.updateScrollSize();

                    return true;
                }

                if (this.clickElements(context, group.getVisibleChildren(), offset + 10, y + (int) this.trackHeight))
                {
                    return true;
                }
            }
            else if (element instanceof UIKeyframeSheet sheet)
            {
                if (!this.isVisible(sheet))
                {
                    continue;
                }

                if (context.mouseY >= y && context.mouseY < y + this.trackHeight)
                {
                    if (chrome != null && chrome.applies(sheet))
                    {
                        if (this.handleChromeClick(context, chrome, sheet, y, labelWidth))
                        {
                            return true;
                        }

                        if (context.mouseX < this.keyframes.area.x + labelWidth && chrome.onHeaderSelect(sheet))
                        {
                            return true;
                        }
                    }

                    if (this.hasPoseEye(sheet) && this.isPoseEyeHit(context, y, labelWidth))
                    {
                        this.poseEyeToggle.accept(sheet);

                        return true;
                    }

                    if (this.isPoseTabParent(sheet) && this.isPoseTabArrowHit(context, y, labelWidth))
                    {
                        this.togglePoseTab(sheet);
                        this.updateScrollSize();

                        return true;
                    }

                    if (this.keyframes.tryTrackPick(sheet))
                    {
                        return true;
                    }

                    this.addKeyframe(sheet, this.keyframes.getTick(), null);

                    return true;
                }
            }

            y += this.getElementHeight(element);
        }

        return false;
    }

    private boolean handleChromeClick(UIContext context, IKeyframeTrackHeaderChrome chrome, UIKeyframeElement element, int y, int labelWidth)
    {
        int lx = this.keyframes.area.x;
        int relX = context.mouseX - lx;
        boolean hasDrag = chrome.hasDragHandle(element);
        boolean hasExpand = chrome.hasExpandToggle(element);
        int extras = chrome.extraButtons(element);
        int chromeW = (hasDrag ? 18 : 0) + (hasExpand ? 18 : 0) + extras * 18;

        if (chromeW <= 0 || relX < 0 || relX >= chromeW)
        {
            return false;
        }

        if (hasDrag && relX < 18)
        {
            return chrome.onBeginDrag(element, context.mouseY, this.getDopeSheetY());
        }

        if (hasExpand)
        {
            int expandStart = hasDrag ? 18 : 0;

            if (relX >= expandStart && relX < expandStart + 18)
            {
                return chrome.onToggleExpand(element);
            }
        }

        int extraStart = (hasDrag ? 18 : 0) + (hasExpand ? 18 : 0);

        if (extras > 0 && relX >= extraStart)
        {
            return chrome.onExtraButton(element, (relX - extraStart) / 18);
        }

        return false;
    }

    @Override
    public void mouseReleased(UIContext context)
    {
        this.dopeSheet.mouseReleased(context);
    }

    @Override
    public void mouseScrolled(UIContext context)
    {
        if (context.mouseWheelHorizontal != 0)
        {
            double offsetX = (25F * BBSSettings.scrollingSensitivityHorizontal.get() * context.mouseWheelHorizontal) / this.keyframes.getXAxis().getZoom();

            this.keyframes.getXAxis().setShift(this.keyframes.getXAxis().getShift() - offsetX);
        }
        else if (Window.isShiftPressed())
        {
            this.dopeSheet.mouseScroll(context);
        }
        else if (Window.isAltPressed() && context.mouseWheel != 0D)
        {
            if (this.getSelected() != null)
            {
                float delta = (float) (context.mouseWheel * 1F);
                this.moveSelectedBy(delta, true);
            }
            else
            {
                this.setTrackHeight(this.trackHeight - context.mouseWheel);
            }
        }
        else if (context.mouseWheel != 0D)
        {
            this.keyframes.getXAxis().zoomAnchor(Scale.getAnchorX(context, this.keyframes.graphArea), Math.copySign(this.keyframes.getXAxis().getZoomFactor(), context.mouseWheel));
        }
    }

    @Override
    public void handleMouse(UIContext context, int lastX, int lastY)
    {
        this.dopeSheet.drag(context);

        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();

        if (chrome != null && chrome.isDragging())
        {
            chrome.onDragMove(context, this.trackHeight);

            if (!Window.isMouseButtonPressed(0))
            {
                chrome.onEndDrag();
            }
        }

        if (this.keyframes.isNavigating())
        {
            int mouseX = context.mouseX;
            int mouseY = context.mouseY;
            double offset = (mouseX - lastX) / this.keyframes.getXAxis().getZoom();

            this.keyframes.getXAxis().setShift(this.keyframes.getXAxis().getShift() - offset);
            this.dopeSheet.scrollBy(-(mouseY - lastY));
        }
    }

    @Override
    public void dragKeyframes(UIContext context, Pair<Keyframe, KeyframeType> type, int originalX, int originalY, float originalT, Object originalV)
    {
        float offset = (float) (this.keyframes.fromGraphX(originalX) - originalT);
        float tick = (float) this.keyframes.fromGraphX(context.mouseX) - offset;

        if (!Window.isShiftPressed())
        {
            tick = Math.round(this.keyframes.fromGraphX(context.mouseX) - offset);
        }

        this.setTick(tick, false);
        this.keyframes.triggerChange();
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        this.eyeHovered = false;
        this.renderGrid(context);
        this.renderGraph(context);

        if (!this.eyeHovered && this.keyframes.tooltip instanceof EyeTooltip)
        {
            this.keyframes.tooltip = null;
        }
    }

    /**
     * Render grid that allows easier to see where are specific ticks
     */
    protected void renderGrid(UIContext context)
    {
        /* Draw horizontal grid */
        Area area = this.keyframes.graphArea;
        int mult = this.keyframes.getXAxis().getMult();
        int hx = this.keyframes.getDuration() / mult;
        int ht = (int) this.keyframes.fromGraphX(area.x);

        context.batcher.clip(area, context);

        for (int j = Math.max(ht / mult, 0); j <= hx; j++)
        {
            int x = this.keyframes.toGraphX(j * mult);

            if (x >= area.ex())
            {
                break;
            }

            String label = TimeUtils.formatTime(j * mult);

            context.batcher.box(x, area.y, x + 1, area.ey(), Colors.setA(Colors.WHITE, 0.25F));
            context.batcher.text(label, x + 4, area.y + 4);
        }

        context.batcher.unclip(context);

        /* Render where the keyframe will be duplicated or added */
        if (!area.isInside(context))
        {
            return;
        }

        if (this.keyframes.isStacking())
        {
            List<UIKeyframeSheet> sheets = new ArrayList<>();
            float currentTick = (float) this.keyframes.fromGraphX(context.mouseX);

            for (UIKeyframeSheet sheet : this.getInteractiveSheets())
            {
                if (sheet.selection.hasAny())
                {
                    sheets.add(sheet);
                }
            }

            for (UIKeyframeSheet current : sheets)
            {
                List<Keyframe> selected = current.selection.getSelected();
                float mmin = Integer.MAX_VALUE;
                float mmax = Integer.MIN_VALUE;

                for (Keyframe keyframe : selected)
                {
                    mmin = Math.min(keyframe.getTick(), mmin);
                    mmax = Math.max(keyframe.getTick(), mmax);
                }

                float length = mmax - mmin + this.keyframes.getStackOffset();
                int times = (int) Math.max(1, Math.ceil((currentTick - mmax) / length));
                float x = 0;

                for (int i = 0; i < times; i++)
                {
                    for (Keyframe keyframe : selected)
                    {
                        float tick = mmax + this.keyframes.getStackOffset() + (keyframe.getTick() - mmin) + x;

                        this.renderPreviewKeyframe(context, current, tick, Colors.YELLOW);
                    }

                    x += length;
                }
            }
        }
        else if (Window.isCtrlPressed())
        {
            UIKeyframeSheet sheet = this.getSheet(context.mouseY);

            if (sheet != null)
            {
                float tick = (float) this.keyframes.fromGraphX(context.mouseX);

                if (!Window.isShiftPressed())
                {
                    tick = Math.round(tick);
                }

                this.renderPreviewKeyframe(context, sheet, tick, Colors.WHITE);
            }
        }
        else if (Window.isAltPressed() && !Window.isShiftPressed())
        {
            List<UIKeyframeSheet> sheets = new ArrayList<>();

            for (UIKeyframeSheet sheet : this.getInteractiveSheets())
            {
                if (sheet.selection.hasAny())
                {
                    sheets.add(sheet);
                }
            }

            if (sheets.size() == 1)
            {
                UIKeyframeSheet current = sheets.get(0);
                UIKeyframeSheet hovered = this.getSheet(context.mouseY);

                if (hovered == null || current.channel.getFactory() != hovered.channel.getFactory())
                {
                    return;
                }

                List<Keyframe> selected = current.selection.getSelected();

                for (int i = 0; i < selected.size(); i++)
                {
                    Keyframe first = selected.get(0);
                    Keyframe keyframe = selected.get(i);

                    this.renderPreviewKeyframe(context, hovered, Math.round(this.keyframes.fromGraphX(context.mouseX)) + (keyframe.getTick() - first.getTick()), Colors.YELLOW);
                }
            }
            else
            {
                float min = Float.MAX_VALUE;

                for (UIKeyframeSheet sheet : sheets)
                {
                    List<Keyframe> selected = sheet.selection.getSelected();

                    for (Keyframe keyframe : selected)
                    {
                        min = Math.min(min, keyframe.getTick());
                    }
                }

                for (UIKeyframeSheet sheet : sheets)
                {
                    List<Keyframe> selected = sheet.selection.getSelected();

                    for (int i = 0; i < selected.size(); i++)
                    {
                        Keyframe keyframe = selected.get(i);

                        this.renderPreviewKeyframe(context, sheet, Math.round(this.keyframes.fromGraphX(context.mouseX)) + (keyframe.getTick() - min), Colors.YELLOW);
                    }
                }
            }
        }
    }

    private void renderPreviewKeyframe(UIContext context, UIKeyframeSheet sheet, double tick, int color)
    {
        int x = this.keyframes.toGraphX(tick);
        int y = this.getDopeSheetY(sheet) + (int) this.trackHeight / 2;
        float a = (float) Math.sin(context.getTickTransition() / 2D) * 0.1F + 0.5F;
        int r = 4;

        context.batcher.box(x - r, y - r, x + r, y + r, Colors.setA(color, a));
    }

    /**
     * Render the graph
     */
    @SuppressWarnings({"rawtypes", "IntegerDivisionInFloatingPointContext"})
    protected void renderGraph(UIContext context)
    {
        if (this.elements.isEmpty())
        {
            return;
        }

        this.updateScrollSize();

        Area area = this.keyframes.graphArea;
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        Matrix4f matrix = context.batcher.getContext().getMatrices().peek().getPositionMatrix();

        context.batcher.clip(area, context);
        this.renderElements(context, builder, matrix, area, this.elements, 0, this.getDopeSheetY());
        context.batcher.unclip(context);
    }

    private void renderLabels(UIContext context, List<UIKeyframeElement> elements, int offset, int y)
    {
        this.renderLabels(context, elements, offset, y, false);
    }

    private void renderLabels(UIContext context, List<UIKeyframeElement> elements, int offset, int y, boolean guided)
    {
        Area area = this.keyframes.area;
        int w = this.keyframes.getLabelWidth();

        /* Render background */
        context.batcher.box(area.x + w - 1, area.y, area.x + w, area.ey(), Colors.A12);

        context.batcher.clip(area.x, area.y, w, area.h, context);

        for (int i = 0; i < elements.size(); i++)
        {
            UIKeyframeElement element = elements.get(i);

            if (guided)
            {
                this.renderGuide(context, area, offset, y, this.getElementHeight(element), i == elements.size() - 1);
            }

            if (element instanceof UIKeyframeSheet sheet)
            {
                if (this.isVisible(sheet))
                {
                    this.renderSheetLabel(context, area, sheet, offset, y, w);
                }
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.renderGroupLabel(context, area, group, offset, y, w);
            }

            if (element instanceof UIKeyframeGroup group)
            {
                this.renderLabels(context, group.getVisibleChildren(), offset + 10, y + (int) this.trackHeight, group.hierarchyGuides);
            }

            y += this.getElementHeight(element);
        }

        context.batcher.unclip(context);
    }

    /**
     * Tree guide in the indent strip of a child row: vertical line (to the
     * middle of the header row for the last child, through its whole block
     * otherwise) plus the elbow towards the title.
     */
    private void renderGuide(UIContext context, Area area, int offset, int y, int height, boolean last)
    {
        int th = (int) this.trackHeight;
        int x = area.x + offset - 10;

        if (y + height < area.y || y > area.ey())
        {
            return;
        }

        TreeGuides.render(context.batcher, x, y, th, 1, 0, true, area.x + 5 + offset);

        if (!last)
        {
            int gx = TreeGuides.guideX(x, 0);

            context.batcher.box(gx, y + th / 2, gx + 1, y + height, TreeGuides.DEFAULT_COLOR);
        }
    }

    private void renderGroupLabel(UIContext context, Area area, UIKeyframeGroup group, int offset, int y, int w)
    {
        if (y + this.trackHeight < area.y || y > area.ey())
        {
            return;
        }

        /* Hover: whole row (label + track area) */
        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + this.trackHeight;
        int my = y + (int) this.trackHeight / 2;
        int lx = area.x;
        int th = (int) this.trackHeight;
        int rowIdx = Math.abs((y - this.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;
        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();
        int chromePad = this.chromePad(chrome, group, hover);

        if (laneBg != 0 && !hover)
        {
            context.batcher.box(lx, y, lx + w, y + th, laneBg);
        }

        if (hover)
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(group.color, group.child ? CHILD_HOVER_START : 0.35F), Colors.setA(group.color, group.child ? CHILD_HOVER_END : 0.08F));
        }
        else
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(group.color, group.child ? CHILD_TINT_START : REST_TINT_START), Colors.setA(group.color, group.child ? CHILD_TINT_END : REST_TINT_END));
        }

        if (chrome != null && chrome.applies(group))
        {
            chrome.renderExtras(context, group, lx, y, w, th, hover);
        }

        /* Subtle row divider at bottom */
        context.batcher.box(lx, y + th - 1, lx + w, y + th, 0x0cffffff);

        context.batcher.box(lx, y, lx + 2, y + (int) this.trackHeight, group.child ? Colors.setA(group.color, CHILD_BAR) : group.color | Colors.A100);

        if (chromePad > 0)
        {
            this.renderChromeIcons(context, chrome, group, lx, my, hover);
        }

        FontRenderer font = context.batcher.getFont();
        String label = group.title.get();
        int textColor = hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);

        /* Fold arrow: always when children exist; otherwise only without chrome. */
        boolean showFold = !group.children.isEmpty()
            || chrome == null
            || !chrome.applies(group);
        int trailing = chrome != null && chrome.applies(group) ? chrome.trailingWidth(group, hover) : (showFold ? 18 : 0);

        /* On a short track only the fold arrow is drawn at the right (the type, badge and state icons need 12 px): the name takes the rest */
        if (th < 12)
        {
            trailing = showFold ? 18 : 0;
        }

        int maxTextWidth = w - 5 - offset - chromePad - Math.max(trailing, 4) - 2;

        /* A long name is cut with an ellipsis before the icons at the right, as the sheet labels are. A narrow strip (the icons of a
         * muted or locked modifier plus the buttons of the hover take most of it) still cuts, to a minimum, so the Alt + hover can expand it */
        label = font.limitToWidth(label, Math.max(maxTextWidth, MIN_LABEL_WIDTH));

        this.markExpandedLabel(context, group, group.title.get(), label, lx, y, lx + 5 + offset + chromePad, w, offset);
        context.batcher.textShadow(label, lx + 5 + offset + chromePad, my - font.getHeight() / 2, textColor);

        if (showFold)
        {
            int ty = my - 8;

            context.batcher.icon(group.collapsed ? Icons.HORIZONTAL_ARROW : Icons.VERTICAL_ARROW, lx + w - 16, ty);
        }

        int iconX = lx + w - (showFold ? 34 : 16);

        if (group.icon != null && th >= 12)
        {
            context.batcher.icon(group.icon, iconX, my - 8);
            iconX -= 18;
        }

        if (group.badge != null && th >= 12)
        {
            context.batcher.icon(group.badge, iconX, my - 8);
        }
    }

    private boolean isGroupFoldArrowHit(UIContext context, int y, int labelWidth)
    {
        int lx = this.keyframes.area.x;
        int arrowX = lx + labelWidth - 16;

        return context.mouseX >= arrowX
            && context.mouseX < lx + labelWidth
            && context.mouseY >= y
            && context.mouseY < y + this.trackHeight;
    }

    private void renderSheetLabel(UIContext context, Area area, UIKeyframeSheet sheet, int offset, int y, int w)
    {
        if (y + this.trackHeight < area.y || y > area.ey())
        {
            return;
        }

        /* Hover: whole row (label + track area) */
        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + this.trackHeight;
        boolean pickPulse = this.keyframes.shouldHighlightTrackPick(sheet);
        int my = y + (int) this.trackHeight / 2;
        int lx = area.x;
        int th = (int) this.trackHeight;
        int rowIdx = Math.abs((y - this.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;
        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();
        int chromePad = this.chromePad(chrome, sheet, hover);

        if (laneBg != 0 && !hover && !pickPulse)
        {
            context.batcher.box(lx, y, lx + w, y + th, laneBg);
        }

        if (pickPulse)
        {
            /* 2.2 TimelineInteractionHints: soft eligible wash, stronger on hover. */
            float alpha = ModifierTrackPickVisuals.trackAlpha(hover);

            context.batcher.box(lx, y, lx + w, y + th, Colors.setA(sheet.color, alpha));
        }
        else if (hover)
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(sheet.color, sheet.child ? CHILD_HOVER_START : 0.35F), Colors.setA(sheet.color, sheet.child ? CHILD_HOVER_END : 0.08F));
        }
        else
        {
            context.batcher.gradientHBox(lx, y, lx + w, y + th, Colors.setA(sheet.color, sheet.child ? CHILD_TINT_START : REST_TINT_START), Colors.setA(sheet.color, sheet.child ? CHILD_TINT_END : REST_TINT_END));
        }

        if (chrome != null && chrome.applies(sheet))
        {
            chrome.renderExtras(context, sheet, lx, y, w, th, hover);
        }

        /* Subtle row divider at bottom */
        context.batcher.box(lx, y + th - 1, lx + w, y + th, 0x0cffffff);

        context.batcher.box(lx, y, lx + 2, y + (int) this.trackHeight, sheet.child ? Colors.setA(sheet.color, CHILD_BAR) : sheet.color | Colors.A100);

        if (chromePad > 0)
        {
            this.renderChromeIcons(context, chrome, sheet, lx, my, hover);
        }

        TreeGuides.Meta meta = this.poseTabMetas.get(sheet);
        int textOffset = offset + this.getSheetIndent(sheet) + chromePad;

        if (meta != null && meta.depth() > 0)
        {
            int textX = lx + 4 + textOffset;
            TreeGuides.render(context.batcher, lx + chromePad, y, (int) this.trackHeight, meta, textX);
        }

        FontRenderer font = context.batcher.getFont();
        int textColor = hover ? Colors.WHITE : Colors.setA(Colors.WHITE, 0.75F);
        String label = sheet.title.get();
        /* The icons at the right are not drawn on a short track: the name takes their room then */
        boolean iconsShown = this.trackHeight >= 12D;
        int maxTextWidth = w - 4 - textOffset - (iconsShown && (sheet.getIcon() != null || this.isPoseTabParent(sheet)) ? 18 : 4) - (iconsShown && this.hasPoseEye(sheet) ? 18 : 0);

        label = font.limitToWidth(label, Math.max(maxTextWidth, MIN_LABEL_WIDTH));

        this.markExpandedLabel(context, sheet, sheet.title.get(), label, lx, y, lx + 4 + textOffset, w, offset);
        context.batcher.textShadow(label, lx + 4 + textOffset, my - font.getHeight() / 2, textColor);

        if (this.isPoseTabParent(sheet) && this.trackHeight >= 12D)
        {
            context.batcher.icon((this.poseTabParents.contains(sheet) ? this.expandedPoseTabs.contains(sheet) : this.poseTree.isExpanded(sheet)) ? Icons.VERTICAL_ARROW : Icons.HORIZONTAL_ARROW, lx + w - 16, my - 8);
        }

        if (this.hasPoseEye(sheet) && this.trackHeight >= 12D)
        {
            /* Muted like the icons of the tracks of the modifiers, white while the mouse is on it */
            boolean eyeHover = hover && context.mouseX >= lx + w - 34 && context.mouseX < lx + w - 18;
            boolean eyeOn = this.poseEyeOn.test(sheet);

            context.batcher.icon(eyeOn ? Icons.VISIBLE : Icons.INVISIBLE, eyeHover ? Colors.WHITE : Colors.mulRGB(Colors.WHITE, 0.55F), lx + w - 34, my - 8);

            if (eyeHover)
            {
                this.eyeHovered = true;
                this.keyframes.tooltip = new EyeTooltip(eyeOn ? UIKeys.KEYFRAMES_POSE_EYE_HIDE : UIKeys.KEYFRAMES_POSE_EYE_SHOW);
            }
        }

        Icon icon = sheet.getIcon();

        if (icon != null && this.trackHeight >= 12D && !this.isPoseTabParent(sheet))
        {
            context.batcher.icon(icon, lx + w - 16, my - icon.h / 2);
        }
    }

    private int chromePad(IKeyframeTrackHeaderChrome chrome, UIKeyframeElement element, boolean hover)
    {
        if (chrome == null || !hover || !chrome.applies(element))
        {
            return 0;
        }

        int pad = 0;

        if (chrome.hasDragHandle(element))
        {
            pad += 18;
        }

        if (chrome.hasExpandToggle(element))
        {
            pad += 18;
        }

        return pad + chrome.extraButtons(element) * 18;
    }

    /**
     * Remembers a label that is cut with an ellipsis while Alt is held and the cursor is on its row, in the column of the
     * names, so it can be drawn in full afterwards.
     */
    private void markExpandedLabel(UIContext context, UIKeyframeElement element, String full, String shown, int lx, int y, int textX, int w, int offset)
    {
        boolean row = context.mouseY >= y && context.mouseY < y + this.trackHeight;

        if (!Window.isAltPressed() || !row || context.mouseX < lx || context.mouseX >= lx + w || full.equals(shown))
        {
            return;
        }

        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();

        this.expandedLabel = full;
        this.expandedElement = element;
        this.expandedOffset = offset;
        this.expandedX = lx;
        this.expandedY = y;
        this.expandedTextX = textX;
        this.expandedTrailing = Math.max(18, chrome != null && chrome.applies(element) ? chrome.trailingWidth(element, true) : 0);
    }

    /**
     * Draws the marked row again over the tracks with a wider label strip: the name fits in full and the icons (the fold
     * arrow, the state icons) are drawn by the same code at the new right edge, so they stay visible.
     */
    private void renderExpandedLabel(UIContext context)
    {
        if (this.expandedLabel == null)
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        Area area = this.keyframes.area;
        String label = this.expandedLabel;
        UIKeyframeElement element = this.expandedElement;
        int offset = this.expandedOffset;
        int y = this.expandedY;
        int width = Math.min(area.w, this.expandedTextX - this.expandedX + font.getWidth(label) + this.expandedTrailing + 8);

        this.expandedLabel = null;
        this.expandedElement = null;

        context.batcher.box(this.expandedX, y, this.expandedX + width, y + (int) this.trackHeight, Colors.A100 | 0x1c1c1c);
        context.batcher.clip(area.x, y, area.x + width, y + (int) this.trackHeight, context);

        if (element instanceof UIKeyframeSheet sheet)
        {
            this.renderSheetLabel(context, area, sheet, offset, y, width);
        }
        else if (element instanceof UIKeyframeGroup group)
        {
            this.renderGroupLabel(context, area, group, offset, y, width);
        }

        context.batcher.unclip(context);

        /* The wider strip is fully shown now, so the row must not be marked again */
        this.expandedLabel = null;
    }

    private void renderChromeIcons(UIContext context, IKeyframeTrackHeaderChrome chrome, UIKeyframeElement element, int lx, int my, boolean rowHover)
    {
        boolean hasDrag = chrome.hasDragHandle(element);
        boolean hasExpand = chrome.hasExpandToggle(element);
        int dragX = lx;
        int expandX = hasDrag ? lx + 18 : lx;
        boolean dragHover = hasDrag && rowHover && context.mouseX >= dragX && context.mouseX < dragX + 18;
        boolean expandHover = hasExpand && rowHover && context.mouseX >= expandX && context.mouseX < expandX + 18;
        int muted = Colors.setA(Colors.WHITE, 0.5F);
        int dragTint = dragHover ? Colors.WHITE : muted;
        int expandTint = expandHover ? Colors.WHITE : muted;

        if (hasDrag)
        {
            context.batcher.icon(chrome.dragIcon(), dragTint, dragX, my - 8);
        }

        if (hasExpand)
        {
            context.batcher.icon(chrome.expandIcon(chrome.isExpanded(element)), expandTint, expandX, my - 8);
        }

        int extras = chrome.extraButtons(element);
        int extraX = lx + (hasDrag ? 18 : 0) + (hasExpand ? 18 : 0);

        for (int i = 0; i < extras; i++)
        {
            int x = extraX + i * 18;
            boolean hover = rowHover && context.mouseX >= x && context.mouseX < x + 18;
            int tint = hover ? Colors.WHITE : (chrome.extraButtonActive(element, i) ? BBSSettings.primaryColor(Colors.A100) : muted);

            if (chrome.extraButtonDimmed(element, i))
            {
                tint = Colors.mulA(tint, 0.5F);
            }
            Icon icon = chrome.extraButtonIcon(element, i);

            if (icon != null)
            {
                context.batcher.icon(icon, tint, x, my - 8);
            }
        }
    }

    private int renderElements(UIContext context, BufferBuilder builder, Matrix4f matrix, Area area, List<UIKeyframeElement> elements, int offset, int y)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof UIKeyframeSheet sheet)
            {
                if (this.isVisible(sheet))
                {
                    this.renderSheet(context, builder, matrix, area, sheet, offset, y);
                }
            }
            else if (element instanceof UIKeyframeGroup group)
            {
                this.renderGroup(context, builder, matrix, area, group, offset, y);
            }

            if (element instanceof UIKeyframeGroup group)
            {
                this.renderElements(context, builder, matrix, area, group.getVisibleChildren(), offset + 10, y + (int) this.trackHeight);
            }

            y += this.getElementHeight(element);
        }

        return y;
    }

    private void renderGroup(UIContext context, BufferBuilder builder, Matrix4f matrix, Area area, UIKeyframeGroup group, int offset, int y)
    {
        if (y + this.trackHeight < area.y || y > area.ey())
        {
            return;
        }

        if (group.packageSheet != null)
        {
            this.renderSheet(context, builder, matrix, area, group.packageSheet, offset, y);

            return;
        }

        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + this.trackHeight;
        int th = (int) this.trackHeight;

        /* Render track bars (horizontal lines) */
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        /* Lane background: subtle alternating striping + hover highlight */
        int rowIdx = Math.abs((y - this.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;

        if (hover)
        {
            laneBg = Colors.setA(group.color, 0.12F);
        }

        if ((laneBg & Colors.A100) != 0)
        {
            context.batcher.fillRect(builder, matrix, area.x, y, area.w, th, laneBg, laneBg, laneBg, laneBg);
        }

        /* Subtle row divider at bottom of lane */
        int dividerColor = 0x0cffffff;

        context.batcher.fillRect(builder, matrix, area.x, y + th - 1, area.w, 1, dividerColor, dividerColor, dividerColor, dividerColor);

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
        }
    }

    private void renderSheet(UIContext context, BufferBuilder builder, Matrix4f matrix, Area area, UIKeyframeSheet sheet, int offset, int y)
    {
        if (!this.isVisible(sheet))
        {
            return;
        }

        if (y + this.trackHeight < area.y || y > area.ey())
        {
            return;
        }

        List keyframes = sheet.channel.getKeyframes();

        boolean hover = area.isInside(context) && context.mouseY >= y && context.mouseY < y + this.trackHeight;
        boolean pickPulse = this.keyframes.shouldHighlightTrackPick(sheet);
        int my = y + (int) this.trackHeight / 2;
        int th = (int) this.trackHeight;

        int trackWidth = BBSSettings.editorTrackWidth.get();

        /* Render track bars (horizontal lines) */
        builder.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);

        /* Lane background: subtle alternating striping + selection tint + hover tint */
        int rowIdx = Math.abs((y - this.getDopeSheetY()) / Math.max(1, th));
        int laneBg = (rowIdx % 2 == 0) ? 0x05ffffff : 0x00000000;

        if (sheet.selection.hasAny())
        {
            laneBg = Colors.setA(sheet.color, 0.08F);
        }

        if (hover)
        {
            laneBg = Colors.setA(sheet.color, 0.14F);
        }

        if (pickPulse)
        {
            laneBg = Colors.setA(sheet.color, ModifierTrackPickVisuals.trackAlpha(hover));
        }

        if ((laneBg & Colors.A100) != 0)
        {
            context.batcher.fillRect(builder, matrix, area.x, y, area.w, th, laneBg, laneBg, laneBg, laneBg);
        }

        /* Subtle row divider at bottom of lane */
        int dividerColor = 0x0cffffff;

        context.batcher.fillRect(builder, matrix, area.x, y + th - 1, area.w, 1, dividerColor, dividerColor, dividerColor, dividerColor);

        /* Horizontal track guide line (modern subtle aesthetic) */
        if (BBSSettings.editorTrackLines.get())
        {
            float lineAlpha = BBSSettings.editorTrackOpacity.get();

            if (hover)
            {
                lineAlpha += (1F - lineAlpha) * 0.8F;
            }
            else if (sheet.selection.hasAny())
            {
                lineAlpha += (1F - lineAlpha) * 0.4F;
            }

            int lineColor = Colors.setA(sheet.color, lineAlpha);
            int lineH = Math.max(1, trackWidth);

            context.batcher.fillRect(builder, matrix, area.x, my - lineH / 2, area.w, lineH, lineColor, lineColor, lineColor, lineColor);
        }

        /* Render bars indicating same values */
        for (int j = 1; j < keyframes.size(); j++)
        {
            Keyframe previous = (Keyframe) keyframes.get(j - 1);
            Keyframe frame = (Keyframe) keyframes.get(j);
            int kc = frame.getColor() != null ? frame.getColor().getRGBColor() : sheet.color;
            int c = Colors.setA(kc, BBSSettings.editorTrackOpacity.get());
            int xx = this.keyframes.toGraphX(previous.getTick());
            int xxx = this.keyframes.toGraphX(frame.getTick());

            if (previous.getFactory().compare(previous.getValue(), frame.getValue()))
            {
                int w = Math.max(3, trackWidth + 1);

                context.batcher.fillRect(builder, matrix, xx, my - w / 2, this.keyframes.toGraphX(frame.getTick()) - xx, w, c, c, c, c);
            }

            if (Math.abs(xxx - xx) < 5)
            {
                int cc = Colors.setA(kc, 0.60F);

                context.batcher.fillRect(builder, matrix, xx - 2, my + 4, xxx - xx + 4, 2, cc, cc, cc, cc);
            }
        }

        if (this.keyframes.posePending.shows(sheet))
        {
            int x = this.keyframes.toGraphX(this.keyframes.posePending.tick());
            float alpha = 0.35F + 0.55F * (0.5F + 0.5F * (float) Math.sin(context.getTickTransition() * 0.3D));
            int color = Colors.setA(sheet.color, alpha);

            context.batcher.fillRect(builder, matrix, x - 5, my - 5, 10, 1, color, color, color, color);
            context.batcher.fillRect(builder, matrix, x - 5, my + 4, 10, 1, color, color, color, color);
            context.batcher.fillRect(builder, matrix, x - 5, my - 4, 1, 8, color, color, color, color);
            context.batcher.fillRect(builder, matrix, x + 4, my - 4, 1, 8, color, color, color, color);
        }

        /* Draw keyframe handles (outer) */
        int forcedIndex = 0;

        for (int j = 0; j < keyframes.size(); j++)
        {
            Keyframe frame = (Keyframe) keyframes.get(j);
            float tick = frame.getTick();
            int x1 = this.keyframes.toGraphX(tick);
            int x2 = this.keyframes.toGraphX(tick + frame.getDuration());

            /* Render custom duration markers */
            if (x1 != x2)
            {
                int y1 = my - 8 + (forcedIndex % 2 == 1 ? -4 : 0);
                int color = sheet.selection.has(j) ? Colors.WHITE :  Colors.setA(Colors.mulRGB(sheet.color, 0.9F), 0.75F);

                context.batcher.fillRect(builder, matrix, x1, y1 - 2, 1, 5, color, color, color, color);
                context.batcher.fillRect(builder, matrix, x2, y1 - 2, 1, 5, color, color, color, color);
                context.batcher.fillRect(builder, matrix, x1 + 1, y1, x2 - x1, 1, color, color, color, color);

                forcedIndex += 1;
            }

            boolean isPointHover = this.isNear(this.keyframes.toGraphX(frame.getTick()), my, context.mouseX, context.mouseY, Window.isAltPressed() && Window.isShiftPressed());
            boolean toRemove = Window.isCtrlPressed() && isPointHover;

            if (this.keyframes.isSelecting())
            {
                isPointHover = isPointHover || this.keyframes.getGrabbingArea(context).isInside(x1, my);
            }

            int kc = frame.getColor() != null ? frame.getColor().getRGBColor() | Colors.A100 : sheet.color;
            int c = (sheet.selection.has(j) || isPointHover ? Colors.WHITE : kc) | Colors.A100;

            if (toRemove)
            {
                c = Colors.RED | Colors.A100;
            }

            Map<Integer, Integer> sheetHighlights = this.externalHighlights.get(sheet.id);

            if (sheetHighlights != null && sheetHighlights.containsKey(j))
            {
                int extColor = sheetHighlights.get(j) | Colors.A100;

                renderShape(frame, context, builder, matrix, x1, my, 5, extColor);
            }

            int pointOffset = toRemove ? 4 : 3;

            renderShape(frame, context, builder, matrix, x1, my, pointOffset, c);
        }

        /* Render keyframe handles (inner) */
        for (int j = 0; j < keyframes.size(); j++)
        {
            Keyframe frame = (Keyframe) keyframes.get(j);
            int c = sheet.selection.has(j) ? Colors.ACTIVE : 0;
            int mx = this.keyframes.toGraphX(frame.getTick());
            int mc = c | Colors.A100;
            IKeyframeShapeRenderer shapeResult = renderShape(frame, context, builder, matrix, mx, my, 2, mc);

            shapeResult.renderKeyframeBackground(context, builder, matrix, mx, my, 2, mc);
        }

        BuiltBuffer built = builder.endNullable();

        if (built != null)
        {
            RenderSystem.enableBlend();
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            BufferRenderer.drawWithGlobalProgram(built);
        }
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

    private boolean hasPoseEye(UIKeyframeSheet sheet)
    {
        /* Only the pose track itself or the root of the bones of a Pose Overlay: a bone with bones under it is a parent of the tree, but has no hidden bones to show */
        boolean root = this.poseTabParents.contains(sheet) || (sheet.boneMeta != null && sheet.boneMeta.depth() == 0);

        return this.poseEyeApplies != null && root && this.poseEyeApplies.test(sheet);
    }

    private boolean isPoseEyeHit(UIContext context, int y, int labelWidth)
    {
        int x = this.keyframes.area.x + labelWidth - 34;
        int minY = y + (int) this.trackHeight / 2 - 8;

        return context.mouseX >= x && context.mouseX < x + 16 && context.mouseY >= minY && context.mouseY < minY + 16;
    }

    private boolean isPoseTabArrowHit(UIContext context, int y, int labelWidth)
    {
        int x = this.keyframes.area.x + labelWidth - 16;
        int minY = y + (int) this.trackHeight / 2 - 8;

        return context.mouseX >= x && context.mouseX < x + 16 && context.mouseY >= minY && context.mouseY < minY + 16;
    }

    private void togglePoseTab(UIKeyframeSheet parent)
    {
        if (!this.poseTabParents.contains(parent))
        {
            this.poseTree.toggle(parent);
            return;
        }
        if (this.expandedPoseTabs.contains(parent))
        {
            this.expandedPoseTabs.remove(parent);

            for (Map.Entry<UIKeyframeSheet, UIKeyframeSheet> entry : this.poseTabRoots.entrySet())
            {
                if (entry.getValue() == parent)
                {
                    entry.getKey().selection.clear();
                }
            }
        }
        else
        {
            this.expandedPoseTabs.add(parent);
        }
    }

    @Override
    public void postRender(UIContext context)
    {
        this.expandedLabel = null;

        if (!this.elements.isEmpty())
        {
            this.renderLabels(context, this.elements, 0, this.getDopeSheetY());
            this.renderExpandedLabel(context);
        }

        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();

        if (chrome != null && chrome.isDragging())
        {
            chrome.renderDragOverlay(context, this.keyframes.area, this.trackHeight);
        }

        this.dopeSheet.renderScrollbar(context.batcher);

        UIFilmPanel filmPanel = this.keyframes == null ? null : this.keyframes.getParent(UIFilmPanel.class);

        if (filmPanel != null)
        {
            CollabTimelineCursorRenderer.renderKeyframeSheetPresence(this, filmPanel, context);

            if (CollabFilmClientNetwork.isConnected() && filmPanel.getData() != null && this.keyframes.area.isInside(context))
            {
                int editorType = CollabTimelineCursorRenderer.resolveEditorType(filmPanel);

                if (editorType >= 0)
                {
                    float tick = (float) this.keyframes.fromGraphX(context.mouseX);
                    float row = (context.mouseY - this.getDopeSheetY()) / (float) Math.max(1D, this.trackHeight);
                    List<Integer> selected = new ArrayList<>();

                    for (int s = 0; s < this.sheets.size(); s++)
                    {
                        UIKeyframeSheet sheet = this.sheets.get(s);
                        int count = sheet.channel.getKeyframes().size();

                        for (int k = 0; k < count; k++)
                        {
                            if (sheet.selection.has(k))
                            {
                                selected.add((s << 16) | (k & 0xFFFF));
                            }
                        }
                    }

                    CollabPresenceClient.sendCursorThrottled(
                        filmPanel.getData().getId(),
                        editorType,
                        tick,
                        row,
                        selected,
                        filmPanel.getCursor()
                    );
                }
            }
        }
    }

    /* State recovery */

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
