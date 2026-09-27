package mchorse.bbs_mod.ui.framework.elements.input.drag;

import mchorse.bbs_mod.graphics.window.Window;

/**
 * The virtual cursor used for precision dragging when Shift is held.
 */
public class FineCursor
{
    private float offsetX;
    private float offsetY;

    private int lastX;
    private int lastY;

    private boolean hasLast;

    public void update(int mouseX, int mouseY)
    {
        if (!this.hasLast)
        {
            this.reset(mouseX, mouseY);

            return;
        }

        if (Window.isShiftPressed())
        {
            float keep = 1F - DragStrategy.FINE_DRAG_FACTOR;

            this.offsetX += (mouseX - this.lastX) * keep;
            this.offsetY += (mouseY - this.lastY) * keep;
        }

        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    public void reset(int mouseX, int mouseY)
    {
        this.offsetX = 0F;
        this.offsetY = 0F;
        this.lastX = mouseX;
        this.lastY = mouseY;
        this.hasLast = true;
    }

    public void forget()
    {
        this.hasLast = false;
    }

    public int x(int mouseX)
    {
        return Math.round(mouseX - this.offsetX);
    }

    public int y(int mouseY)
    {
        return Math.round(mouseY - this.offsetY);
    }
}
