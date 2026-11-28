package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIProgressBarRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Shared overlay footer strip showing gradual banner download and GPU upload progress.
 */
final class UIImageLoadStatusBar
{
    private static final int BAR_HEIGHT = 28;
    private static final int MARGIN = 10;

    private UIImageLoadStatusBar()
    {}

    static void render(UIContext context, Area bounds, NewsService service)
    {
        if (service == null || bounds == null || bounds.w < 120 || bounds.h < 60)
        {
            return;
        }

        GradualImageDownloader.Status status = service.imageStatus();

        if (!status.isActive())
        {
            return;
        }

        int x = bounds.x + MARGIN;
        int ex = bounds.ex() - MARGIN;
        int ey = bounds.ey() - MARGIN;
        int y = ey - BAR_HEIGHT;
        int w = ex - x;

        context.batcher.box(x, y, ex, ey, 0xE610141E);
        context.batcher.outline(x, y, ex, ey, BBSSettings.primaryColor(Colors.A75));

        FontRenderer font = context.batcher.getFont();
        String label = formatLabel(status);
        String trimmed = font.limitToWidth(label, Math.max(20, w - 16));

        context.batcher.text(trimmed, x + 8, y + 6, Colors.WHITE, true);

        float progress = status.phase() == GradualImageDownloader.Phase.DOWNLOADING
            ? status.progress()
            : -1F;

        UIProgressBarRenderer.render(context, x + 8, ey - 9, Math.max(20, w - 16), 4, progress);
    }

    private static String formatLabel(GradualImageDownloader.Status status)
    {
        if (status.phase() == GradualImageDownloader.Phase.DOWNLOADING)
        {
            String item = status.currentLabel();

            if (item == null || item.isEmpty())
            {
                return UIKeys.NEWS_DOWNLOADING_BANNERS_SHORT.format(status.completed(), status.total()).get();
            }

            return UIKeys.NEWS_DOWNLOADING_BANNERS.format(status.completed(), status.total(), item).get();
        }

        return UIKeys.NEWS_LOADING_BANNERS.format(status.gpuPending()).get();
    }
}
