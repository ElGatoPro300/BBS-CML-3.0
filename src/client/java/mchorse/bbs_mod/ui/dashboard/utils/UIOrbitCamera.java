package mchorse.bbs_mod.ui.dashboard.utils;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.OrbitCamera;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.views.UIFreeCameraPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.windows.DetachedWindow;
import mchorse.bbs_mod.ui.windows.DetachedWindowManager;

import java.util.function.Supplier;

public class UIOrbitCamera implements IUIElement
{
    public OrbitCamera orbit = new OrbitCamera();
    private boolean control;
    private boolean enabled = true;
    private Supplier<Area> viewport;

    public void setViewport(Supplier<Area> viewport)
    {
        this.viewport = viewport;
    }

    private boolean isInsideViewport(UIContext context)
    {
        Area area = this.viewport == null ? null : this.viewport.get();

        return area == null || area.isInside(context);
    }

    public boolean canControl()
    {
        return this.control;
    }

    public boolean getControl()
    {
        return this.control;
    }

    public void setControl(boolean control)
    {
        this.control = control;
    }

    public void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
    }

    @Override
    public IUIElement mouseClicked(UIContext context)
    {
        if (!this.isInsideViewport(context))
        {
            return null;
        }

        int i = this.orbit.canStart(context);

        if (i >= 0)
        {
            this.orbit.start(i, context.mouseX, context.mouseY);

            return this;
        }

        return null;
    }

    @Override
    public IUIElement mouseScrolled(UIContext context)
    {
        if (!this.control || !this.isInsideViewport(context))
        {
            return null;
        }

        return this.orbit.scroll((int) context.mouseWheel) ? this : null;
    }

    @Override
    public IUIElement mouseReleased(UIContext context)
    {
        this.orbit.release();

        return null;
    }

    @Override
    public void render(UIContext context)
    {
        DetachedWindowManager manager = BBSModClient.getWindows();
        DetachedWindow window = manager.getFlightWindow(this);

        if (window != null)
        {
            try (DetachedWindowManager.Scope scope = manager.scope(window, false))
            {
                this.renderOrbit(window.getMenu().context);
            }

            return;
        }

        if (context.menu instanceof UIDashboard dashboard && dashboard.orbitUI == this && UIFreeCameraPanel.getNavigationOwner(context) != null)
        {
            dashboard.orbit.reset();
            dashboard.orbit.cache(context.mouseX, context.mouseY);

            return;
        }

        this.renderOrbit(context);
    }

    private void renderOrbit(UIContext context)
    {
        if (!this.control)
        {
            this.orbit.cache(context.mouseX, context.mouseY);

            return;
        }

        this.orbit.drag(context.mouseX, context.mouseY);
        this.orbit.update(context);
    }

    /* Unimplemented GUI element methods */

    @Override
    public void resize()
    {}

    @Override
    public boolean isEnabled()
    {
        return this.enabled;
    }

    @Override
    public boolean isVisible()
    {
        return true;
    }

    @Override
    public IUIElement keyPressed(UIContext context)
    {
        return null;
    }

    @Override
    public IUIElement textInput(UIContext context)
    {
        return null;
    }

    @Override
    public boolean canBeRendered(Area area)
    {
        return true;
    }
}
