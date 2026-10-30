package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.news.NewsArticle;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.utils.UI;

/** Opening the archive leaves every publication unread until its card is opened. */
public final class UINewsArchive extends UIWindowOverlayPanel
{
    public UINewsArchive(NewsService service)
    {
        super(UIKeys.NEWS_TITLE);

        UIScrollView list = UI.scrollView(8, 12);
        list.full(this.content);

        for (NewsArticle article : service.entries())
        {
            list.add(new UINewsCard(service, article, false, () ->
            {
                UIOverlay.addOverlay(this.getContext(), new UINewsReader(service, article), 0.8F, 0.85F);
                service.markRead(article);
            }));
        }

        this.content.add(list);
    }
}
