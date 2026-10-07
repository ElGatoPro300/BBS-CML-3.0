package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Cursors;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.events.UIOverlayCloseEvent;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.util.math.MatrixStack;

import org.lwjgl.opengl.GL11;

import java.util.function.Consumer;

public class UIOverlayPanel extends UIElement
{
    public UILabel title;
    public UIElement icons;
    public UIIcon close;
    public UIElement content;

    private final OverlayViewportFitter viewportFitter = new OverlayViewportFitter();

    private boolean moving;
    private int lastX;
    private int lastY;

    /* Windows style edge and corner resizing, opt in per panel */
    private static final int RESIZE_BORDER = 4;
    private static final int EDGE_LEFT = 1;
    private static final int EDGE_RIGHT = 2;
    private static final int EDGE_TOP = 4;
    private static final int EDGE_BOTTOM = 8;

    private boolean resizable;
    private int minWidth = 200;
    private int minHeight = 120;
    private int resizing;

    /* Resizing is measured from where the drag began, not frame to frame, so the
     * rounding on the centring shift cannot accumulate */
    private int startW;
    private int startH;
    private int startX;
    private int startY;

    private int initialOffsetX;
    private int initialOffsetY;

    /* Open and close scale animation. Two longs and a couple of floats per frame, no
     * allocation and no extra draw calls: the panel just renders under a scaled matrix. */
    private static final long ANIMATION_MS = 130L;
    private static final float OPEN_FROM = 0.92F;
    private static final float CLOSE_TO = 0.85F;

    private long openedAt;
    private long closingAt;
    private boolean settled;
    private boolean closeQueued;

    public UIOverlayPanel(IKey title)
    {
        super();

        this.title = UI.label(title);
        this.close = new UIIcon(Icons.CLOSE, (b) -> this.close());
        this.content = new UIElement();
        this.icons = new UIElement();

        this.title.labelAnchor(0, 0.5F).relative(this).xy(6, 0).w(0.6F).h(20);
        this.icons.relative(this).x(1F, -20).y(0).w(20).h(1F).column(0).stretch();
        this.content.relative(this).xy(0, 20).w(1F, -20).h(1F, -20);

        this.icons.add(this.close);

        this.add(this.title, this.icons, this.content);

        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
    }

    /**
     * Let this panel be resized by dragging its edges and corners. The panel has to be
     * laid out with pixel width and height for this to have anything to write back to.
     */
    public UIOverlayPanel resizable(int minWidth, int minHeight)
    {
        this.resizable = true;
        this.minWidth = minWidth;
        this.minHeight = minHeight;

        return this;
    }

    public boolean isResizable()
    {
        return this.resizable;
    }

    @Override
    protected void afterResizeApplied()
    {
        super.afterResizeApplied();

        if (BBSSettings.responsiveInterfaceLayout.get() && this.getParent() instanceof UIOverlay overlay)
        {
            this.viewportFitter.fit(this.area, overlay.area, this.flex, this.resizable);
        }
        else
        {
            this.viewportFitter.reset();
        }
    }

