package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.background.BackgroundStyle;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Live interactive preview card rendered at the top of the Settings -> Background category.
 */
public class UIBackgroundPreviewCard extends UIElement
{
    private static final int PREVIEW_HEIGHT = 96;
    private static final int CHECKER_SIZE = 10;

    private final UIHomeBackground preview = new UIHomeBackground();
    private final Area inner = new Area();

    public UIBackgroundPreviewCard()
    {
        super();

        this.h(PREVIEW_HEIGHT);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.area.w <= 4 || this.area.h <= 4)
        {
            return;
        }

        this.inner.set(this.area.x + 1, this.area.y + 1, this.area.w - 2, this.area.h - 2);
        context.batcher.clip(this.inner, context);

        try
        {
            if (BBSSettings.getBackgroundStyle() == BackgroundStyle.WORLD)
            {
                this.renderCheckerboard(context, this.inner);
            }

            this.preview.render(context, this.inner);
        }
        finally
        {
            context.batcher.unclip(context);
        }

        int accent = BBSSettings.primaryColor(Colors.A100);
        int border = Colors.setA(accent, 0.35F);

        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

        FontRenderer font = context.batcher.getFont();
        String label = UIKeys.CONFIG_BACKGROUND_PREVIEW.get();
        int padX = 6;
        int padY = 3;
        int pillW = font.getWidth(label) + padX * 2;
        int pillH = font.getHeight() + padY * 2;
        int pillX = this.inner.x + 6;
        int pillY = this.inner.ey() - pillH - 6;

        context.batcher.box(pillX, pillY, pillX + pillW, pillY + pillH, 0x990c0d12);
        context.batcher.outline(pillX, pillY, pillX + pillW, pillY + pillH, Colors.setA(accent, 0.45F));
        context.batcher.text(label, pillX + padX, pillY + padY, Colors.WHITE);

        super.render(context);
    }

    private void renderCheckerboard(UIContext context, Area area)
    {
        int light = 0xFF2a3242;
        int dark = 0xFF1d2330;

        for (int y = area.y, row = 0; y < area.ey(); y += CHECKER_SIZE, row++)
        {
            int y2 = Math.min(area.ey(), y + CHECKER_SIZE);

            for (int x = area.x, col = 0; x < area.ex(); x += CHECKER_SIZE, col++)
            {
                int x2 = Math.min(area.ex(), x + CHECKER_SIZE);
                int color = ((row + col) & 1) == 0 ? light : dark;

                context.batcher.box(x, y, x2, y2, color);
            }
        }
    }
}
