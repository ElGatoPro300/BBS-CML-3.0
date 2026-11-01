package mchorse.bbs_mod.ui.utils.bones;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Bone list that understands hierarchy.
 */
public class UIBoneTreeList extends UIStringList
{
    public static final int INDENT = 8;
    private static final int ROW_PADDING = 4;
    private static final int GUIDE_COLOR = 0x33ffffff;
    private static final int CHECK_COL = 14;
    private static final int CHECK_SIZE = 8;
    private static final int CHECK_PAD = 3;
    /** Soft primary fill for checked boxes (membership). */
    private static final float CHECK_FILL_ALPHA = 0.55F;
    /** Stronger primary row wash for the focused limb. */
    private static final float FOCUS_ROW_ALPHA = 0.4F;

    private static final int MARKER = 4;
    private static final int MARKER_GAP = 2;

    public record Marker(int color, boolean small)
    {
    }

    private final Map<String, Meta> metas = new HashMap<>();
    private Predicate<String> disabled;
    private Function<String, Marker[]> markers;
    private int laneX = Integer.MAX_VALUE;
    private boolean flat;
    private boolean checks;
    /**
     * When true with {@link #checks}, row click focuses without toggling the
     * checkbox; checkbox hit toggles membership and also focuses.
     */
    private boolean rowFocus;
    private String focusedId = "";
    private Consumer<String> focusCallback;
    private final Set<String> orphans = new HashSet<>();
    private Function<String, IKey> orphanSuffix;

    /* Horizontal scroll: the rows are as wide as their indent and label need, the check column stays where it is */
    private double hScroll;
    private int contentWidth;
    private int viewWidth;
    private int measured = Integer.MIN_VALUE;
    private boolean widthDirty = true;
    private boolean hBarShown;
    private boolean hDragging;
    private float hDragRatio;

    public UIBoneTreeList(Consumer<List<String>> callback)
    {
        super(callback);
    }

    public UIBoneTreeList disabled(Predicate<String> predicate)
    {
        this.disabled = predicate;

        return this;
    }

    public boolean isDisabled(String id)
    {
        return this.disabled != null && id != null && !id.isEmpty() && this.disabled.test(id);
    }

    public UIBoneTreeList markers(Function<String, Marker[]> markers)
    {
        this.markers = markers;

        return this;
    }

    public UIBoneTreeList markers(Function<String, Marker[]> markers, IKey legend)
    {
        this.tooltip(new MarkerLegend(legend));

        return this.markers(markers);
    }

    public void flat(boolean flat)
    {
        this.flat = flat;
    }

    /**
     * Sticky left checkbox column; plain click toggles membership without Ctrl.
     * Enables multi-select. Default callers (IK / pose) leave this off.
     */
    public UIBoneTreeList checks()
    {
        this.checks = true;
        this.multi();

        return this;
    }

    public boolean hasChecks()
    {
        return this.checks;
    }

    /**
     * Decouples checkbox membership from a single focused row (modifier limb
     * tree). Call after {@link #checks()}.
     */
    public UIBoneTreeList rowFocus(Consumer<String> focusCallback)
    {
        this.rowFocus = true;
        this.focusCallback = focusCallback;

        return this;
    }

    public boolean hasRowFocus()
    {
        return this.rowFocus;
    }

    public String getFocusedId()
    {
        return this.focusedId == null ? "" : this.focusedId;
    }

    public void setFocusedId(String id)
    {
        if (id == null)
        {
            id = "";
        }

        if (id.equals(this.focusedId))
        {
            return;
        }

        this.focusedId = id;

        if (this.focusCallback != null)
        {
            this.focusCallback.accept(this.focusedId);
        }
    }

    public void clearFocus()
    {
        this.setFocusedId("");
    }

    public boolean isFocused(String id)
    {
        return id != null && !id.isEmpty() && id.equals(this.focusedId);
    }