    /**
     * Panels are reused between openings, so the animation state has to be wound back
     * or a reopened window resumes at the end of its close and stays shrunk.
     */
    public void resetAnimation()
    {
        this.viewportFitter.reset();
        this.openedAt = 0L;
        this.closingAt = 0L;
        this.settled = false;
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

    /**
     * Resize from the edge being dragged only, holding the opposite one still.
     *
     * <p>These panels are anchored at their centre, so the centre has to travel half
     * of whatever the dragged edge does. Both directions work out to the same shift,
     * only the width changes sign, and clamping at the minimum feeds back into the
     * delta so the fixed edge stays put once the panel bottoms out.</p>
     */
    private void applyResize(int dx, int dy)
    {
        boolean left = (this.resizing & EDGE_LEFT) != 0;
        boolean top = (this.resizing & EDGE_TOP) != 0;

        if (left || (this.resizing & EDGE_RIGHT) != 0)
        {
            int w = this.startW + (left ? -dx : dx);

            if (w < this.minWidth)
            {
                w = this.minWidth;
                dx = left ? this.startW - w : w - this.startW;
            }

            this.flex.w.offset = w;
            this.flex.x.offset = this.startX + dx / 2;
        }

        if (top || (this.resizing & EDGE_BOTTOM) != 0)
        {
            int h = this.startH + (top ? -dy : dy);

            if (h < this.minHeight)
            {
                h = this.minHeight;
                dy = top ? this.startH - h : h - this.startH;
            }

            this.flex.h.offset = h;
            this.flex.y.offset = this.startY + dy / 2;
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
        /* Start shrinking; the removal itself happens once the animation is done */
        if (this.closingAt == 0L && this.getParent() instanceof UIOverlay)
        {
            this.closingAt = System.currentTimeMillis();
            this.settled = false;
        }
    }

    /** How far along the open or close animation is, eased, from 0 to 1. */
    private float getProgress()
    {
        long start = this.closingAt != 0L ? this.closingAt : this.openedAt;
        float t = (System.currentTimeMillis() - start) / (float) ANIMATION_MS;

        if (t >= 1F)
        {
            return 1F;
        }

        if (t <= 0F)
        {
            return 0F;
        }

        /* Ease out cubic on the way in, ease in cubic on the way out */
        return this.closingAt != 0L ? t * t * t : 1F - (1F - t) * (1F - t) * (1F - t);
    }

    private float getAnimationScale()
    {
        float p = this.getProgress();

        if (this.closingAt != 0L)
        {
            return 1F + (CLOSE_TO - 1F) * p;
        }

        return OPEN_FROM + (1F - OPEN_FROM) * p;
    }

    public void confirm()
    {}

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        int edges = this.getEdges(context);

        if (edges != 0)
        {
            this.resizing = edges;
            this.lastX = context.mouseX;
            this.lastY = context.mouseY;
            this.startW = this.flex.w.offset;
            this.startH = this.flex.h.offset;
            this.startX = this.flex.x.offset;
            this.startY = this.flex.y.offset;

            return true;
        }

        if (this.title.area.isInside(context) && !this.icons.area.isInside(context))
        {
            if (Window.isCtrlPressed())
            {
                this.flex.x.offset = this.initialOffsetX;
                this.flex.y.offset = this.initialOffsetY;

                this.getParent().resize();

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
        if (this.resizing != 0)
        {
            this.resizing = 0;

            this.onResized();
        }

        this.moving = super.subMouseReleased(context);

        return false;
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
            int lastX = this.area.x;
            int lastY = this.area.y;

            this.flex.x.offset += dx;
            this.flex.y.offset += dy;

            this.getParent().resize();

            if (lastX == this.area.x) this.flex.x.offset -= dx;
            if (lastY == this.area.y) this.flex.y.offset -= dy;

            this.lastX = context.mouseX;
            this.lastY = context.mouseY;
        }

        /* Once open and not closing there is nothing to animate, so skip the clock
         * entirely: an idle panel costs one boolean check per frame */
        if (this.settled)
        {
            this.renderBackground(context);
            super.render(context);

            return;
        }

        if (this.openedAt == 0L)
        {
            this.openedAt = System.currentTimeMillis();
        }

        float progress = this.getProgress();

        if (this.closingAt == 0L)
        {
            this.settled = progress >= 1F;
        }
        else if (!this.closeQueued && progress >= 1F)
        {
            this.closeQueued = true;

            if (this.getParent() instanceof UIOverlay overlay)
            {
                context.defer(overlay::closeItself);
            }
        }

        float scale = this.getAnimationScale();

        if (scale >= 1F)
        {
            this.renderBackground(context);
            super.render(context);

            return;
        }

        MatrixStack matrices = context.batcher.getContext().getMatrices();
        float cx = this.area.mx();
        float cy = this.area.my();

        matrices.push();
        matrices.translate(cx, cy, 0F);
        matrices.scale(scale, scale, 1F);
        matrices.translate(-cx, -cy, 0F);

        this.renderBackground(context);
        super.render(context);

        matrices.pop();
    }

    protected void renderBackground(UIContext context)
    {
        context.batcher.flush();
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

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
