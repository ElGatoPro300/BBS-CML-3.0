package mchorse.bbs_mod.ui.film.replays.process;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.framework.UIContext;

import java.util.List;

/**
 * Orchestrator surface used by {@link UIProcessReplaysPanel}.
 */
public interface ProcessReplaysHost
{
    UIContext getContext();

    Film getFilm();

    List<Replay> getSelectedReplaysInViewOrder();

    int getVisibleReplayIndex(Replay replay);

    void afterProcessApplied();
}
