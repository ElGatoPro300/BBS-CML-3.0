package mchorse.bbs_mod.modifiers.types.variables;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Picker of the target of a rule: the modifiers of the stack as rows that open onto their targets, and the targets that have
 * others under them (the limbs of a modifier, one limb and its channels, the bindings) open the same way. The two top levels
 * remember if they were open, like the sections of the editors; the rest start closed. While the search box has text the
 * tree is shown open and reduced to the rows that match, or that hold one that does.
 */
public class UIRuleTargetPickerPanel extends UIOverlayPanel
{
    private static final int ROW_HEIGHT = 18;
    private static final int INDENT = 12;
    /* Only the rows down to this depth are remembered between sessions; a rig can have a hundred bones */
    private static final int REMEMBERED_DEPTH = 1;

    private final List<RuleTargetNode> roots;
    private final UITextbox search;
    private final UIScrollView list;
    private final Set<String> open = new HashSet<>();

    public UIRuleTargetPickerPanel(IKey title, List<RuleTargetNode> roots)
    {
        super(title);

        this.roots = roots;
        this.resizable(220, 160);

        this.search = new UITextbox(256, (text) -> this.rebuild());
        this.search.relative(this.content).xy(6, 6).w(1F, -12).h(20);

        this.list = UI.scrollView(0, 0);
        this.list.relative(this.content).xy(6, 30).w(1F, -12).h(1F, -36);

        this.content.add(this.search, this.list);
        this.rebuild();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.search);
    }

    private void rebuild()
    {
        String query = this.search.getText().trim().toLowerCase(Locale.ROOT);
        List<Row> rows = new ArrayList<>();

        this.collect(this.roots, 0, query, rows);

        double scroll = this.list.scroll.getScroll();

        this.list.removeAll();

        for (Row row : rows)
        {
            this.list.add(row);
        }

        /* Before the panel is on screen the first layout does it */
        if (this.getContext() != null)
        {
            this.list.resize();
            this.list.scroll.setScroll(scroll);
            this.list.scroll.clamp();
        }
    }

    private void collect(List<RuleTargetNode> nodes, int depth, String query, List<Row> out)
    {
        for (RuleTargetNode node : nodes)
        {
            if (!query.isEmpty() && !this.matches(node, query))
            {
                continue;
            }

            boolean open = node.isGroup() && this.isOpen(node, depth, query);

            out.add(new Row(node, depth, open));

            if (open)
            {
                this.collect(node.children(), depth + 1, query, out);
            }
        }
    }

    /** Whether the row, or one under it, has the text; a row that matches by itself shows all its children. */
    private boolean matches(RuleTargetNode node, String query)
    {
        if (node.label().get().toLowerCase(Locale.ROOT).contains(query))
        {
            return true;
        }

        if (!node.isGroup())
        {
            return false;
        }

        for (RuleTargetNode child : node.children())
        {
            if (this.matches(child, query))
            {
                return true;
            }
        }

        return false;
    }

    private boolean isOpen(RuleTargetNode node, int depth, String query)
    {
        if (!query.isEmpty())
        {
            return true;
        }

        if (depth <= REMEMBERED_DEPTH && BBSSettings.editorLayoutSettings != null)
        {
            return BBSSettings.editorLayoutSettings.getSectionExpanded(this.stateKey(node), false);
        }

        return this.open.contains(node.id());
    }

    private void toggle(RuleTargetNode node, int depth)
    {
        boolean open = !this.isOpen(node, depth, "");

        if (depth <= REMEMBERED_DEPTH && BBSSettings.editorLayoutSettings != null)
        {
            BBSSettings.editorLayoutSettings.setSectionExpanded(this.stateKey(node), open);
        }
        else if (open)
        {
            this.open.add(node.id());
        }
        else
        {
            this.open.remove(node.id());
        }

        /* The row that was clicked is replaced: after the click has been handled */
        UIContext context = this.getContext();

        if (context == null)
        {
            this.rebuild();
        }
        else
        {
            context.defer(this::rebuild);
        }
    }

    private String stateKey(RuleTargetNode node)
    {
        return "rules.target." + node.id();
    }

    private class Row extends UIClickable<Row>
    {
        private final RuleTargetNode node;
        private final int depth;
        private final boolean open;

        private Row(RuleTargetNode node, int depth, boolean open)
        {
            super(null);

            this.node = node;
            this.depth = depth;
            this.open = open;

            this.h(ROW_HEIGHT);
        }

        @Override
        protected Row get()
        {
            return this;
        }

        @Override
        protected void click(int mouseButton)
        {
            if (this.node.isGroup())
            {
                UIRuleTargetPickerPanel.this.toggle(this.node, this.depth);
            }
            else
            {
                UIRuleTargetPickerPanel.this.close();
                this.node.pick();
            }
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            boolean top = this.depth == 0;
            int x = this.area.x + this.depth * INDENT + 2;

            if (top)
            {
                this.area.render(context.batcher, 0x44000000);
            }

            if (this.hover)
            {
                this.area.render(context.batcher, Colors.setA(Colors.WHITE, 0.12F));
            }

            if (this.node.isGroup())
            {
                context.batcher.icon(this.open ? Icons.ARROW_DOWN : Icons.ARROW_RIGHT, Colors.WHITE, x, this.area.y + 1);

                x += 16;
            }
            else
            {
                x += 6;
            }

            FontRenderer font = context.batcher.getFont();
            String label = font.limitToWidth(this.node.label().get(), this.area.ex() - x - 4);

            context.batcher.text(label, x, this.area.my(font.getHeight()), top || this.node.isGroup() ? Colors.WHITE : 0xFFDDDDDD, true);
        }
    }
}
