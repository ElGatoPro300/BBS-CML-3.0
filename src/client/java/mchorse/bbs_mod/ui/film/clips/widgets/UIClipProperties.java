package mchorse.bbs_mod.ui.film.clips.widgets;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.UIConstants;

import java.util.ArrayList;
import java.util.List;

/** Arranges clip properties using shared columns and scroll views, including tall sections. */
public final class UIClipProperties extends UIScrollView
{
    private final boolean horizontal;
    private final List<UIScrollView> sections = new ArrayList<>();
    private boolean arranging;

    public UIClipProperties(boolean horizontal)
    {
        super(horizontal ? ScrollDirection.HORIZONTAL : ScrollDirection.VERTICAL);

        this.horizontal = horizontal;
        this.scroll.cancelScrolling();

        if (horizontal)
        {
            this.column(UIConstants.MARGIN).scroll().width(220).padding(UIConstants.SCROLL_PADDING);
        }
        else
        {
            this.column(UIConstants.MARGIN).scroll().vertical().stretch().padding(UIConstants.SCROLL_PADDING);
        }
    }

    /** Called after the panel has registered its sections, preserving their original order. */
    public void finish()
    {
        if (!this.horizontal || !this.sections.isEmpty())
        {
            return;
        }

        List<IUIElement> children = new ArrayList<>(this.getChildren());
        this.removeAll();

        for (IUIElement child : children)
        {
            UIScrollView section = new UIScrollView()
            {
                @Override
                public void resize()
                {
                    /* A child column cannot reapply its parent's stateful layout on its own. */
                    if (!UIClipProperties.this.arranging)
                    {
                        UIClipProperties.this.resize();

                        return;
                    }
                    super.resize();
                }

                @Override
                protected IUIElement childrenMouseScrolled(UIContext context)
                {
                    /* Shift-wheel always reaches the containing horizontal property strip. */
                    return Window.isShiftPressed() ? null : super.childrenMouseScrolled(context);
                }
            };
            section.scroll.cancelScrolling();
            section.column(UIConstants.MARGIN).vertical().stretch().scroll().padding(UIConstants.SCROLL_PADDING);
            section.add(child);
            this.sections.add(section);
            this.add(section);
        }
    }

    @Override
    public void resize()
    {
        if (this.arranging)
        {
            return;
        }

        this.arranging = true;

        try
        {
            this.arrangeSections();
        }
        finally
        {
            this.arranging = false;
        }
    }

    private void arrangeSections()
    {
        if (!this.horizontal)
        {
            super.resize();

            return;
        }

        /* Measure wrapped fields at the assigned width before capping the section's viewport. */
        for (int pass = 0; pass < 2; pass++)
        {
            super.resize();

            if (this.horizontal)
            {
                int width = Math.max(120, Math.min(240, this.area.w - UIConstants.SCROLL_PADDING * 2));
                int height = Math.max(20, this.area.h - UIConstants.SCROLL_PADDING * 2 - this.scroll.getScrollbarWidth());
                this.column().width(width);

                for (UIScrollView section : this.sections)
                {
                    UIElement content = (UIElement) section.getChildren().get(0);
                    int natural = content.getFlex().getH() + UIConstants.SCROLL_PADDING * 2;
                    section.w(width).h(Math.min(height, Math.max(20, natural)));
                }
            }
        }
        super.resize();
    }

    @Override
    public void render(UIContext context)
    {
        if (this.horizontal)
        {
            int maximum = Math.max(20, this.area.h - UIConstants.SCROLL_PADDING * 2 - this.scroll.getScrollbarWidth());

            for (UIScrollView section : this.sections)
            {
                UIElement content = (UIElement) section.getChildren().get(0);
                int natural = content.getFlex().getH() + UIConstants.SCROLL_PADDING * 2;

                if (section.area.h != Math.min(maximum, Math.max(20, natural)))
                {
                    this.resize();

                    break;
                }
            }
        }

        super.render(context);
    }
}
