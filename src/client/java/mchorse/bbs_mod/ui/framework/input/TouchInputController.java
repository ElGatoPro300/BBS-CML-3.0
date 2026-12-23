package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.input.TouchGestureTracker;
import mchorse.bbs_mod.ui.textures.UITextureGrid;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Client adapter that turns single-finger touch interactions into right-clicks
 * (long-press) and smooth scroll gestures on scrollable surfaces, working in both
 * the main window and detached pop-out windows.
 */
public final class TouchInputController
{
    private final TouchGestureTracker tracker = new TouchGestureTracker();
    private boolean syntheticEvent;
    private IUIElement pressed;
    private boolean scrolling;

    public void onMouseClicked(int x, int y, int button, IUIElement hit)
    {
        if (!BBSSettings.touchMode.get() || this.syntheticEvent)
        {
            return;
        }

        if (button == 0)
        {
            boolean canScrollDrag = hit == null
                || hit instanceof UIScrollView
                || hit instanceof UIList<?>
                || hit instanceof UITextureGrid;

            this.pressed = hit;
            this.scrolling = false;
            this.tracker.press(x, y, System.currentTimeMillis(), canScrollDrag);
        }
        else
        {
            this.tracker.reset();
        }
    }

    /**
     * @return {@code true} if the release was already consumed by a completed long-press.
     */
    public boolean onMouseReleased(int button)
    {
        if (this.syntheticEvent)
        {
            return false;
        }

        if (button == 0)
        {
            return this.tracker.release();
        }

        return false;
    }

    public void updateAndRender(UIBaseMenu menu, int mouseX, int mouseY)
    {
        if (!BBSSettings.touchMode.get())
        {
            this.tracker.reset();

            return;
        }

        long now = System.currentTimeMillis();

        if (this.tracker.update(mouseX, mouseY, now))
        {
            int sx = this.tracker.getStartX();
            int sy = this.tracker.getStartY();

            this.syntheticEvent = true;

            try
            {
                menu.mouseReleased(sx, sy, 0);
                menu.mouseClicked(sx, sy, 1);
                menu.mouseReleased(sx, sy, 1);
            }
            finally
            {
                this.syntheticEvent = false;
            }
        }
        else if (this.tracker.getState() == TouchGestureTracker.State.SCROLLING)
        {
            if (!this.scrolling)
            {
                this.scrolling = true;
                this.cancelDrag();
            }

            int dx = this.tracker.consumeScrollX();
            int dy = this.tracker.consumeScrollY();

            if (dx != 0 || dy != 0)
            {
                /* Where the finger started, so the surface keeps following it out of its bounds */
                menu.mouseDragScrolled(this.tracker.getStartX(), this.tracker.getStartY(), dx, dy);
            }
        }

        float progress = this.tracker.getLongPressProgress(now);

        if (progress > 0F)
        {
            this.renderIndicator(menu, this.tracker.getStartX(), this.tracker.getStartY(), progress);
        }
    }

    /** The press already reached the surface, which may have picked up an element or started a marquee. */
    private void cancelDrag()
    {
        if (this.pressed instanceof UIList<?> list)
        {
            list.cancelDrag();
        }
        else if (this.pressed instanceof UITextureGrid grid)
        {
            grid.cancelDrag();
        }
    }

    private void renderIndicator(UIBaseMenu menu, int cx, int cy, float progress)
    {
        int w = 22;
        int h = 4;
        int x = cx - w / 2;
        int y = cy - 16;
        int fillW = Math.max(1, Math.round(w * progress));

        menu.context.batcher.box(x, y, x + w, y + h, BBSSettings.surfaceDark());
        menu.context.batcher.box(x, y, x + fillW, y + h, BBSSettings.primaryColor(Colors.A100));
        menu.context.batcher.outline(x, y, x + w, y + h, BBSSettings.surfaceOutline());
    }
}
