package mchorse.bbs_mod.ui.forms.library;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.library.LibraryOrder;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.forms.categories.UIFormSection;
import mchorse.bbs_mod.ui.forms.library.UIFormLibraryGrid.Entry;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

/** Coordinates pointer gestures; persistence and ordered transfers belong to the library. */
public class FormLibraryDragController
{
    private final UIFormList list;
    private Entry source;
    private Entry insertion;
    private UIFormCategory target;
    private UIFormCategory hovering;
    private int startX;
    private int startY;
    private boolean dragging;
    private boolean after;
    private boolean searchSuspended;
    private long hoverStart;
    private long lastFrame;

    public FormLibraryDragController(UIFormList list)
    {
        this.list = list;
    }

    public void arm(UIContext context, Entry entry)
    {
        this.cancel();
        this.source = entry;
        this.startX = context.mouseX;
        this.startY = context.mouseY - (int) this.list.forms.scroll.getScroll();
    }

    public boolean isInsertionTarget(Entry entry)
    {
        return this.dragging && this.insertion != null && this.target != null
            && this.target.category instanceof UserFormCategory
            && this.insertion.category() == entry.category() && this.insertion.form() == entry.form();
    }

    public boolean isAfter()
    {
        return this.after;
    }

    public boolean isTarget(UIFormCategory category)
    {
        return this.dragging && this.target == category && category.category instanceof UserFormCategory;
    }

    public void cancel()
    {
        this.source = null;
        this.target = null;
        this.insertion = null;
        this.hovering = null;
        this.dragging = false;

        if (this.searchSuspended)
        {
            this.searchSuspended = false;
            this.list.refreshSearch();
        }
    }

    private void findTarget(UIContext context)
    {
        this.target = null;
        this.insertion = null;
        this.after = false;

        if (!this.list.forms.area.isInside(context))
        {
            return;
        }

        this.list.forms.apply(context);

        try
        {
            if (this.list.results.isVisible())
            {
                this.findGridTarget(this.list.results, context);
                return;
            }

            for (UIFormSection section : this.list.sections)
            {
                if (!section.isVisible())
                {
                    continue;
                }

                if (section.drawer.isOpen() && section.drawer.area.isInside(context))
                {
                    this.target = section.drawer.getCategory();
                    this.findGridTarget(section.drawer.grid, context);
                    return;
                }

                for (UIFormCategory card : section.cards)
                {
                    if (card.isVisible() && card.area.isInside(context))
                    {
                        this.target = card;
                        return;
                    }
                }

                if (section.area.isInside(context) && context.mouseY < section.area.y + UIFormSection.HEADER_H)
                {
                    this.target = section.getFolder();
                    return;
                }
            }
        }
        finally
        {
            this.list.forms.unapply(context);
        }
    }

    private void findGridTarget(UIFormLibraryGrid grid, UIContext context)
    {
        this.insertion = grid.hovered(context);

        if (this.insertion != null)
        {
            this.target = this.insertion.category();
            this.after = grid.isAfter(context);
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

        if (!this.dragging && Math.abs(context.mouseX - this.startX) + Math.abs(context.mouseY - this.startY) > 6)
        {
            this.dragging = true;

            if (this.list.results.isVisible())
            {
                this.searchSuspended = true;
                this.list.showCategoryDestinations();
            }
        }

        if (!this.dragging)
        {
            return;
        }

        this.findTarget(context);

        if (this.target != this.hovering)
        {
            this.hovering = this.target;
            this.hoverStart = now;
        }
        else if (this.hovering != null && now - this.hoverStart > 700L && !this.list.results.isVisible())
        {
            UIFormSection section = this.hovering.section;

            if (this.hovering == section.getFolder())
            {
                /* Hovering the breadcrumb goes up without releasing the form. */
                int headerBottom = section.area.y + UIFormSection.HEADER_H - (int) this.list.forms.scroll.getScroll();

                if (context.mouseY < headerBottom)
                {
                    section.browse(this.hovering.category.getParentId());
                }
            }
            else if (!section.isCategoryActive(this.hovering))
            {
                section.toggleCategory(this.hovering);
            }

            this.hoverStart = now;
        }

        if (this.list.forms.area.isInside(context))
        {
            int direction = context.mouseY < this.list.forms.area.y + 28 ? -1
                : context.mouseY > this.list.forms.area.ey() - 28 ? 1 : 0;

            this.list.forms.scroll.scrollBy(direction * elapsed * 0.5D);
        }
    }

    public boolean release(UIContext context)
    {
        if (context.mouseButton != 0 || this.source == null)
        {
            return false;
        }

        Entry entry = this.source;
        /* A quick gesture can press and release between two rendered frames. */
        boolean wasDragging = this.dragging
            || Math.abs(context.mouseX - this.startX) + Math.abs(context.mouseY - this.startY) > 6;

        this.findTarget(context);
        UIFormCategory destination = this.target;
        int index = destination == null ? 0 : destination.category.getForms().size();

        if (this.insertion != null)
        {
            index = LibraryOrder.identityIndex(destination.category.getForms(), this.insertion.form()) + (this.after ? 1 : 0);
        }

        this.cancel();

        if (wasDragging && destination != null && destination.category instanceof UserFormCategory userCategory)
        {
            Form moved = BBSModClient.getFormCategories().getUserForms()
                .transferForm(entry.category().category, userCategory, entry.form(), index);

            if (moved != null)
            {
                this.list.setupForms(BBSModClient.getFormCategories());
                this.list.setSelected(moved);
                this.list.palette.accept(moved);
            }
        }

        return wasDragging;
    }

    public void render(UIContext context)
    {
        if (this.dragging && this.source != null)
        {
            String name = this.source.form().getDisplayName();

            context.batcher.textCard(name, context.mouseX + 12, context.mouseY + 12,
                this.target != null && this.target.category instanceof UserFormCategory
                    ? BBSSettings.primaryColor(Colors.A100) : Colors.WHITE, Colors.A75);
        }
    }
}
