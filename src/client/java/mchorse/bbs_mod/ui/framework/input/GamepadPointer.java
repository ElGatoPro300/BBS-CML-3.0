package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.ui.windows.DetachedWindow;

import net.minecraft.client.MinecraftClient;

/**
 * The cursor a gamepad or a finger moves. There is one, and it belongs to the menu whose window has the focus.
 *
 * <p>It also answers in window coordinates, so the code that reads or warps the system cursor
 * (dragging a trackpad past the edge of the window, picking in the world) works with it.</p>
 */
public final class GamepadPointer
{
    private UIBaseMenu menu;
    private DetachedWindow window;
    private float x;
    private float y;

    public boolean isActive()
    {
        return this.menu != null;
    }

    public boolean isActive(UIBaseMenu menu)
    {
        return this.menu != null && this.menu == menu;
    }

    /** @param window the detached window being asked about, or {@code null} for the main one */
    public boolean isInWindow(DetachedWindow window)
    {
        return this.menu != null && this.window == window;
    }

    /** Shows the pointer where the mouse is, or in the middle when the mouse is out of the window. */
    public void activate(UIBaseMenu menu, DetachedWindow window, int mouseX, int mouseY)
    {
        if (this.isActive(menu))
        {
            return;
        }

        boolean inside = mouseX >= 0 && mouseX < menu.width && mouseY >= 0 && mouseY < menu.height;

        this.menu = menu;
        this.window = window;
        this.set(inside ? mouseX : menu.width / 2F, inside ? mouseY : menu.height / 2F);
    }

    public void clear()
    {
        this.menu = null;
        this.window = null;
    }

    public void clear(UIBaseMenu menu)
    {
        if (this.isActive(menu))
        {
            this.clear();
        }
    }

    public int getX()
    {
        return (int) this.x;
    }

    public int getY()
    {
        return (int) this.y;
    }

    public void move(float dx, float dy)
    {
        this.set(this.x + dx, this.y + dy);
    }

    public void set(float x, float y)
    {
        this.x = GamepadInputMath.clampCoord(x, this.menu.width);
        this.y = GamepadInputMath.clampCoord(y, this.menu.height);
    }

    public double getWindowX()
    {
        return this.x * this.getWindowWidth() / Math.max(1, this.menu.width);
    }

    public double getWindowY()
    {
        return this.y * this.getWindowHeight() / Math.max(1, this.menu.height);
    }

    public void setWindowPosition(double x, double y)
    {
        this.set((float) (x * this.menu.width / Math.max(1, this.getWindowWidth())), (float) (y * this.menu.height / Math.max(1, this.getWindowHeight())));
    }

    private int getWindowWidth()
    {
        return this.window == null ? MinecraftClient.getInstance().getWindow().getWidth() : this.window.getNativeWidth();
    }

    private int getWindowHeight()
    {
        return this.window == null ? MinecraftClient.getInstance().getWindow().getHeight() : this.window.getNativeHeight();
    }
}
