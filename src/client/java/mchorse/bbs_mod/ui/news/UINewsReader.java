package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.news.PriorityAnnouncement;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/** Article reader over an immutable snapshot; background refresh cannot reset its scroll. */
public final class UINewsReader extends UIWindowOverlayPanel
{
    private final UIScrollView scroll;

    public static void openPriority(UIContext context, NewsService service, PriorityAnnouncement announcement)
    {
        UIOverlay.addOverlay(context, new UINewsReader(service, announcement), 0.8F, 0.85F);
        service.markRead(announcement.article());
    }

    public UINewsReader(NewsService service, PriorityAnnouncement announcement)
    {
        this(service, announcement.article());

        if (!announcement.actionUrl().isBlank())
        {
            IKey label = announcement.actionLabel().isBlank() ? UIKeys.MENU_OPEN : IKey.constant(announcement.actionLabel());
            UIButton action = new UIButton(label, (button) -> UIUtils.openWebLink(announcement.actionUrl()));
            action.h(20);
            this.scroll.add(action);
        }
    }

    public UINewsReader(NewsService service, NewsArticle article)
    {
        super(UIKeys.NEWS_TITLE);

        this.scroll = UI.scrollView(10, 14);
        this.scroll.full(this.content);
        this.scroll.add(new UIText(IKey.constant(article.title())).color(Colors.WHITE, true).lineHeight(15));

        if (article.date() != null)
        {
            this.scroll.add(new UIText(IKey.constant(article.dateLabel(BBSModClient.getLanguageKey()))).color(Colors.GRAY, false));
        }

        if (!article.images().isEmpty())
        {
            this.scroll.add(new UINewsImage(service, article.images().getFirst(), 180));
        }

        if (!article.summary().isBlank())
        {
            this.scroll.add(new UIText(IKey.constant(article.summary())).color(Colors.WHITE, true));
        }

        this.scroll.add(new UIText(IKey.constant(article.body())).color(Colors.LIGHTER_GRAY, true).lineHeight(13));

        for (int i = 1; i < article.images().size(); i++)
        {
            this.scroll.add(new UINewsImage(service, article.images().get(i), 180));
        }

        this.content.add(this.scroll);
    }
}
