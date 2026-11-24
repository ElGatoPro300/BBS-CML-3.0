package mchorse.bbs_mod.modifiers.ui.limb;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Read-only tree of a form and its nested body-part forms (the same shape as the
 * form editor tree) used to pick which form's bones the Limb selector shows.
 * It never edits forms; scrolls vertically and, with Shift or the bottom bar,
 * horizontally.
 */
public class UIFormTreeSelector extends UIElement
{
    private static final int ROW_HEIGHT = UIStringList.DEFAULT_HEIGHT;
    private static final int INDENT = 8;
    private static final int PADDING = 4;
    private static final int THUMBNAIL_WIDTH = 40;

    /**
     * @param prefix body-part chain from the owner form ({@code ""} for the owner)
     */
    public record Node(Form form, String prefix, int depth, String label)
    {
    }

    private final List<Node> nodes = new ArrayList<>();
    private final Scroll scroll;
    private final Scroll hScroll;
    private final Area hArea = new Area();
    private final Consumer<Node> callback;

    private int selected;
    private boolean selectOwner = true;
    private int contentWidth;
    private boolean measured;

    public UIFormTreeSelector(Consumer<Node> callback)
    {
        this.callback = callback;
        this.scroll = new Scroll(this.area, ROW_HEIGHT);
        this.scroll.cancelScrollEdge = true;
        this.hScroll = new Scroll(this.hArea, 1, ScrollDirection.HORIZONTAL);
    }

    /**
     * Whether the owner (root) row can be picked; when not, it is dimmed and
     * nothing is selected until a nested form is clicked.
     */
    public void ownerSelectable(boolean selectOwner)
    {
        this.selectOwner = selectOwner;
    }

    /**
     * Rebuilds the tree below {@code owner} and keeps the node with the same
     * prefix selected when it still exists (else the owner).
     */
    public void setForm(Form owner, String keepPrefix)
    {
        this.nodes.clear();

        if (owner != null)
        {
            this.collect(owner, "", 0);
        }

        this.selected = this.selectOwner ? 0 : -1;
        this.measured = false;

        for (int i = 0; i < this.nodes.size(); i++)
        {
            if (this.nodes.get(i).prefix().equals(keepPrefix) && (this.selectOwner || i > 0))
            {
                this.selected = i;

                break;
            }
        }
    }

    public Node getSelected()
    {
        return this.selected >= 0 && this.selected < this.nodes.size() ? this.nodes.get(this.selected) : null;
    }

    private void collect(Form form, String prefix, int depth)
    {
        this.nodes.add(new Node(form, prefix, depth, form.getDisplayName()));

        for (BodyPart part : form.parts.getAllTyped())
        {
            Form child = part.getForm();

            if (child != null)
            {
                this.collect(child, LimbTarget.childPrefix(prefix, part.getUid()), depth + 1);
            }
        }
    }

    private void measure(UIContext context)
    {
        if (this.measured)
        {
            return;
        }

        this.contentWidth = 0;

        for (Node node : this.nodes)
        {
            int width = PADDING + node.depth() * INDENT + context.batcher.getFont().getWidth(node.label()) + PADDING;

            this.contentWidth = Math.max(this.contentWidth, width);
        }

        this.measured = true;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.scroll.mouseClicked(context) || this.hScroll.mouseClicked(context))
        {
            return true;
        }

        if (context.mouseButton != 0 || !this.area.isInside(context))
        {
            return super.subMouseClicked(context);
        }

        int index = (context.mouseY - this.area.y + (int) this.scroll.getScroll()) / ROW_HEIGHT;

        if (index == 0 && !this.selectOwner)
        {
            return true;
        }

        if (index >= 0 && index < this.nodes.size())
        {
            this.selected = index;
            this.callback.accept(this.nodes.get(index));

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        return Window.isShiftPressed() ? this.hScroll.mouseScroll(context) : this.scroll.mouseScroll(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);
        this.hScroll.mouseReleased(context);

        return super.subMouseReleased(context);
    }

    @Override
    public void render(UIContext context)
    {
        this.measure(context);
        this.hArea.copy(this.area);
        this.scroll.setSize(this.nodes.size());
        this.scroll.clamp();
        this.hScroll.setSize(this.contentWidth + (this.showThumbnails() ? THUMBNAIL_WIDTH : 0));
        this.hScroll.clamp();
        this.scroll.drag(context);
        this.hScroll.drag(context);

        this.area.render(context.batcher, Colors.A50);
        context.batcher.clip(this.area, context);
        this.renderRows(context);
        this.scroll.renderScrollbar(context.batcher);
        this.hScroll.renderScrollbar(context.batcher);
        context.batcher.unclip(context);

        super.render(context);
    }

    private boolean showThumbnails()
    {
        return BBSSettings.modifiersShowFormTreeThumbnails != null
            && BBSSettings.modifiersShowFormTreeThumbnails.get();
    }

    /** Same crop as the form editor tree: a 40 px wide preview pinned to the right edge. */
    private void renderThumbnail(UIContext context, Form form, int y)
    {
        int x = this.area.ex() - THUMBNAIL_WIDTH;

        context.batcher.clip(x, y, THUMBNAIL_WIDTH, ROW_HEIGHT, context);
        FormUtilsClient.renderUI(form, context, x, y - 10, x + THUMBNAIL_WIDTH, y + 30);
        context.batcher.unclip(context);
    }

    private void renderRows(UIContext context)
    {
        int offsetX = this.area.x - (int) this.hScroll.getScroll();
        int textHeight = context.batcher.getFont().getHeight();
        boolean thumbnails = this.showThumbnails();

        for (int i = 0; i < this.nodes.size(); i++)
        {
            int y = this.area.y + i * ROW_HEIGHT - (int) this.scroll.getScroll();

            if (y + ROW_HEIGHT < this.area.y || y > this.area.ey())
            {
                continue;
            }

            Node node = this.nodes.get(i);
            boolean hover = this.area.isInside(context) && context.mouseY >= y && context.mouseY < y + ROW_HEIGHT;

            if (i == this.selected)
            {
                int c1 = Colors.A50 | BBSSettings.primaryColor.get();
                int c2 = Colors.A50 | BBSSettings.secondaryColor.get();

                context.batcher.gradientHBox(this.area.x, y, this.area.ex(), y + ROW_HEIGHT, c1, c2);
            }

            context.batcher.textShadow(
                node.label(),
                offsetX + PADDING + node.depth() * INDENT,
                y + (ROW_HEIGHT - textHeight) / 2,
                !this.selectOwner && i == 0 ? Colors.GRAY : (hover ? Colors.HIGHLIGHT : Colors.WHITE)
            );

            if (thumbnails)
            {
                this.renderThumbnail(context, node.form(), y);
            }
        }
    }
}
