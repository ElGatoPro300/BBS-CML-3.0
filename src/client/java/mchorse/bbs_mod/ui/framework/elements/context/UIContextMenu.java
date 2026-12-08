package mchorse.bbs_mod.ui.framework.elements.context;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.animation.Easing;
import mchorse.bbs_mod.ui.utils.animation.UIAnimation;
import mchorse.bbs_mod.ui.utils.animation.UIAnimations;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

public abstract class UIContextMenu extends UIElement
{
    private final UIAnimation closing = new UIAnimation(UIAnimations.DURATION, Easing.EASE_OUT_CUBIC, 1F);
    private boolean removalQueued;

    public UIContextMenu()
    {
        super();

        this.eventPropagataion(EventPropagation.BLOCK_INSIDE);
    }

    public abstract boolean isEmpty();

    @Override
    protected void onAdd(UIElement parent)
    {
        this.closing.set(1F);
        this.removalQueued = false;
        this.setEnabled(true);
        super.onAdd(parent);
        this.restartAppearance();
    }

    @Override
    public void removeFromParent()
    {
        if (!this.hasParent())
        {
            return;
        }

        if (!UIAnimations.isEnabled())
        {
            super.removeFromParent();
        }
        else
        {
            this.closing.backward();
            this.setEnabled(false);
        }
    }

    /**
     * Set mouse coordinate
     *
     * In this method for subclasses, you should setup the resizer
     */
    public abstract void setMouse(UIContext context);

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.shouldDismiss(context))
        {
            this.removeFromParent();
        }

        return super.subMouseClicked(context);
    }

    /**
     * Whether a click here should close this menu. A menu that owns others has to count
     * clicks in those as its own, or picking a submenu entry would shut the parent.
     */
    protected boolean shouldDismiss(UIContext context)
    {
        return !this.area.isInside(context);
    }

    @Override
    public boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.removeFromParent();

            return true;
        }

        return super.subKeyPressed(context);
    }

    @Override
    public void render(UIContext context)
    {
        context.batcher.flush();
        DepthConvention.clearDepth();

        float visibility = this.closing.isForward() ? 1F : this.closing.update();
        if (this.closing.isClosed() && !this.removalQueued)
        {
            this.removalQueued = true;
            UIElement parent = this.getParent();
            context.defer(() ->
            {
                if (this.getParent() == parent && !this.closing.isForward())
                {
                    super.removeFromParent();
                }
            });
        }

        float opacity = context.batcher.getOpacity();
        context.batcher.setOpacity(opacity * visibility);
        try
        {
            this.clearDepth(context);

            /* Whatever lies under the menu must not show its tooltip through it */
            if (this.area.isInside(context))
            {
                context.tooltip.set(context, null);
            }

            this.renderBackground(context);
            super.render(context);
        }
        finally
        {
            context.batcher.setOpacity(opacity);
        }
    }

    /**
     * Text shadows write depth slightly in front of the UI plane, so text drawn later at
     * the same spot would lose those pixels. A menu covers what is under it, depth included.
     */
    private void clearDepth(UIContext context)
    {
        context.batcher.flush();
        GlStateManager._depthMask(true);
        DepthConvention.clearDepth();
    }

    protected void renderBackground(UIContext context)
    {
        this.renderShadow(context, this.area);
        this.renderSurface(context, this.area);
    }

    protected void renderShadow(UIContext context, Area area)
    {
        int color = BBSSettings.surfaceColor();

        context.batcher.dropShadow(area.x, area.y, area.ex(), area.ey(), 10, Colors.A25 | color, color);
    }

    protected void renderSurface(UIContext context, Area area)
    {
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, area);
        }
        else
        {
            area.render(context.batcher, BBSSettings.surfaceDark());
        }
    }
}
