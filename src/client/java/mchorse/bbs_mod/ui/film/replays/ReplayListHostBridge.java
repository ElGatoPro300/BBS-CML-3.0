package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.core.ValueForm;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.process.ProcessReplaysHost;
import mchorse.bbs_mod.ui.framework.UIContext;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Host adapter bridging {@link UIReplayList} to {@link ReplayListActionsHost} and {@link ProcessReplaysHost}.
 */
final class ReplayListHostBridge implements ReplayListActionsHost, ProcessReplaysHost
{
    private final UIReplayList list;

    ReplayListHostBridge(UIReplayList list)
    {
        this.list = list;
    }

    @Override
    public UIContext getContext()
    {
        return this.list.getContext();
    }

    @Override
    public UIFilmPanel getPanel()
    {
        return this.list.panel;
    }

    @Override
    public Film getFilm()
    {
        return this.list.panel.getData();
    }

    @Override
    public Camera getCamera()
    {
        return this.list.panel.getCamera();
    }

    @Override
    public int getCursor()
    {
        return this.list.panel.getCursor();
    }

    @Override
    public List<Replay> getSelectedReplays()
    {
        return this.list.getSelectedReplays();
    }

    @Override
    public List<Replay> getSelectedReplaysInViewOrder()
    {
        return this.list.getSelectedReplaysInViewOrder();
    }

    @Override
    public Replay getSelectedReplayFirst()
    {
        return this.list.getSelectedReplayFirst();
    }

    @Override
    public boolean hasReplaySelection()
    {
        return this.list.hasReplaySelection();
    }

    @Override
    public int getVisibleReplayIndex(Replay replay)
    {
        return this.list.getVisibleReplayIndex(replay);
    }

    @Override
    public void refreshReplayList()
    {
        this.list.refreshReplayList();
    }

    @Override
    public void restoreReplaySelection(List<Replay> replays)
    {
        this.list.restoreReplaySelection(replays);
    }

    @Override
    public void scrollToReplay(Replay replay)
    {
        this.list.scrollToReplay(replay);
    }

    @Override
    public void updateList()
    {
        this.list.update();
    }

    @Override
    public void updateFilmEditor()
    {
        this.list.updateFilmEditor();
    }

    @Override
    public void afterProcessApplied()
    {
        this.list.updateFilmEditor();
    }

    @Override
    public void syncStructureSnapshot()
    {
        this.list.syncStructureSnapshot();
    }

    @Override
    public void setActiveReplay(Replay replay)
    {
        this.list.panel.replayEditor.setReplay(replay);
    }

    @Override
    public void openFormEditor(ValueForm form, boolean editing, Consumer<Form> consumer)
    {
        this.list.openFormEditor(form, editing, consumer);
    }

    @Override
    public void openFormEditorFor(Replay replay)
    {
        this.list.openFormEditorFor(replay);
    }

    @Override
    public Set<String> collapsedCategories()
    {
        return this.list.collapsedCategories;
    }

    @Override
    public Set<String> collapsedGroups()
    {
        return this.list.collapsedGroups;
    }
}
