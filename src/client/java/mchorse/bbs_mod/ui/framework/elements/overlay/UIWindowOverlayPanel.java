package mchorse.bbs_mod.ui.framework.elements.overlay;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * A window in the dashboard's own style rather than the stock overlay's.
 *
 * <p>A bar across the top with the title centred in it, a plain frame around the whole
 * thing, and none of the base panel's glow. The bar is painted over the furniture the
 * base panel draws under it, so what belongs on the bar is drawn here afterwards
 * instead of being buried by it.</p>
 */
public class UIWindowOverlayPanel extends UIOverlayPanel
{
    public static final int TITLE_H = 20;
    /** The bar's own tone, never tinted by the colored UI: it is chrome, not surface. */
    public static final int TITLE_BG = 0xff23232e;

    public UIWindowOverlayPanel(IKey title)
    {
        super(title);

        this.resizable(280, 180);

        this.icons.resetFlex().relative(this).x(1F).y(0).h(TITLE_H).anchor(1F, 0F).row(0).resize();
        this.content.resetFlex().relative(this).xy(0, TITLE_H).w(1F).h(1F, -TITLE_H);
        this.title.resetFlex().relative(this).xy(0, 0).w(1F).h(TITLE_H);
        this.title.labelAnchor(0.5F, 0.5F);

        /* Added to the window rather than to its content, so the frame is drawn after
         * everything inside and nothing can paint over its edges */
        this.add(new UIRenderable(this::renderFrame));
    }

    /** No glow: the frame says where the window ends, and two of them said it twice. */
    @Override
    protected void renderBackground(UIContext context)
    {
        int x = this.area.x;
        int y = this.area.y;
        int ex = this.area.ex();

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, this.area);
        }
        else
        {
            this.area.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.box(x, y, ex, y + TITLE_H, TITLE_BG);
        context.batcher.box(x, y + TITLE_H, ex, y + TITLE_H + 1, BBSSettings.outlineFor(TITLE_BG));

        if (this.close.area.isInside(context))
        {
            this.close.area.render(context.batcher, Colors.RED | Colors.A100);
        }
    }

    private void renderFrame(UIContext context)
    {
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
            BBSSettings.outlineFor(BBSSettings.surfaceDark()));
    }

    /** A pane sunk into the window's body, with its own outline. */
    protected void renderPane(UIContext context, int x, int y, int ex, int ey)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x, y, ex, ey, surface);
        context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(surface));
    }

    /**
     * A field sunk into the window's body, lit in the primary colour while it has the
     * caret. The same chrome the settings window puts around its search, so a field
     * looks like a field wherever one turns up.
     */
    protected void renderField(UIContext context, Area area, boolean focused)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x2e000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(area.x, area.y, area.ex(), area.ey(), surface);
        context.batcher.outline(area.x, area.y, area.ex(), area.ey(), focused
            ? BBSSettings.primaryColor(Colors.A100)
            : BBSSettings.outlineFor(surface));
    }
}
