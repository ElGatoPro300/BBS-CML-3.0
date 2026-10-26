package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmContributor;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

/** Live work totals; only the active-time adapter writes attribution. */
public final class UIFilmWorkLogOverlay extends UIOverlayPanel
{
    private final Film film;
    private final UIScrollView rows;
    private long refreshed;

    public UIFilmWorkLogOverlay(Film film)
    {
        super(UIKeys.FILM_WORK_LOG);
        this.film = film;
        this.resizable(280, 180);
        this.rows = UI.scrollView(6, 8);
        this.rows.full(this.content);
        this.content.add(this.rows);
        this.refresh();
    }

    private void refresh()
    {
        this.rows.removeAll();
        this.rows.add(UI.label(IKey.constant(this.film.getId())),
            UI.label(UIKeys.FILM_DETAILS_TIME_SPENT.format(format(this.film.timeSpentActive.get()))));
        for (FilmContributor contributor : this.film.contributors.getList())
        {
            UILabel name = UI.label(IKey.constant(contributor.name.get()), 20);
            UILabel time = UI.label(IKey.constant(format(contributor.ticks.get())), 20);
            time.labelAnchor(1F, 0.5F);
            this.rows.add(UI.row(name, time));
        }
        this.rows.resize();
        this.refreshed = System.currentTimeMillis();
    }

    private static String format(long ticks)
    {
        long seconds = Math.max(0L, ticks) / 20L;
        return String.format("%02d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L);
    }

    @Override
    public void render(UIContext context)
    {
        if (System.currentTimeMillis() - this.refreshed >= 1000L) this.refresh();
        super.render(context);
    }
}