    /**
     * Id of the row under the cursor, or an empty string.
     */
    public String getIdAtCursor(UIContext context)
    {
        int index = this.getIndexAtCursor(context);

        return this.exists(index) ? this.list.get(index) : "";
    }

    public boolean isOrphan(String id)
    {
        return id != null && this.orphans.contains(id);
    }

    public UIBoneTreeList orphans(Collection<String> ids, Function<String, IKey> suffix)
    {
        this.orphans.clear();

        if (ids != null)
        {
            this.orphans.addAll(ids);
        }

        this.orphanSuffix = suffix;

        return this;
    }

    public void clearNavChrome()
    {
        this.orphans.clear();
        this.orphanSuffix = null;
    }

    /**
     * Clears list + metas and starts a custom fill (modifier limb paths, etc.).
     */
    public void beginCustomFill()
    {
        this.clear();
        this.metas.clear();
        this.clearNavChrome();
    }

    public void addCustomRow(String id, String label, int depth, boolean last)
    {
        this.addCustomRow(id, label, depth, 0, last);
    }

    /**
     * Custom fill row with hierarchy guide bitmask ({@code lines}), matching
     * {@link TreeGuides#childLines(int, int, boolean)} from the form bone tree.
     */
    public void addCustomRow(String id, String label, int depth, int lines, boolean last)
    {
        this.list.add(id);
        this.metas.put(id, new Meta(depth, lines, last, label, label));
    }

    public void finishCustomFill()
    {
        this.update();
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.insideHBar(context))
        {
            int x = this.hThumbX();

            this.hDragging = true;
            this.hDragRatio = context.mouseX >= x && context.mouseX < x + this.hThumbWidth() ? (context.mouseX - x) / (float) this.hThumbWidth() : 0.5F;

            return true;
        }

        if (this.area.isInside(context) && context.mouseButton == 0)
        {
            int index = this.getIndexAtCursor(context);

            if (this.exists(index))
            {
                String element = this.list.get(index);

                if (this.checks && this.rowFocus)
                {
                    if (this.isCheckHit(context, index))
                    {
                        this.applySelectionOnClick(index);
                        this.setFocusedId(element);

                        if (this.callback != null)
                        {
                            this.callback.accept(this.getCurrent());
                        }

                        return true;
                    }

                    this.setFocusedId(element);

                    return true;
                }
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void applySelectionOnClick(int index)
    {
        if (!this.checks)
        {
            super.applySelectionOnClick(index);

            return;
        }

        if (this.multi && Window.isShiftPressed() && this.isSelected())
        {
            int first = this.current.get(0);
            int increment = first > index ? -1 : 1;

            for (int i = first + increment; i != index + increment; i += increment)
            {
                this.addIndex(i);
            }

            this.addIndex(index);
        }
        else
        {
            this.toggleIndex(index);
        }

        if (this.rowFocus && this.exists(index))
        {
            this.setFocusedId(this.list.get(index));
        }
    }

    public String getFirstVisible()
    {
        return this.getElementAt(0);
    }

    public void prepend(String id, String label)
    {
        this.list.add(0, id);
        this.metas.put(id, new Meta(0, 0, true, label, label));
        this.update();
    }

    public void setHierarchy(IModel model, Predicate<String> hidden)
    {
        this.metas.clear();

        if (model != null)
        {
            this.emit(boneNodes(model, model.getRootGroupKeys(), hidden), 0, 0, false);
        }
    }

    public void fillBones(IModel model, Collection<String> hidden)
    {
        this.clear();
        this.metas.clear();

        if (model != null)
        {
            Predicate<String> predicate = hidden == null ? null : hidden::contains;

            this.emit(boneNodes(model, model.getRootGroupKeys(), predicate), 0, 0, true);
        }

        this.update();
    }

    public void fillFlat(Collection<String> bones)
    {
        this.clear();
        this.metas.clear();

        this.list.addAll(bones);
        this.update();
    }

    public void fillAttachments(Form form, Collection<String> keys)
    {
        this.clear();
        this.metas.clear();

        Set<String> keySet = new HashSet<>(keys);

        if (form != null)
        {
            this.emit(formNodes(form, "", keySet), 0, 0, true);
        }

        List<String> missed = new ArrayList<>();

        for (String key : keySet)
        {
            if (!this.list.contains(key))
            {
                missed.add(key);
            }
        }

        missed.sort(String::compareToIgnoreCase);
        this.list.addAll(missed);
        this.update();
    }

    private static List<Node> boneNodes(IModel model, Collection<String> bones, Predicate<String> hidden)
    {
        List<Node> nodes = new ArrayList<>();

        for (String bone : bones)
        {
            List<Node> children = boneNodes(model, model.getDirectChildrenKeys(bone), hidden);

            if (hidden == null || !hidden.test(bone))
            {
                Node node = new Node(bone, bone, bone);

                node.children.addAll(children);
                nodes.add(node);
            }
            else
            {
                nodes.addAll(children);
            }
        }

        return nodes;
    }

    private static List<Node> formNodes(Form form, String path, Set<String> keys)
    {
        List<Node> children = new ArrayList<>();

        if (form instanceof ModelForm modelForm)
        {
            ModelInstance instance = ModelFormRenderer.getModel(modelForm);

            if (instance != null && instance.model != null)
            {
                children.addAll(formBoneNodes(form, instance.model, instance.model.getRootGroupKeys(), path, keys));
            }
        }

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child != null)
            {
                children.addAll(formNodes(child, StringUtils.combinePaths(path, part.getId()), keys));
            }
        }

        if (!keys.contains(path))
        {
            return children;
        }

        String trackName = form.getTrackName("");
        String label = trackName.isEmpty() ? form.getFormIdOrName() : trackName;
        Node node = new Node(path, label, label);

        node.children.addAll(children);

        return new ArrayList<>(List.of(node));
    }

