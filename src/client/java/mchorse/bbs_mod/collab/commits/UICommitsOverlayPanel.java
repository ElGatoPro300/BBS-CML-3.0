package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/**
 * Dedicated CML 3.0 window overlay hosting {@link UICommitsContentView} for direct
 * commit history inspection.
 */
public final class UICommitsOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;

    private final UICommitsContentView view;

    public UICommitsOverlayPanel()
    {
        this("");
    }

    public UICommitsOverlayPanel(String initialFilmId)
    {
        super(UIKeys.COLLAB_COMMITS_TITLE);

        this.resizable(560, 340);

        this.view = new UICommitsContentView(initialFilmId);
        this.view.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(1F, -PADDING * 2);

        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.view.requestAll());
        refresh.tooltip(UIKeys.COLLAB_BEHAVIORS_REFRESH, Direction.BOTTOM);
        this.icons.addBefore(this.close, refresh);
        this.icons.resize();

        this.content.add(this.view);
    }

    public void focusFilm(String filmId)
    {
        this.view.focusFilm(filmId);
    }

    public void requestAll()
    {
        this.view.requestAll();
    }
}
