package mchorse.bbs_mod.ui.dashboard.panels;

import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.utils.colors.Colors;

public abstract class UISidebarDashboardPanel extends UIDashboardPanel
{
    public UIElement iconBar;
    public UIElement editor;

    protected boolean update;

    public UISidebarDashboardPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.iconBar = new UIScrollView();
        this.iconBar.relative(this).x(1F, -20).w(20).h(1F).column(0).scroll().vertical().stretch().height(20);

        this.editor = new UIElement();
        this.editor.relative(this).w(1F, this.hasSidebar() ? -20 : 0).h(1F);
        this.iconBar.setVisible(this.hasSidebar());

        this.add(new UIRenderable(this::renderBackground), this.iconBar, this.editor);
    }

    protected boolean hasSidebar()
    {
        return true;
    }

    @Override
    public void open()
    {
        super.open();

        this.update = true;
    }

    @Override
    public void appear()
    {
        super.appear();

        if (this.update)
        {
            this.update = false;

            this.requestNames();
        }
    }

    public abstract void requestNames();

    protected void renderBackground(UIContext context)
    {
        if (this.iconBar.isVisible())
        {
            this.iconBar.area.render(context.batcher, Colors.A50);
            context.batcher.gradientHBox(this.iconBar.area.x - 6, this.iconBar.area.y, this.iconBar.area.x, this.iconBar.area.ey(), 0, 0x29000000);
        }
    }
}