    private static List<Node> formBoneNodes(Form owner, IModel model, Collection<String> bones, String formPath, Set<String> keys)
    {
        List<Node> nodes = new ArrayList<>();

        for (String bone : bones)
        {
            String key = StringUtils.combinePaths(formPath, bone);
            List<Node> children = formBoneNodes(owner, model, model.getDirectChildrenKeys(bone), formPath, keys);

            if (keys.contains(key))
            {
                Node node = new Node(key, bone, owner.getTrackName(key));

                node.children.addAll(children);
                nodes.add(node);
            }
            else
            {
                nodes.addAll(children);
            }
        }

        return nodes;
    }

    private void emit(List<Node> nodes, int depth, int lines, boolean fill)
    {
        for (int i = 0; i < nodes.size(); i++)
        {
            Node node = nodes.get(i);
            boolean last = i == nodes.size() - 1;

            this.metas.put(node.id, new Meta(depth, lines, last, node.treeLabel, node.fullLabel));

            if (fill)
            {
                this.list.add(node.id);
            }

            int childLines = TreeGuides.childLines(lines, depth, last);

            this.emit(node.children, depth + 1, childLines, fill);
        }
    }

    @Override
    protected String elementToString(UIContext context, int i, String element)
    {
        Meta meta = this.metas.get(element);

        return meta == null ? element : meta.fullLabel;
    }

    private Meta shownMeta(String element)
    {
        return this.flat || this.isFiltering() ? null : this.metas.get(element);
    }

    protected int indent(String element)
    {
        Meta meta = this.shownMeta(element);

        return meta == null ? 0 : meta.depth * INDENT;
    }

    protected int checkColumnWidth()
    {
        return this.checks ? CHECK_COL : 0;
    }

    protected int rowContentX(String element)
    {
        return this.checkColumnWidth() + ROW_PADDING + this.indent(element);
    }

    /** Where the horizontal guide of a row ends: at the content, unless something is drawn before it (a mark) that the guide must not run under. */
    protected int guideEndX(String element)
    {
        return this.rowContentX(element);
    }

