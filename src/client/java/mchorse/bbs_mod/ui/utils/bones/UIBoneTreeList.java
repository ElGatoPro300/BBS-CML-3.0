package mchorse.bbs_mod.ui.utils.bones;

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
import mchorse.bbs_mod.ui.utils.TreeGuides;
import mchorse.bbs_mod.utils.Direction;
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

    @Override
    protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
    {
        boolean filtering = this.flat || this.isFiltering();
        Meta meta = this.shownMeta(element);
        int depth = meta == null ? 0 : meta.depth;
        int h = this.scroll.scrollItemSize;
        int guideX = x + this.checkColumnWidth();

        if (this.checks)
        {
            this.renderCheckbox(context, x, y, h, selected);
        }

        if (meta != null)
        {
            TreeGuides.render(context.batcher, guideX, y, h, depth, meta.lines, meta.last, x + this.rowContentX(element), ROW_PADDING, INDENT, GUIDE_COLOR);
        }

        String label = meta == null
            ? (filtering ? this.elementToString(context, i, element) : element)
            : meta.treeLabel;
        boolean lit = hover || selected;
        int color = this.isDisabled(element) ? Colors.GRAY : (lit ? Colors.WHITE : Colors.LIGHTEST_GRAY);
        int textX = x + this.rowContentX(element);
        int right = this.renderMarkers(context, element, x, y, h);

        if (right < x + this.area.w)
        {
            label = context.batcher.getFont().limitToWidth(label, right - textX - 2);
        }

        context.batcher.textShadow(label, textX, y + (h - context.batcher.getFont().getHeight()) / 2, color);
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
            context.batcher.box(left + 2, top + 2, right - 2, bottom - 2, Colors.ACTIVE);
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
