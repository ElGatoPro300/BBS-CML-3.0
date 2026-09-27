package mchorse.bbs_mod.ui.utils.bones;

import mchorse.bbs_mod.cubic.IModel;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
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

            int childLines = childGuideLines(lines, depth, last);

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

    protected int rowContentX(String element)
    {
        return ROW_PADDING + this.indent(element);
    }

    @Override
    protected void renderElementPart(UIContext context, String element, int i, int x, int y, boolean hover, boolean selected)
    {
        boolean filtering = this.flat || this.isFiltering();
        Meta meta = this.shownMeta(element);
        int depth = meta == null ? 0 : meta.depth;
        int h = this.scroll.scrollItemSize;

        if (meta != null)
        {
            this.renderTreeGuides(context, x, y, depth, meta.lines, meta.last, x + this.rowContentX(element));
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

    protected void renderTreeGuides(UIContext context, int x, int y, int depth, int lines, boolean last, int textX)
    {
        if (depth <= 0)
        {
            return;
        }

        int h = this.scroll.scrollItemSize;
        int mid = y + h / 2;

        for (int level = 0; level < depth - 1; level++)
        {
            if ((lines & (1 << level)) != 0)
            {
                int lx = this.guideX(x, level);
                context.batcher.box(lx, y, lx + 1, y + h, GUIDE_COLOR);
            }
        }

        int lx = this.guideX(x, depth - 1);
        context.batcher.box(lx, y, lx + 1, last ? mid + 1 : y + h, GUIDE_COLOR);
        context.batcher.box(lx + 1, mid, textX - 2, mid + 1, GUIDE_COLOR);
    }

    protected int guideX(int x, int level)
    {
        return x + ROW_PADDING + level * INDENT + 2;
    }

    public static int childGuideLines(int lines, int depth, boolean last)
    {
        return !last && depth > 0 ? lines | (1 << (depth - 1)) : lines;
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
