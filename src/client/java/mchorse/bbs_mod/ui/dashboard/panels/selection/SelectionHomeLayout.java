package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;

/** Centers the home card and keeps its controls reachable in smaller windows. */
public final class SelectionHomeLayout extends UIScrollView
{
    private static final int GAP = 16;
    private final UIElement projects;

    public SelectionHomeLayout(UIElement projects)
    {
        this.projects = projects;
        this.add(projects);
    }

    @Override
    protected void afterResizeApplied()
    {
        int projectWidth = Math.min(SelectionLayout.CARD_W, Math.max(220, this.area.w - GAP * 2));
        int projectHeight = Math.max(280, this.area.h - GAP * 2);
        int x = Math.max(GAP, (this.area.w - projectWidth) / 2);

        this.projects.relative(this).xy(x, GAP).w(projectWidth).h(projectHeight).anchor(0F);
    }

    @Override
    public void resize()
    {
        super.resize();
        this.scroll.scrollSize = this.projects.area.ey() - this.area.y + GAP;
        this.scroll.clamp();
    }
}
