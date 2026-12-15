package mchorse.bbs_mod.ui.forms.library;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

/** Coordinates the gesture that reorders user category cards; the order itself is kept by the user section. */
public class FormCategoryDragController
{
    private static final int DRAG_THRESHOLD = 6;

    private final UIFormList list;
    private UIFormCategory source;
    private UIFormCategory target;
    private int startX;
    private int startY;
    private boolean dragging;
    private boolean after;
    private long lastFrame;

    public FormCategoryDragController(UIFormList list)
    {
        this.list = list;
    }

    public static boolean isMovable(UIFormCategory card)
    {
        return card != null && card.category instanceof UserFormCategory && card.section != null;
    }

    public void arm(UIContext context, UIFormCategory card)
    {
        this.cancel();
        this.source = card;
        this.startX = context.mouseX;
        this.startY = context.mouseY - (int) this.list.forms.scroll.getScroll();
    }

    public void cancel()
    {
        this.source = null;
        this.target = null;
        this.dragging = false;
        this.after = false;
    }

    /** Returns -1 when the insertion line goes before the card, 1 after it and 0 when it is not the target. */
    public int getInsertion(UIFormCategory card)
    {
        if (!this.dragging || this.target != card)
        {
            return 0;
        }

        return this.after ? 1 : -1;
    }

    private boolean isDraggingFar(UIContext context)
    {
        int scroll = (int) this.list.forms.scroll.getScroll();

        return Math.abs(context.mouseX - this.startX) + Math.abs(context.mouseY - scroll - this.startY) > DRAG_THRESHOLD;
    }

    private void findTarget(UIContext context)
    {
        this.target = null;

        if (!this.list.forms.area.isInside(context))
        {
            return;
        }

        this.list.forms.apply(context);

        try
        {
            String parentId = this.source.category.getParentId();

            for (UIFormCategory card : this.source.section.cards)
            {
                if (card != this.source && card.isVisible() && isMovable(card)
                    && card.category.getParentId().equals(parentId) && card.area.isInside(context))
                {
                    this.target = card;
                    this.after = context.mouseX > card.area.mx();

                    return;
                }
            }
        }
        finally
        {
            this.list.forms.unapply(context);
        }
    }

    public void update(UIContext context)
    {
        long now = System.currentTimeMillis();
        long elapsed = Math.min(50L, Math.max(0L, now - this.lastFrame));

        this.lastFrame = now;

        if (this.source == null)
        {
            return;
        }

        if (context.hasContextMenu())
        {
            this.cancel();

            return;
        }

        if (!this.dragging && this.isDraggingFar(context))
        {
            this.dragging = true;
        }

        if (!this.dragging)
        {
            return;
        }

        this.findTarget(context);

        if (this.list.forms.area.isInside(context))
        {
            int direction = context.mouseY < this.list.forms.area.y + 28 ? -1
                : context.mouseY > this.list.forms.area.ey() - 28 ? 1 : 0;

            this.list.forms.scroll.scrollBy(direction * elapsed * 0.5D);
        }
    }

    /** Returns whether the release ended a drag, a plain click opens the card as it does when the order is locked. */
    public boolean release(UIContext context)
    {
        if (context.mouseButton != 0 || this.source == null)
        {
            return false;
        }

        UIFormCategory card = this.source;
        boolean wasDragging = this.dragging || this.isDraggingFar(context);

        this.findTarget(context);

        UIFormCategory destination = this.target;
        boolean after = this.after;

        this.cancel();

        if (!wasDragging)
        {
            card.section.toggleCategory(card);

            return false;
        }

        if (destination != null)
        {
            BBSModClient.getFormCategories().getUserForms()
                .moveUserCategory((UserFormCategory) card.category, (UserFormCategory) destination.category, after);
        }

        return true;
    }

    public void render(UIContext context)
    {
        if (this.dragging && this.source != null)
        {
            context.batcher.textCard(this.source.category.getProcessedTitle(), context.mouseX + 12, context.mouseY + 12,
                this.target != null ? BBSSettings.primaryColor(Colors.A100) : Colors.WHITE, Colors.A75);
        }
    }
}
