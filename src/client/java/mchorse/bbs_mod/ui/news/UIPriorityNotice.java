package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.news.PriorityAnnouncement;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/** Home-only notice. It occupies spare space beside projects and never captures the screen. */
public final class UIPriorityNotice extends UIElement
{
    private static final int WIDTH = 212;
    private static final int HEIGHT = 104;
    private static final int PADDING = 12;
    private static final long DURATION_MS = 8000L;
    private final NewsService service;
    private final UIElement projects;
    private final UIElement card = new UIElement();
    private PriorityAnnouncement active;
    private long shownAt;
    private long lastFrame;
    private List<String> titleLines = List.of();

    public UIPriorityNotice(NewsService service, UIElement projects)
    {
        this.service = service;
        this.projects = projects;
        this.card.relative(this).x(1F, -PADDING).y(1F, -PADDING).w(WIDTH).h(HEIGHT).anchor(1F);
        this.card.setVisible(false);

        UIIcon close = new UIIcon(Icons.CLOSE, (button) -> this.dismiss());
        close.relative(this.card).x(1F, -4).y(3).anchorX(1F);
        close.tooltip(UIKeys.GENERAL_CLOSE);

        UIButton view = new UIButton(UIKeys.NEWS_PRIORITY_VIEW, (button) ->
        {
            PriorityAnnouncement announcement = this.active;

            if (announcement != null)
            {
                UINewsReader.openPriority(this.getContext(), this.service, announcement);
                this.dismiss();
            }
        });
        view.relative(this.card).x(10).y(1F, -10).w(1F, -20).h(20).anchorY(1F);
        this.card.add(new UIRenderable(this::paint), close, view);
        this.add(this.card);
    }

    public void dismiss()
    {
        this.active = null;
        this.card.setVisible(false);
    }

    private boolean allowed(UIContext context)
    {
        return context.menu.main.isVisible() && context.menu.overlay.getChildren().isEmpty()
            && !context.hasContextMenu() && this.area.ex() - this.projects.area.ex() >= WIDTH + PADDING * 2
            && this.area.h >= HEIGHT + PADDING * 2;
    }

    @Override
    public void render(UIContext context)
    {
        this.service.refresh(BBSModClient.getLanguageKey());
        long now = System.nanoTime() / 1_000_000L;
        boolean allowed = this.allowed(context);
        PriorityAnnouncement candidate = this.service.priority();

        if (this.active != null && (!allowed || now - this.shownAt >= DURATION_MS
            || now - this.lastFrame > 500L || candidate == null || !this.active.key().equals(candidate.key())))
        {
            this.dismiss();
        }

        this.lastFrame = now;
        boolean started = false;

        if (this.active == null && allowed && candidate != null && !this.service.wasShown(candidate)
            && this.service.unread(candidate.article()))
        {
            this.active = candidate;
            this.shownAt = now;
            this.titleLines = context.batcher.getFont().wrap(candidate.title(), WIDTH - 20);
            this.card.setVisible(true);
            started = true;
        }

        super.render(context);

        if (started)
        {
            this.service.markShown(this.active);
        }
    }

    private void paint(UIContext context)
    {
        int x = this.card.area.x;
        int y = this.card.area.y;
        int ex = this.card.area.ex();
        int ey = this.card.area.ey();
        context.batcher.dropShadow(x, y, ex, ey, 8, Colors.A25, 0);
        context.batcher.box(x, y, ex, ey, BBSSettings.surfaceDark());
        context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(BBSSettings.surfaceDark()));
        context.batcher.box(x, y, x + 2, ey, Colors.A100 | BBSSettings.primaryColor.get());

        List<String> heading = context.batcher.getFont().wrap(UIKeys.NEWS_PRIORITY_TITLE.get(), WIDTH - 40);

        if (!heading.isEmpty())
        {
            context.batcher.text(heading.getFirst(), x + 10, y + 9, Colors.GRAY);
        }

        for (int i = 0; i < Math.min(2, this.titleLines.size()); i++)
        {
            context.batcher.text(this.titleLines.get(i), x + 10, y + 31 + i * 12, Colors.WHITE);
        }
    }
}