    @Override
    protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
    {
        Meta meta = this.shownMeta(element);
        int depth = meta == null ? 0 : meta.depth;
        int h = this.scroll.scrollItemSize;
        int hs = (int) this.hScroll;
        int guideX = x + this.checkColumnWidth() - hs;
        boolean orphan = this.orphans.contains(element);
        boolean focused = this.rowFocus && this.isFocused(element);

        if (focused && !orphan)
        {
            int wash = BBSSettings.primaryColor != null
                ? Colors.setA(BBSSettings.primaryColor.get(), FOCUS_ROW_ALPHA)
                : Colors.setA(Colors.ACTIVE, FOCUS_ROW_ALPHA);

            context.batcher.box(x, y, x + this.area.w, y + h, wash);
        }

        if (orphan)
        {
            context.batcher.box(x, y, x + this.area.w, y + h, Colors.setA(Colors.RED, 0.35F));
        }

        if (this.checks)
        {
            this.renderCheckbox(context, x, y, h, selected);
        }

        int right = this.renderMarkers(context, element, x, y, h);

        this.beginRowClip(context, x, y, h, right);

        if (meta != null)
        {
            TreeGuides.render(context.batcher, guideX, y, h, depth, meta.lines, meta.last, x + this.guideEndX(element) - hs, ROW_PADDING, INDENT, GUIDE_COLOR);
        }

        String label = this.rowLabel(context, element, i);

        boolean lit = hover || focused || (!this.rowFocus && selected);
        int color = orphan ? Colors.RED : (this.isDisabled(element) ? Colors.GRAY : (lit ? Colors.WHITE : Colors.LIGHTEST_GRAY));
        int textX = x + this.rowContentX(element) - hs;

        /* Without a horizontal scroll the label is cut to the room it has; with it, the row scrolls and the clip does the cutting */
        if (!this.hBarShown && right < x + this.area.w)
        {
            label = context.batcher.getFont().limitToWidth(label, right - textX - 2);
        }

        context.batcher.textShadow(label, textX, y + (h - context.batcher.getFont().getHeight()) / 2, color);
        this.endRowClip(context);
    }

    /** The text of a row as it is drawn (the tree label, or the full one while filtering, with the note of an orphan). */
    private String rowLabel(UIContext context, String element, int i)
    {
        boolean filtering = this.flat || this.isFiltering();
        Meta meta = this.shownMeta(element);
        String label = meta == null
            ? (filtering ? this.elementToString(context, i, element) : element)
            : meta.treeLabel;

        if (this.orphans.contains(element) && this.orphanSuffix != null)
        {
            IKey suffix = this.orphanSuffix.apply(element);

            if (suffix != null)
            {
                label = label + " (" + suffix.get() + ")";
            }
        }

        return label;
    }

    /** @return how far the rows are scrolled to the left, in pixels (what a subclass that draws its own part of a row subtracts) */
    protected final int hScrollOffset()
    {
        return (int) this.hScroll;
    }

    /**
     * Clips what a row draws after the check column: that column stays in place while the rest scrolls, and nothing runs under the
     * vertical scrollbar or the markers.
     *
     * @param right where the row's own content must stop (the markers lane, or the right edge)
     */
    protected final void beginRowClip(UIContext context, int x, int y, int h, int right)
    {
        int left = x + this.checkColumnWidth();
        int end = Math.min(right, x + this.area.w - (this.scroll.hasScrollbar() ? this.scroll.getScrollbarWidth() : 0));

        context.batcher.clip(left, y, Math.max(0, end - left), h, context);
    }

    protected final void endRowClip(UIContext context)
    {
        context.batcher.unclip(context);
    }

    /* Horizontal scroll */

    @Override
    public void update()
    {
        super.update();

        this.widthDirty = true;
    }

    private int markerReserve()
    {
        return this.markers == null ? 0 : 4 * (MARKER + MARKER_GAP) + 3;
    }

