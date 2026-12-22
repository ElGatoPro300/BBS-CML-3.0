package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class UIIcon extends UIClickable<UIIcon>
{
    private static final float FAINT_OPACITY = 0.35F;
    private static final float FAINT_HOVER = 0.25F;

    private Icon icon;
    private Supplier<Icon> iconSupplier;

    public int iconColor = Colors.WHITE;
    public int hoverColor = Colors.LIGHTEST_GRAY;
    public int activeColor = Colors.LIGHTEST_GRAY;

    public int disabledColor = 0x80404040;
    
    private boolean active;

    public UIIcon(Icon icon, Consumer<UIIcon> callback)
    {
        super(callback);

        this.icon = icon;
        this.wh(20, 20);
    }

    public UIIcon(Supplier<Icon> iconSupplier, Consumer<UIIcon> callback)
    {
        super(callback);

        this.iconSupplier = iconSupplier;
        this.wh(20, 20);
    }

    public Icon getIcon()
    {
        if (this.iconSupplier != null)
        {
            Icon icon = this.iconSupplier.get();

            if (icon != null)
            {
                return icon;
            }
        }

        return this.icon;
    }

    public UIIcon both(Icon icon)
    {
        this.icon = icon;

        return this;
    }

    public UIIcon both(Supplier<Icon> icon)
    {
        this.iconSupplier = icon;

        return this;
    }

    public UIIcon iconColor(int color)
    {
        this.iconColor = color;

        return this;
    }

    public UIIcon hoverColor(int color)
    {
        this.hoverColor = color;

        return this;
    }

    public UIIcon disabledColor(int color)
    {
        this.disabledColor = color;

        return this;
    }

    private int activeBackground;
    private boolean activePrimary;

    public UIIcon activeColor(int color)
    {
        this.activeColor = color;

        return this;
    }

    public UIIcon activeBackground(int color)
    {
        this.activeBackground = color;
        this.activePrimary = false;

        return this;
    }

    public UIIcon activePrimary()
    {
        this.activePrimary = true;

        return this;
    }

    private BooleanSupplier highlight;
    private Direction highlightEdge = Direction.BOTTOM;
    private BooleanSupplier faint;

    public UIIcon active(boolean active)
    {
        this.active = active;

        return this;
    }

    public boolean isActive()
    {
        return this.active;
    }

    public UIIcon highlight(BooleanSupplier when, Direction edge)
    {
        this.highlight = when;
        this.highlightEdge = edge;

        return this;
    }

    /** Draws the icon faint while what it stands for is off, also when it is active; it can be clicked all the same. */
    public UIIcon faint(BooleanSupplier when)
    {
        this.faint = when;

        return this;
    }

    public boolean isHighlighted()
    {
        return this.highlight != null && this.highlight.getAsBoolean();
    }

    @Override
    protected UIIcon get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        if (this.isHighlighted())
        {
            context.batcher.highlight(this.area, this.highlightEdge);
        }

        Icon icon = this.getIcon();
        int color;

        if (this.active)
        {
            if (this.activePrimary)
            {
                UISurfaceControl.renderActiveIconBackground(context, this.area, this.getHoverFactor());
            }
            else if (this.activeBackground != 0)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), this.activeBackground);
            }
        }

        if (this.isEnabled())
        {
            if (this.active)
            {
                color = this.activePrimary
                    ? Colors.WHITE
                    : (this.activeBackground != 0 ? this.iconColor : (Colors.A100 | this.activeColor));
            }
            else
            {
                color = Colors.interpolate(this.iconColor, this.hoverColor, this.getHoverFactor());
            }
        }
        else
        {
            color = this.disabledColor;
        }

        if (this.isEnabled() && this.faint != null && this.faint.getAsBoolean())
        {
            color = Colors.setA(color, FAINT_OPACITY + FAINT_HOVER * this.getHoverFactor());
        }

        context.batcher.icon(icon, color, this.area.mx(), this.area.my(), 0.5F, 0.5F);
    }
}
