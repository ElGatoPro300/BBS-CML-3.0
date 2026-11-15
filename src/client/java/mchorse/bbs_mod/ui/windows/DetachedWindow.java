package mchorse.bbs_mod.ui.windows;

import mchorse.bbs_mod.graphics.window.NativeWindowFactory;
import mchorse.bbs_mod.graphics.window.NativeWindowSurface;
import mchorse.bbs_mod.graphics.window.WindowUiRenderer;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.window.WindowViewport;

import net.minecraft.client.MinecraftClient;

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
    private boolean destroyed;
    private boolean closeRequested;

    DetachedWindow(DetachedWindowManager manager, String title)
    {
        this.manager = manager;
        this.guiScale = Math.max(1D, MinecraftClient.getInstance().getWindow().getScaleFactor());
        this.surface = NativeWindowFactory.create(title);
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

    void show()
    {
        this.surface.show();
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
