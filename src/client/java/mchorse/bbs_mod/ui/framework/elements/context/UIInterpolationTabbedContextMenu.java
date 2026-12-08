package mchorse.bbs_mod.ui.framework.elements.context;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.InterpolationCategory;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * Categorized tabbed context menu for selecting an {@link IInterp} without a tall
 * flat scroll wall. Mirrors {@code UILanguageContextMenu} with curve icons per entry.
 */
public class UIInterpolationTabbedContextMenu extends UITabbedContextMenu
{
    private static final int MIN_TAB_WIDTH = 28;
    private static final int SHADOW = 10;

    private final Area anchor;

    public UIInterpolationTabbedContextMenu(Area anchor, List<IInterp> interpolations, IInterp selected, IntConsumer onPick)
    {
        super();

        this.anchor = anchor;

        Map<InterpolationCategory, Tab> tabByCategory = new EnumMap<>(InterpolationCategory.class);

        tabByCategory.put(InterpolationCategory.BASIC, this.tab(UIKeys.INTERPOLATIONS_TABS_BASIC, Icons.INTERP_LINEAR));
        tabByCategory.put(InterpolationCategory.EASE_IN, this.tab(UIKeys.INTERPOLATIONS_TABS_EASE_IN, Icons.INTERP_QUAD_IN));
        tabByCategory.put(InterpolationCategory.EASE_OUT, this.tab(UIKeys.INTERPOLATIONS_TABS_EASE_OUT, Icons.INTERP_QUAD_OUT));
        tabByCategory.put(InterpolationCategory.EASE_INOUT, this.tab(UIKeys.INTERPOLATIONS_TABS_EASE_INOUT, Icons.INTERP_QUAD_INOUT));
        tabByCategory.put(InterpolationCategory.CURVES, this.tab(UIKeys.INTERPOLATIONS_TABS_CURVES, Icons.INTERP_BEZIER));

        Tab initialTab = null;

        for (int i = 0; i < interpolations.size(); i++)
        {
            IInterp interp = interpolations.get(i);
            int index = i;
            boolean active = interp == selected;
            InterpolationCategory category = InterpolationCategory.classify(interp);
            Tab targetTab = tabByCategory.get(category);
            Icon icon = UIInterpolationContextMenu.INTERP_ICON_MAP.getOrDefault(interp, Icons.CURVES);

            if (active)
            {
                targetTab.action(icon, UIKeys.C_INTERPOLATION.get(interp.getKey()), BBSSettings.primaryColor(0), () -> onPick.accept(index));
                initialTab = targetTab;
            }
            else
            {
                targetTab.action(icon, UIKeys.C_INTERPOLATION.get(interp.getKey()), () -> onPick.accept(index));
            }
        }

        this.setupTabs();

        if (initialTab != null)
        {
            this.setTab(initialTab);
        }
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        context.batcher.dropShadow(this.area.x, this.area.y + SHADOW, this.area.ex(), this.area.ey(), SHADOW, Colors.A50, 0);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }
    }

    @Override
    protected int calculateWidth(UIContext context)
    {
        int w = Math.max(super.calculateWidth(context), this.tabs.size() * MIN_TAB_WIDTH);

        if (this.anchor != null)
        {
            w = Math.max(w, this.anchor.w);
        }

        return w;
    }

    @Override
    public void setMouse(UIContext context)
    {
        int w = this.calculateWidth(context);
        int h = this.calculateHeight();
        int x = this.anchor != null ? context.globalX(this.anchor.x) : context.mouseX();
        int y = this.anchor != null ? context.globalY(this.anchor.ey()) : context.mouseY();

        this.set(x, y, w, h).maxH(context.menu.height - 10).bounds(context.menu.overlay, 5);
        this.resize();
    }

    @Override
    public boolean subMouseScrolled(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            this.removeFromParent();
        }

        return super.subMouseScrolled(context);
    }
}
