package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmPreview;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * Hosts the real panel rather than copying its editor state.
 */
public final class DetachedPanelMenu extends UIBaseMenu
{
    private final DetachedWindow window;
    private final UIElement panel;
    private final UIFilmPanel film;
    private final String panelId;

    DetachedPanelMenu(DetachedWindow window, UIElement panel, UIFilmPanel film, String panelId)
    {
        this.window = window;
        this.panel = panel;
        this.film = film;
        this.panelId = panelId;
        this.panel.removeFromParent();
        this.panel.resetFlex();
        this.panel.relative(this.main).full(this.main);
        this.main.add(this.panel);
    }

    public DetachedWindow getWindow()
    {
        return this.window;
    }

    public UIFilmPanel getFilm()
    {
        return this.film;
    }

    public boolean isPreview()
    {
        return this.panel instanceof UIFilmPreview;
    }

    public UIElement getPanel()
    {
        return this.panel;
    }

    @Override
    protected void closeMenu()
    {
        this.window.requestClose();
    }

    @Override
    public boolean handleKey(int key, int scanCode, int action, int mods)
    {
        this.context.setKeyEvent(key, scanCode, action);

        boolean consumed = this.getRoot().keyPressed(this.context) != null;

        if (!consumed && !this.context.isFocused() && this.film != null)
        {
            consumed = this.film.keyPressed(this.context) != null;

            if (!consumed)
            {
                consumed = this.film.dashboard.orbitKeysUI.keyPressed(this.context) != null;
            }
        }

        if (!consumed && key == NativeWindowSurface.KEY_ESCAPE && action == NativeWindowSurface.PRESS)
        {
            this.closeMenu();
            consumed = true;
        }

        return consumed;
    }

    @Override
    public boolean mouseClicked(int x, int y, int button)
    {
        this.film.onDockPanelActivated(this.panelId);

        boolean consumed = super.mouseClicked(x, y, button);

        if (this.isPreview() && !this.context.isFocused() && !this.context.hasContextMenu())
        {
            if (!consumed)
            {
                consumed = this.film.getController().picking.mouseClicked(this.context);
            }

            if (!consumed && this.film.preview.getViewport().isInside(x, y))
            {
                if (this.film.isFlying())
                {
                    consumed = this.film.dashboard.orbitUI.mouseClicked(this.context) != null;
                }
                else
                {
                    this.film.getController().orbit.start(this.context);
                }
            }
        }

        return consumed;
    }

    @Override
    public boolean mouseReleased(int x, int y, int button)
    {
        boolean consumed = super.mouseReleased(x, y, button);

        if (this.isPreview())
        {
            this.film.getController().picking.mouseReleased(this.context);
            this.film.getController().orbit.stop();
            this.film.dashboard.orbit.release();
        }

        return consumed;
    }

    @Override
    public boolean mouseScrolled(int x, int y, double horizontal, double vertical)
    {
        boolean consumed = super.mouseScrolled(x, y, horizontal, vertical);

        if (!consumed && this.isPreview() && this.film.isFlying() && this.film.preview.getViewport().isInside(x, y))
        {
            consumed = this.film.dashboard.orbitUI.mouseScrolled(this.context) != null;
        }

        return consumed;
    }

    public void prepareFrame()
    {
        this.panel.setVisible(true);

        if (this.isPreview() && !this.film.isFlying())
        {
            this.film.getController().orbit.handleOrbiting(this.context);
        }
    }
}