    private int viewWidthFor(boolean vertical)
    {
        return this.area.w - this.checkColumnWidth() - (vertical ? this.scroll.getScrollbarWidth() : 0) - this.markerReserve();
    }

    /** The widest row, measured from where the content starts (after the check column). */
    private int measureRows(UIContext context)
    {
        int width = 0;

        for (String element : this.getVisibleList())
        {
            int row = this.rowContentX(element) - this.checkColumnWidth() + context.batcher.getFont().getWidth(this.rowLabel(context, element, 0)) + 6;

            width = Math.max(width, row);
        }

        return width;
    }

    /** Works out whether the rows are wider than the list and, if so, makes room for the horizontal bar below them. */
    private void layoutHorizontal(UIContext context)
    {
        int rowsCount = this.isFiltering() ? this.getVisibleList().size() : this.list.size();
        int signature = rowsCount * 31 + (this.isFiltering() ? 1 : 0) + (this.flat ? 2 : 0) + this.area.w * 7;

        if (this.widthDirty || signature != this.measured)
        {
            this.contentWidth = this.measureRows(context);
            this.measured = signature;
            this.widthDirty = false;
        }

        int rows = rowsCount * this.scroll.scrollItemSize;
        int bar = this.scroll.getScrollbarWidth();
        boolean vertical = rows > this.area.h;
        int view = this.viewWidthFor(vertical);
        boolean horizontal = this.contentWidth > view;

        if (horizontal && !vertical && rows + bar > this.area.h)
        {
            vertical = true;
            view = this.viewWidthFor(true);
            horizontal = this.contentWidth > view;
        }

        this.viewWidth = view;
        this.hBarShown = horizontal;
        this.scroll.scrollSize = rows + (horizontal ? bar : 0);
        this.scroll.clamp();
        this.hScroll = MathUtils.clamp(this.hScroll, 0D, Math.max(0, this.contentWidth - view));

        if (!horizontal)
        {
            this.hDragging = false;
        }
    }

    private int hThumbWidth()
    {
        return Math.max(8, (int) ((long) this.viewWidth * this.viewWidth / Math.max(1, this.contentWidth)));
    }

    private int hTrackX()
    {
        return this.area.x + this.checkColumnWidth();
    }

    private int hThumbX()
    {
        int max = Math.max(1, this.contentWidth - this.viewWidth);

        return this.hTrackX() + (int) (this.hScroll / max * (this.viewWidth - this.hThumbWidth()));
    }

    private boolean insideHBar(UIContext context)
    {
        int y = this.area.ey() - this.scroll.getScrollbarWidth();

        return this.hBarShown && context.mouseY >= y && context.mouseY < this.area.ey()
            && context.mouseX >= this.hTrackX() && context.mouseX < this.hTrackX() + this.viewWidth;
    }

    private void renderHBar(UIContext context)
    {
        if (!this.hBarShown)
        {
            return;
        }

        if (this.hDragging)
        {
            int track = Math.max(1, this.viewWidth - this.hThumbWidth());
            double progress = (context.mouseX - (this.hTrackX() + this.hThumbWidth() * this.hDragRatio)) / track;

            this.hScroll = MathUtils.clamp(progress * (this.contentWidth - this.viewWidth), 0D, this.contentWidth - this.viewWidth);
        }

        int bar = this.scroll.getScrollbarWidth();
        int y = this.area.ey() - bar;
        int x = this.hThumbX();

        Scroll.bar(context.batcher, x, y, x + this.hThumbWidth(), this.area.ey(), 0);
    }

