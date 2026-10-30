package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.selection.SelectionActionRow;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/** Quiet, pinned home entry. The badge reflects unread publications without opening them. */
public final class UIHomeNews extends SelectionActionRow
{
    private final NewsService service;

    public UIHomeNews(UIDashboard dashboard)
    {
        super(Icons.NEWSPAPER, UIKeys.NEWS_TITLE,
            () -> UIOverlay.addOverlay(dashboard.context, new UINewsArchive(dashboard.news()), 0.7F, 0.85F),
            () -> !dashboard.news().entries().isEmpty());

        this.service = dashboard.news();
        this.tooltip(UIKeys.NEWS_TITLE);
        this.service.refresh(BBSModClient.getLanguageKey());
    }

    @Override
    public void render(UIContext context)
    {
        this.service.refresh(BBSModClient.getLanguageKey());
        super.render(context);

        context.batcher.box(this.area.x + 10, this.area.y, this.area.ex() - 10, this.area.y + 1,
            BBSSettings.outlineFor(BBSSettings.SURFACE_DARKEST));

        if (this.service.entries().stream().anyMatch(this.service::unread))
        {
            context.batcher.box(this.area.ex() - 14, this.area.my() - 2,
                this.area.ex() - 10, this.area.my() + 2, Colors.A100 | BBSSettings.primaryColor.get());
        }
    }
}
