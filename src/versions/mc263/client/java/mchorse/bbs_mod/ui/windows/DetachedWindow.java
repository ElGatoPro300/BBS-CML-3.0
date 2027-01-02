package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.window.NativeWindowFactory;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.graphics.window.WindowUiRenderer;
import mchorse.bbs_mod.settings.values.ui.DetachedWindowPlacement;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.window.WindowViewport;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.GLCapabilities;

/**
 * One native window. UI is rendered on Minecraft's context and presented on this shared context.
 */
public final class DetachedWindow
{
    private final DetachedWindowManager manager;
    private final NativeWindowSurface surface;
    private final DetachedWindowInput input;
    private final DetachedWindowRenderer renderer;
    private final double guiScale;
    private DetachedPanelMenu menu;
    private WindowViewport viewport;
    private DetachedWindowPlacement.Bounds normalBounds;
    private boolean destroyed;
    private boolean closeRequested;

    /** @param placement where to put it, or {@code null} to leave it to the system */
    DetachedWindow(DetachedWindowManager manager, String title, DetachedWindowPlacement placement)
    {
        this.manager = manager;
        this.guiScale = Math.max(1D, Minecraft.getInstance().getWindow().getGuiScale());
        this.surface = NativeWindowFactory.create(title);

        if (placement != null)
        {
            DetachedWindowPlacement fitted = placement.fit(this.surface.monitors());

            this.surface.place(fitted);
            this.normalBounds = fitted.bounds();
        }
        else
        {
            this.normalBounds = this.surface.bounds();
        }

        this.input = new DetachedWindowInput(this);
        this.renderer = new DetachedWindowRenderer(this);
        this.refreshViewport();
    }

    void installPanel(UIElement panel, UIFilmPanel film, String panelId)
    {
        this.menu = new DetachedPanelMenu(this, panel, film, panelId);
        WindowUiRenderer.initialize(this.menu);
        this.menu.resize(this.viewport.width(), this.viewport.height());
    }

    public long getHandle()
    {
        return this.surface.handle();
    }

    public GLCapabilities getCapabilities()
    {
        return this.surface.capabilities();
    }

    public DetachedPanelMenu getMenu()
    {
        return this.menu;
    }

    public WindowViewport getViewport()
    {
        return this.viewport;
    }

    public int getNativeWidth()
    {
        return this.surface.width();
    }

    public int getNativeHeight()
    {
        return this.surface.height();
    }

    public double getCursorX()
    {
        return this.surface.cursorX();
    }

    public double getCursorY()
    {
        return this.surface.cursorY();
    }

    /** Tells the system where the text is typed, in the coordinates of the menu. */
    public void setTextInputArea(int x1, int y1, int x2, int y2)
    {
        double scaleX = this.surface.width() / (double) this.viewport.width();
        double scaleY = this.surface.height() / (double) this.viewport.height();
        int x = (int) Math.round(x1 * scaleX);
        int y = (int) Math.round(y1 * scaleY);

        this.surface.setTextInputArea(x, y, Math.max(1, (int) Math.round(x2 * scaleX) - x), Math.max(1, (int) Math.round(y2 * scaleY) - y));
    }

    public DetachedWindowRenderer getRenderer()
    {
        return this.renderer;
    }

    public boolean isFocused()
    {
        return !this.destroyed && this.surface.focused();
    }

    public boolean shouldClose()
    {
        return this.destroyed || this.closeRequested || this.surface.shouldClose();
    }

    public void requestClose()
    {
        this.closeRequested = true;
    }

    void show(boolean focus)
    {
        this.surface.show(focus);
    }

    /** Where the window is now, to open it there again. */
    DetachedWindowPlacement getPlacement()
    {
        this.trackBounds();

        boolean maximized = this.surface.maximized();
        DetachedWindowPlacement placement = new DetachedWindowPlacement(this.normalBounds, maximized, true);

        return maximized ? placement.follow(this.surface.bounds(), this.surface.monitors()) : placement;
    }

    /** SDL doesn't give the normal bounds of a maximized or minimized window, so the last ones are kept. */
    private void trackBounds()
    {
        if (!this.surface.maximized() && !this.surface.minimized())
        {
            this.normalBounds = this.surface.bounds();
        }
    }

    public void refreshViewport()
    {
        WindowViewport next = WindowViewport.of(this.surface.pixelWidth(), this.surface.pixelHeight(), this.guiScale);

        if (!next.equals(this.viewport))
        {
            this.viewport = next;

            if (this.menu != null)
            {
                this.menu.resize(next.width(), next.height());
            }
        }
    }

    public void render()
    {
        try (DetachedWindowManager.Scope scope = this.manager.scope(this, false))
        {
            this.trackBounds();
            this.refreshViewport();
            this.input.pump();
        }

        if (this.shouldClose() || this.surface.minimized())
        {
            return;
        }

        try (DetachedWindowManager.Scope scope = this.manager.scope(this, true))
        {
            this.renderer.render();
        }
    }

    public boolean isMouseButtonPressed(int button)
    {
        return !this.destroyed && this.input.isMouseButtonPressed(button);
    }

    public boolean isKeyPressed(int key)
    {
        return !this.destroyed && this.input.isKeyPressed(key);
    }

    void releaseInput()
    {
        this.input.release();
    }

    void destroy()
    {
        if (this.destroyed)
        {
            return;
        }

        this.destroyed = true;

        try
        {
            this.renderer.close();
        }
        finally
        {
            this.surface.close();
        }
    }

    public NativeWindowSurface getSurface()
    {
        return this.surface;
    }
}
