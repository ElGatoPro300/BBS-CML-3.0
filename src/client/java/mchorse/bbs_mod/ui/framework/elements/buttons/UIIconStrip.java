package mchorse.bbs_mod.ui.framework.elements.buttons;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.input.IGamepadTargets;
import mchorse.bbs_mod.ui.framework.tooltips.ITooltip;
import mchorse.bbs_mod.ui.framework.tooltips.LabelTooltip;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIConstants;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared body of the icon strips: items, cells, hit-testing and painting.
 */
public abstract class UIIconStrip<T> extends UIClickable<T> implements IGamepadTargets
{
    public static final int CELL = 20;
    protected static final int INACTIVE = Colors.setA(Colors.WHITE, 0.35F);

    protected final List<Item> items = new ArrayList<>();
    protected float align = 1F;
    protected boolean stretch;

    public UIIconStrip(Consumer<T> callback)
    {
        super(callback);
        this.h(UIConstants.CONTROL_HEIGHT);
    }

    public int getCount()
    {
        return this.items.size();
    }

    public int getPreferredWidth()
    {
        return this.items.size() * CELL;
    }

    protected void addItem(Icon icon, IKey tooltip)
    {
        this.items.add(new Item(icon, tooltip));
    }

    protected abstract boolean isActive(int index);

    protected abstract boolean pick(int index);

    protected int getCellWidth()
    {
        if (this.items.isEmpty())
        {
            return CELL;
        }

        return Math.max(1, Math.min(CELL, this.area.w / this.items.size()));
    }

    public UIElement labelRow(IKey label)
    {
        return UI.labelRow(label, this.getPreferredWidth(), this);
    }

    public T align(float align)
    {
        this.align = align;

        return this.get();
    }

    public T stretch()
    {
        this.stretch = true;

        return this.get();
    }

    protected int getContentX()
    {
        int spare = Math.max(0, this.area.w - this.getCellWidth() * this.items.size());

        return this.area.x + (int) (spare * this.align);
    }

    protected int cellX(int index)
    {
        if (this.stretch)
        {
            return this.area.x + this.area.w * index / Math.max(1, this.items.size());
        }

        return this.getContentX() + index * this.getCellWidth();
    }

    protected int indexAt(int mouseX)
    {
        if (this.stretch)
        {
            if (this.items.isEmpty() || mouseX < this.area.x || mouseX >= this.area.ex())
            {
                return -1;
            }

            return Math.min(this.items.size() - 1, (mouseX - this.area.x) * this.items.size() / Math.max(1, this.area.w));
        }

        int offset = mouseX - this.getContentX();

        if (offset < 0)
        {
            return -1;
        }

        int index = offset / this.getCellWidth();

        return index < this.items.size() ? index : -1;
    }

    @Override
    public void collectGamepadTargets(Sink sink)
    {
        for (int i = 0; i < this.items.size(); i++)
        {
            sink.accept(i, this.cellX(i), this.area.y, this.cellX(i + 1) - this.cellX(i), this.area.h, null);
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.isEnabled() && context.mouseButton == 0 && this.area.isInside(context))
        {
            int index = this.indexAt(context.mouseX);

            if (index >= 0)
            {
                if (this.pick(index))
                {
                    UIUtils.playClick();

                    if (this.callback != null)
                    {
                        this.callback.accept(this.get());
                    }
                }

                return true;
            }
        }

        return false;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        this.tooltip = null;

        int count = this.items.size();

        if (count == 0)
        {
            this.renderLockedArea(context);

            return;
        }

        int x = this.cellX(0);
        int hovered = this.hover ? this.indexAt(context.mouseX) : -1;

        Area.SHARED.set(x, this.area.y, this.cellX(count) - x, this.area.h);
        Area.SHARED.render(context.batcher, 0xFF141418);
        context.batcher.outline(Area.SHARED.x, Area.SHARED.y, Area.SHARED.ex(), Area.SHARED.ey(), 0xFF282830);

        int primary = BBSSettings.primaryColor.get();
        int secondary = BBSSettings.secondaryColor.get();

        for (int i = 0; i < count; i++)
        {
            int x1 = this.cellX(i);
            int x2 = this.cellX(i + 1);
            boolean active = this.isActive(i);
            boolean cellHover = i == hovered;
            Item item = this.items.get(i);
            item.active.setForward(active);
            item.hover.setForward(cellHover && this.isEnabled());
            float selection = item.active.update();
            float highlight = item.hover.update();

            if (selection > 0F)
            {
                context.batcher.box(x1, this.area.y, x2, this.area.ey(), Colors.setA(primary, Colors.getA(Colors.A25) * selection));
                context.batcher.gradientHBox(x1, this.area.ey() - 2, x2, this.area.ey(), Colors.setA(primary, selection), Colors.setA(secondary, selection));
            }
            if (highlight > 0F && selection < 1F)
            {
                context.batcher.box(x1, this.area.y, x2, this.area.ey(), Colors.setA(Colors.WHITE, Colors.getA(Colors.A12) * highlight * (1F - selection)));
            }

            int color = Colors.interpolate(Colors.interpolate(INACTIVE, Colors.LIGHTEST_GRAY, highlight), Colors.WHITE, selection);

            context.batcher.icon(this.items.get(i).icon, color, (x1 + x2) / 2, this.area.my(), 0.5F, 0.5F);
        }

        if (hovered >= 0)
        {
            this.tooltip = this.items.get(hovered).tooltip;
        }

        this.renderLockedArea(context);
    }

    protected static class Item
    {
        public final Icon icon;
        public final ITooltip tooltip;
        private final UIAnimation hover = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);
        private final UIAnimation active = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC);

        public Item(Icon icon, IKey tooltip)
        {
            this.icon = icon;
            this.tooltip = tooltip == null ? null : new LabelTooltip(tooltip, Direction.TOP);
        }
    }
}