    @Override
    public void render(UIContext context)
    {
        this.layoutHorizontal(context);

        super.render(context);

        this.renderHBar(context);
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (this.hBarShown && this.area.isInside(context))
        {
            double step = 25D * BBSSettings.scrollingSensitivityHorizontal.get();
            double delta = 0D;

            if (context.mouseWheelHorizontal != 0D)
            {
                delta = context.mouseWheelHorizontal * step;
            }
            else if (Window.isShiftPressed() && context.mouseWheel != 0D)
            {
                delta = -context.mouseWheel * step;
            }

            if (delta != 0D)
            {
                this.hScroll = MathUtils.clamp(this.hScroll + delta, 0D, Math.max(0, this.contentWidth - this.viewWidth));

                return true;
            }
        }

        return super.subMouseScrolled(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.hDragging = false;

        return super.subMouseReleased(context);
    }

    private boolean isCheckHit(UIContext context, int listIndex)
    {
        if (!this.checks)
        {
            return false;
        }

        int h = this.scroll.scrollItemSize;
        int row = this.getHoveredIndex(context);
        int y = this.area.y + row * h - (int) this.scroll.getScroll();

        return this.exists(listIndex)
            && row >= 0
            && context.mouseX >= this.area.x
            && context.mouseX < this.area.x + CHECK_COL
            && context.mouseY >= y
            && context.mouseY < y + h;
    }

    private void renderCheckbox(UIContext context, int x, int y, int h, boolean checked)
    {
        int left = x + CHECK_PAD;
        int top = y + (h - CHECK_SIZE) / 2;
        int right = left + CHECK_SIZE;
        int bottom = top + CHECK_SIZE;

        context.batcher.outline(left, top, right, bottom, Colors.LIGHTEST_GRAY);

        if (checked)
        {
            int fill = BBSSettings.primaryColor != null
                ? Colors.setA(BBSSettings.primaryColor.get(), CHECK_FILL_ALPHA)
                : Colors.setA(Colors.ACTIVE, CHECK_FILL_ALPHA);

            context.batcher.box(left + 2, top + 2, right - 2, bottom - 2, fill);
        }
    }

    private int renderMarkers(UIContext context, String element, int x, int y, int h)
    {
        int right = x + this.area.w - 3 - this.scroll.getScrollbarArea().w;

        if (this.markers == null)
        {
            return x + this.area.w;
        }

        Marker[] markers = this.markers.apply(element);

        if (markers == null || markers.length == 0)
        {
            return x + this.area.w;
        }

        this.laneX = right - markers.length * (MARKER + MARKER_GAP);

        for (int slot = 0; slot < markers.length; slot++)
        {
            Marker marker = markers[slot];

            if (marker == null)
            {
                continue;
            }

            int cell = right - (slot + 1) * (MARKER + MARKER_GAP) + MARKER_GAP;
            int size = marker.small ? MARKER / 2 : MARKER;
            int inset = (MARKER - size) / 2;
            int top = y + (h - size) / 2;

            context.batcher.box(cell + inset, top, cell + inset + size, top + size, marker.color);
        }

        return this.laneX;
    }

    private class MarkerLegend implements ITooltip
    {
        private final LabelTooltip label;

        public MarkerLegend(IKey legend)
        {
            this.label = new LabelTooltip(legend, 200, Direction.LEFT);
        }

        @Override
        public IKey getLabel()
        {
            return this.label.getLabel();
        }

        @Override
        public void renderTooltip(UIContext context)
        {
            if (context.mouseX >= UIBoneTreeList.this.laneX)
            {
                this.label.renderTooltip(context);
            }
        }
    }

    private static class Node
    {
        public final String id;
        public final String treeLabel;
        public final String fullLabel;
        public final List<Node> children = new ArrayList<>();

        public Node(String id, String treeLabel, String fullLabel)
        {
            this.id = id;
            this.treeLabel = treeLabel;
            this.fullLabel = fullLabel;
        }
    }

    private static class Meta
    {
        public final int depth;
        public final int lines;
        public final boolean last;
        public final String treeLabel;
        public final String fullLabel;

        public Meta(int depth, int lines, boolean last, String treeLabel, String fullLabel)
        {
            this.depth = depth;
            this.lines = lines;
            this.last = last;
            this.treeLabel = treeLabel;
            this.fullLabel = fullLabel;
        }
    }
}
