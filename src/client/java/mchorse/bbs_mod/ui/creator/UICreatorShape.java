package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * UICreatorShape — Vector shape and surface primitive element for UI Creator.
 *
 * <p>Supports solid fills, horizontal and vertical gradients, rectangular outlines,
 * separator divider bars, surface boxes, and drop shadows.</p>
 */
public class UICreatorShape extends UIElement
{
    public static final int SOLID_RECT = 0;
    public static final int GRADIENT_H = 1;
    public static final int GRADIENT_V = 2;
    public static final int OUTLINE = 3;
    public static final int SEPARATOR = 4;
    public static final int SURFACE = 5;
    public static final int DROP_SHADOW = 6;

    public static final IKey[] SHAPE_NAMES = {
        UIKeys.UI_CREATOR_SOLID_RECTANGLE,
        UIKeys.UI_CREATOR_HORIZONTAL_GRADIENT,
        UIKeys.UI_CREATOR_VERTICAL_GRADIENT,
        UIKeys.UI_CREATOR_OUTLINE_FRAME,
        UIKeys.UI_CREATOR_SEPARATOR_LINE,
        UIKeys.UI_CREATOR_SURFACE_BOX,
        UIKeys.UI_CREATOR_DROP_SHADOW
    };

    public int shapeType = SOLID_RECT;
    public int primaryColor = Colors.WHITE;
    public int secondaryColor = Colors.LIGHTEST_GRAY;
    public int thickness = 1;
    public boolean shadow = false;
    public boolean border = true;

    public UICreatorShape()
    {
        super();

        this.wh(80, 40);
    }

    public UICreatorShape(int shapeType)
    {
        this();

        this.shapeType = shapeType;

        if (shapeType == DROP_SHADOW)
        {
            this.primaryColor = 0x66000000;
            this.secondaryColor = 0x00000000;
        }
    }

    public UICreatorShape shapeType(int type)
    {
        this.shapeType = type;

        if (type == DROP_SHADOW && this.primaryColor == Colors.WHITE)
        {
            this.primaryColor = 0x66000000;
            this.secondaryColor = 0x00000000;
        }

        return this;
    }

    public UICreatorShape primaryColor(int color)
    {
        this.primaryColor = color;

        return this;
    }

    public UICreatorShape secondaryColor(int color)
    {
        this.secondaryColor = color;

        return this;
    }

    public UICreatorShape thickness(int thickness)
    {
        this.thickness = thickness;

        return this;
    }

    public UICreatorShape surface(boolean shadow, boolean border)
    {
        this.shadow = shadow;
        this.border = border;

        return this;
    }

    @Override
    public void render(UIContext context)
    {
        int x1 = this.area.x;
        int y1 = this.area.y;
        int x2 = this.area.ex();
        int y2 = this.area.ey();
        int t = Math.max(1, this.thickness);

        switch (this.shapeType)
        {
            case GRADIENT_H:
                context.batcher.gradientHBox(x1, y1, x2, y2, this.primaryColor, this.secondaryColor);
                break;

            case GRADIENT_V:
                context.batcher.gradientVBox(x1, y1, x2, y2, this.primaryColor, this.secondaryColor);
                break;

            case OUTLINE:
                context.batcher.outline(x1, y1, x2, y2, this.primaryColor, t);
                break;

            case SEPARATOR:
                if (this.area.w >= this.area.h)
                {
                    int my = this.area.my() - t / 2;

                    context.batcher.box(x1, my, x2, my + t, this.primaryColor);
                }
                else
                {
                    int mx = this.area.mx() - t / 2;

                    context.batcher.box(mx, y1, mx + t, y2, this.primaryColor);
                }
                break;

            case SURFACE:
                context.batcher.box(x1, y1, x2, y2, this.primaryColor);
                if (this.border)
                {
                    context.batcher.outline(x1, y1, x2, y2, Colors.A50 | Colors.WHITE, 1);
                }
                if (this.shadow)
                {
                    context.batcher.dropShadow(x1, y1, x2, y2, 4, 0x44000000, 0x00000000);
                }
                break;

            case DROP_SHADOW:
                context.batcher.dropShadow(x1, y1, x2, y2, t * 2, this.primaryColor, this.secondaryColor);
                break;

            case SOLID_RECT:
            default:
                context.batcher.box(x1, y1, x2, y2, this.primaryColor);
                break;
        }
    }
}
