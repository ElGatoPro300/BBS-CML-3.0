package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Shared orchestrator surface for {@link ReplayListActions} and {@link ReplayCategoryController}.
 */
public interface ReplayListActionsHost
{
    UIContext getContext();

    UIFilmPanel getPanel();

    Film getFilm();

    Camera getCamera();

    int getCursor();

    List<Replay> getSelectedReplays();

    List<Replay> getSelectedReplaysInViewOrder();

    Replay getSelectedReplayFirst();

    boolean hasReplaySelection();

    int getVisibleReplayIndex(Replay replay);

    void refreshReplayList();

    void restoreReplaySelection(List<Replay> replays);

    void scrollToReplay(Replay replay);

    void updateList();

    void updateFilmEditor();

    void syncStructureSnapshot();

    void setActiveReplay(Replay replay);

    void openFormEditor(ValueForm form, boolean editing, Consumer<Form> consumer);

    void openFormEditorFor(Replay replay);

    Set<String> collapsedCategories();

    /** The paths of the groups whose content is hidden. */
    Set<String> collapsedGroups();
}
