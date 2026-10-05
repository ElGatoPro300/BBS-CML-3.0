package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * UICreatorContainer — Container and grouping element for UI Creator.
 *
 * <p>Groups child elements together in freeform mode or auto-layout (Row / Column)
 * modes with configurable padding and margins.</p>
 */
public class UICreatorContainer extends UIElement
{
    public static final int LAYOUT_FREEFORM = 0;
    public static final int LAYOUT_ROW = 1;
    public static final int LAYOUT_COLUMN = 2;

    public String title = "Group";
    public int layoutMode = LAYOUT_FREEFORM;
    public int margin = 4;
    public int padding = 4;
    public int backgroundColor = 0x22FFFFFF;
    public int borderColor = 0x88FFFFFF;

    public UICreatorContainer()
    {
        super();

        this.culled = false;
        this.wh(160, 100);
    }

    @Override
    public boolean canBeRendered(Area viewport)
    {
        return true;
    }

    public void applyLayout()
    {
        this.post(null);

        if (this.layoutMode == LAYOUT_ROW)
        {
            this.row(this.margin).padding(this.padding);
        }
        else if (this.layoutMode == LAYOUT_COLUMN)
        {
            this.column(this.margin).padding(this.padding);
        }

        this.resize();
    }

    @Override
    public void render(UIContext context)
    {
        /* Render container fill */
        if (this.backgroundColor != 0)
        {
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), this.backgroundColor);
        }

        /* Render container border and title */
        if (this.borderColor != 0)
        {
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), this.borderColor, 1);
        }

        if (this.title != null && !this.title.isEmpty() && this.area.w >= 40 && this.area.h >= 16)
        {
            int strWidth = context.batcher.getFont().getWidth(this.title);

            context.batcher.box(this.area.x + 2, this.area.y + 2, this.area.x + strWidth + 6, this.area.y + 12, 0xAA000000);
            context.batcher.text(this.title, this.area.x + 4, this.area.y + 3, Colors.WHITE);
        }

        for (IUIElement element : this.getChildren())
        {
            if (element.isVisible())
            {
                element.render(context);
            }
        }
    }
}
