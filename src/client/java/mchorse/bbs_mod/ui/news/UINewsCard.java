package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/** One featured publication or compact row; clicking is the only read-state transition. */
public final class UINewsCard extends UIElement
{
    private static final int IMAGE_HEIGHT = 94;
    private static final int FEATURED_HEIGHT = 106;
    private static final int COMPACT_HEIGHT = 68;
    private final NewsService service;
    private final NewsArticle article;
    private final boolean featured;
    private final Runnable open;
    private final int imageHeight;
    private int textWidth = -1;
    private String language = "";
    private String date;
    private List<String> titleLines = List.of();
    private List<String> summaryLines = List.of();
    private List<String> tagLines = List.of();

    public static int height(NewsArticle article, boolean featured)
    {
        return featured ? FEATURED_HEIGHT + (article.images().isEmpty() ? 0 : IMAGE_HEIGHT) : COMPACT_HEIGHT;
    }

    public UINewsCard(NewsService service, NewsArticle article, boolean featured, Runnable open)
    {
        this.service = service;
        this.article = article;
        this.featured = featured;
        this.open = open;
        this.imageHeight = featured && !article.images().isEmpty() ? IMAGE_HEIGHT : 0;
        this.h(height(article, featured));

        if (this.imageHeight > 0)
        {
            UINewsImage image = new UINewsImage(service, article.images().getFirst(), this.imageHeight);
            image.relative(this).xy(1, 1).w(1F, -2);
            this.add(image);
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (context.mouseButton == 0 && this.area.isInside(context))
        {
            this.open.run();
            UIUtils.playClick();

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        ListingChrome.paintHomeWash(context, this.area.x, this.area.y, this.area.ex(), this.area.ey(),
            this.area.isInside(context) ? BBSSettings.neutralLight() : BBSSettings.neutralDarkest());
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(),
            BBSSettings.outlineFor(BBSSettings.neutralLight()));

        FontRenderer font = context.batcher.getFont();
        int x = this.area.x + 10;
        int y = this.area.y + this.imageHeight + 9;
        int width = Math.max(1, this.area.w - 20);
        this.prepareText(font, width);
        context.batcher.text(this.date, x, y, Colors.GRAY);

        if (this.service.unread(this.article))
        {
            context.batcher.box(this.area.ex() - 12, y + 1, this.area.ex() - 8, y + 5,
                Colors.A100 | BBSSettings.primaryColor.get());
        }

        for (int i = 0; i < Math.min(2, this.titleLines.size()); i++)
        {
            context.batcher.text(this.titleLines.get(i), x, y + 16 + i * 11, Colors.WHITE);
        }

        if (this.featured)
        {
            for (int i = 0; i < Math.min(2, this.summaryLines.size()); i++)
            {
                context.batcher.text(this.summaryLines.get(i), x, y + 44 + i * 11, Colors.LIGHTER_GRAY);
            }

            context.batcher.text(UIKeys.NEWS_READ.get(), x, this.area.ey() - 19, Colors.WHITE);
        }
        else if (!this.tagLines.isEmpty())
        {
            context.batcher.text(this.tagLines.getFirst(), x, this.area.ey() - 15, Colors.GRAY);
        }

        super.render(context);
    }

    private void prepareText(FontRenderer font, int width)
    {
        String localeKey = BBSModClient.getLanguageKey();

        if (width == this.textWidth && localeKey.equals(this.language))
        {
            return;
        }

        this.textWidth = width;
        this.language = localeKey;
        this.date = this.article.dateLabel(localeKey);
        this.titleLines = font.wrap(this.article.title(), width);
        String summary = this.article.summary().isBlank() ? this.article.body() : this.article.summary();
        this.summaryLines = font.wrap(summary, width);
        this.tagLines = font.wrap(String.join(", ", this.article.tags()), width);
    }
}
