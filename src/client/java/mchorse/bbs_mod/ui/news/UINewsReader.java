package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

/** Article reader over an immutable snapshot; background refresh cannot reset its scroll. */
public final class UINewsReader extends UIWindowOverlayPanel
{
    public UINewsReader(NewsService service, NewsArticle article)
    {
        super(UIKeys.NEWS_TITLE);

        UIScrollView scroll = UI.scrollView(10, 14);
        scroll.full(this.content);
        scroll.add(new UIText(IKey.constant(article.title())).color(Colors.WHITE, true).lineHeight(15));
        scroll.add(new UIText(IKey.constant(article.dateLabel(BBSModClient.getLanguageKey()))).color(Colors.GRAY, false));

        if (!article.images().isEmpty())
        {
            scroll.add(new UINewsImage(service, article.images().getFirst(), 180));
        }

        if (!article.summary().isBlank())
        {
            scroll.add(new UIText(IKey.constant(article.summary())).color(Colors.WHITE, true));
        }

        scroll.add(new UIText(IKey.constant(article.body())).color(Colors.LIGHTER_GRAY, true).lineHeight(13));

        for (int i = 1; i < article.images().size(); i++)
        {
            scroll.add(new UINewsImage(service, article.images().get(i), 180));
        }

        this.content.add(scroll);
    }
}
