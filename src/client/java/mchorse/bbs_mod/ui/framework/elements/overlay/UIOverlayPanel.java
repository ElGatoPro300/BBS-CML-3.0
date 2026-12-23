package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UIOverlayCloseEvent;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.Consumer;

public class UIOverlayPanel extends UIElement
{
    public UILabel title;
    public UIElement icons;
    public UIIcon close;
    public UIElement content;


    private boolean moving;
    private int lastX;
    private int lastY;

    /* Shared edge and corner resizing for every overlay window. */
    private static final int RESIZE_BORDER = 4;
    private static final int EDGE_LEFT = 1;
    private static final int EDGE_RIGHT = 2;
    private static final int EDGE_TOP = 4;
    private static final int EDGE_BOTTOM = 8;

    private boolean resizable;
    private int minWidth = 200;
    private int minHeight = 120;
    private int resizing;

    /* Measure resizing from the original rectangle so rounding cannot accumulate. */
    private int startW;
    private int startH;
    private int startX;
    private int startY;

    private int initialOffsetX;
    private int initialOffsetY;

    private final UIAnimation closing = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC, 1F);
    private boolean closeQueued;

    public UIOverlayPanel(IKey title)
    {
        super();

        this.resizable(this.minWidth, this.minHeight);

        this.title = UI.label(title);
        this.close = new UIIcon(Icons.CLOSE, (b) -> this.close());
        this.content = new UIElement();
        this.icons = new UIElement();

        this.title.labelAnchor(0, 0.5F).relative(this).xy(6, 0).w(0.6F).h(20);
        this.icons.relative(this).x(1F, -20).y(0).w(20).h(1F).column(0).stretch();
        this.content.relative(this).xy(0, 20).w(1F, -20).h(1F, -20);

        this.icons.add(this.close);

        this.add(this.title, this.icons, this.content);
        this.add(new UIRenderable(this::renderResizeHandle));

        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
    }

    /**
     * Customize the minimum size for edge and corner dragging. Relative sizes are
     * converted to pixels only when the user starts resizing.
     */
    public UIOverlayPanel resizable(int minWidth, int minHeight)
    {
        this.resizable = true;
        this.minWidth = minWidth;
        this.minHeight = minHeight;
        this.flex.w.min = minWidth;
        this.flex.h.min = minHeight;

        return this;
    }

    public boolean isResizable()
    {
        return this.resizable;
    }

    public String getLayoutId()
    {
        return this.getClass().getName();
    }

    /** The space kept free below the window, for what sticks out of it. */
    protected int getBottomMargin()
    {
        return 0;
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        if (this.getParent() instanceof UIOverlay overlay)
        {
            if (this.resizable)
            {
                this.area.w = Math.max(this.minWidth, this.area.w);
                this.area.h = Math.max(this.minHeight, this.area.h);
            }

            int bottom = overlay.area.ey() - this.getBottomMargin();

            this.area.w = Math.min(this.area.w, overlay.area.w);
            this.area.h = Math.min(this.area.h, bottom - overlay.area.y);
            this.area.x = Math.max(overlay.area.x, Math.min(this.area.x, overlay.area.ex() - this.area.w));
            this.area.y = Math.max(overlay.area.y, Math.min(this.area.y, bottom - this.area.h));
        }
    }

    /**
     * Reused panels must regain visibility and input after their previous close.
     */
    public void resetAnimation()
    {
        this.closing.set(1F);
        this.setEnabled(true);
        this.closeQueued = false;
    }

    /** Called once a resize drag finishes, for panels that want to remember their size. */
    protected void onResized()
    {}

    private int getEdges(UIContext context)
    {
        if (!this.resizable
            || context.mouseX < this.area.x - RESIZE_BORDER || context.mouseX > this.area.ex() + RESIZE_BORDER
            || context.mouseY < this.area.y - RESIZE_BORDER || context.mouseY > this.area.ey() + RESIZE_BORDER)
        {
            return 0;
        }

        int edges = 0;

        if (context.mouseX <= this.area.x + RESIZE_BORDER) edges |= EDGE_LEFT;
        if (context.mouseX >= this.area.ex() - RESIZE_BORDER) edges |= EDGE_RIGHT;
        if (context.mouseY <= this.area.y + RESIZE_BORDER) edges |= EDGE_TOP;
        if (context.mouseY >= this.area.ey() - RESIZE_BORDER) edges |= EDGE_BOTTOM;

        return edges;
    }

    /** Which arrow belongs to the edge or corner being pointed at. */
    private static Cursors.Cursor cursorFor(int edges)
    {
        boolean horizontal = (edges & (EDGE_LEFT | EDGE_RIGHT)) != 0;
        boolean vertical = (edges & (EDGE_TOP | EDGE_BOTTOM)) != 0;

        if (horizontal && vertical)
        {
            boolean nwse = (edges & EDGE_LEFT) != 0 == ((edges & EDGE_TOP) != 0);

            return nwse ? Cursors.Cursor.RESIZE_NWSE : Cursors.Cursor.RESIZE_NESW;
        }

        return horizontal ? Cursors.Cursor.RESIZE_EW : Cursors.Cursor.RESIZE_NS;
    }

    /** Resize the dragged edges in viewport coordinates, preserving the opposite edges. */
    private void applyResize(int dx, int dy)
    {
        boolean left = (this.resizing & EDGE_LEFT) != 0;
        boolean top = (this.resizing & EDGE_TOP) != 0;

        if (left || (this.resizing & EDGE_RIGHT) != 0)
        {
            int available = left ? this.startX + this.startW - this.getParent().area.x
                : this.getParent().area.ex() - this.startX;
            int w = Math.min(available, Math.max(this.minWidth, this.startW + (left ? -dx : dx)));
            int x = left ? this.startX + this.startW - w : this.startX;

            this.w(w);
            this.flex.x.offset += x - this.flex.getX();
        }

        if (top || (this.resizing & EDGE_BOTTOM) != 0)
        {
            int available = top ? this.startY + this.startH - this.getParent().area.y
                : this.getParent().area.ey() - this.startY;
            int h = Math.min(available, Math.max(this.minHeight, this.startH + (top ? -dy : dy)));
            int y = top ? this.startY + this.startH - h : this.startY;

            this.h(h);
            this.flex.y.offset += y - this.flex.getY();
        }

        this.getParent().resize();
    }

    public void setInitialOffset(int x, int y)
    {
        this.initialOffsetX = x;
        this.initialOffsetY = y;
    }

    public void onClose(Consumer<UIOverlayCloseEvent> callback)
    {
        this.events.register(UIOverlayCloseEvent.class, callback);
    }

    public void close()
    {
        if (this.closing.isForward() && this.getParent() instanceof UIOverlay)
        {
            this.finishWindowInteraction();
            this.closing.backward();
            this.setEnabled(false);
        }
    }

    float getCloseVisibility()
    {
        return this.closing.getValue();
    }

    public void confirm()
    {}

    @Override
    protected IUIElement childrenMouseClicked(UIContext context)
    {
        /* Edge drags take priority over controls that touch the window border. */
        if (context.mouseButton == 0 && this.getEdges(context) != 0)
        {
            return null;
        }

        return super.childrenMouseClicked(context);
    }

    @Override
    protected IUIElement childrenMouseReleased(UIContext context)
    {
        this.finishWindowInteraction();

        return super.childrenMouseReleased(context);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        int edges = this.getEdges(context);

        if (edges != 0 && context.mouseButton == 0)
        {
            this.resizing = edges;
            this.lastX = context.mouseX;
            this.lastY = context.mouseY;
            this.startW = this.area.w;
            this.startH = this.area.h;
            this.startX = this.area.x;
            this.startY = this.area.y;

            return true;
        }

        if (context.mouseButton == 0 && this.title.area.isInside(context) && !this.icons.area.isInside(context))
        {
            if (Window.isCtrlPressed())
            {
                this.flex.x.offset = this.initialOffsetX;
                this.flex.y.offset = this.initialOffsetY;

                this.getParent().resize();
                OverlayWindowState.remember(this);

                return true;
            }

            this.moving = true;
            this.lastX = context.mouseX;
            this.lastY = context.mouseY;

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public boolean subMouseReleased(UIContext context)
    {
        this.finishWindowInteraction();
        super.subMouseReleased(context);

        return false;
    }

    void finishWindowInteraction()
    {
        boolean changed = this.resizing != 0 || this.moving;

        if (this.resizing != 0)
        {
            this.resizing = 0;

            this.onResized();
        }

        this.moving = false;

        if (changed)
        {
            OverlayWindowState.remember(this);
        }
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (!context.isFocused())
        {
            if (context.isPressed(Keys.CLOSE))
            {
                this.close();

                return true;
            }
            else if (context.isPressed(Keys.CONFIRM))
            {
                this.confirm();

                return true;
            }
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.resizing != 0)
        {
            this.applyResize(context.mouseX - this.lastX, context.mouseY - this.lastY);
        }

        int edges = this.resizing != 0 ? this.resizing : this.getEdges(context);

        if (edges != 0)
        {
            context.setCursor(cursorFor(edges));
        }
        else if (this.moving && (context.mouseX != this.lastX || context.mouseY != this.lastY))
        {
            int dx = context.mouseX - this.lastX;
            int dy = context.mouseY - this.lastY;
            this.flex.x.offset += dx;
            this.flex.y.offset += dy;

            this.getParent().resize();

            this.flex.x.offset += this.area.x - this.flex.getX();
            this.flex.y.offset += this.area.y - this.flex.getY();

            this.lastX = context.mouseX;
            this.lastY = context.mouseY;
        }

        float visibility = this.closing.isForward() ? 1F : this.closing.update();

        if (!this.closeQueued && this.closing.isClosed())
        {
            this.closeQueued = true;

            if (this.getParent() instanceof UIOverlay overlay)
            {
                context.defer(overlay::closeItself);
            }
        }

        float opacity = context.batcher.getOpacity();
        context.batcher.setOpacity(opacity * visibility);
        try
        {
            this.renderBackground(context);
            super.render(context);
        }
        finally
        {
            context.batcher.setOpacity(opacity);
        }
    }

    private void renderResizeHandle(UIContext context)
    {
        int color = this.getEdges(context) != 0 ? Colors.LIGHTEST_GRAY : Colors.GRAY;
        int x = this.area.ex() - 4;
        int y = this.area.ey() - 4;

        context.batcher.box(x, y, x + 2, y + 2, color);
        context.batcher.box(x - 3, y, x - 1, y + 2, color);
        context.batcher.box(x, y - 3, x + 2, y - 1, color);
    }

    protected void renderBackground(UIContext context)
    {
        context.batcher.flush();
        DepthConvention.clearDepth();

        int color = BBSSettings.surfaceColor();

        context.batcher.dropShadow(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 10, Colors.A25 | color, color);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        this.icons.area.render(context.batcher, BBSSettings.surfaceLight());

        if (this.close.area.isInside(context))
        {
            this.close.area.render(context.batcher, Colors.RED | Colors.A100);
        }

        if (this.title.area.isInside(context))
        {
            context.batcher.icon(Icons.ALL_DIRECTIONS, Colors.GRAY, this.area.mx(), this.title.area.my(), 0.5F, 0.5F);
        }
    }

    public void onClose()
    {
        this.events.emit(new UIOverlayCloseEvent(this));
    }
}
