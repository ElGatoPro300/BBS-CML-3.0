package mchorse.bbs_mod.ui.film.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.FilmPathResolver;
import mchorse.bbs_mod.collab.film.RemoteSyncGuard;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.HashSet;
import java.util.Set;

public class UIFilmUndoHandler extends UIFormUndoHandler
{
    private Timer actionsTimer = new Timer(100);
    private Set<BaseValue> syncData = new HashSet<>();

    public UIFilmUndoHandler(UIFilmPanel panel)
    {
        super(panel);
    }

    @Override
    public void handlePreValues(BaseValue baseValue, int flag)
    {
        /* time_spent_active is a passive counter updated every second; it should not
         * pollute undo history with dozens of entries per minute */
        if (RemoteSyncGuard.isApplyingRemoteSync() || this.isWorkMetadata(baseValue))
        {
            return;
        }

        super.handlePreValues(baseValue, flag);
    }

    private boolean isWorkMetadata(BaseValue value)
    {
        while (value != null)
        {
            if (value.getId().equals("contributors") || value.getId().equals("time_spent_active")) return true;
            value = value.getParent();
        }
        return false;
    }

    @Override
    protected void handleValue(BaseValue value)
    {
        if (RemoteSyncGuard.isApplyingRemoteSync())
        {
            return;
        }

        super.handleValue(value);

        if (this.isReplayActions(value))
        {
            this.syncData.add(value);
            this.actionsTimer.mark();
        }

        if (CollabFilmClientNetwork.isConnected() && !FilmPathResolver.isIgnoredEditPath(value))
        {
            CollabEditSyncQueue.add(value);
            this.actionsTimer.mark();
        }
    }

    @Override
    protected void handleTimers()
    {
        super.handleTimers();

        if (this.actionsTimer.checkReset())
        {
            if (RemoteSyncGuard.isApplyingRemoteSync())
            {
                this.syncData.clear();
                CollabEditSyncQueue.clear();

                return;
            }

            UIFilmPanel panel = (UIFilmPanel) this.uiElement;

            if (panel.getData() != null && panel.getData().getEditBinding() == null)
            {
                for (BaseValue syncData : this.syncData)
                {
                    ClientNetwork.sendSyncData(panel.getData().getId(), syncData);
                }

                CollabEditSyncQueue.flush(panel);
            }

            this.syncData.clear();
        }
    }

    private boolean isReplayActions(BaseValue value)
    {
        String path = value.getPath().toString();

        if (
            path.endsWith("/replays") ||
            path.endsWith("/keyframes") ||
            path.contains("/keyframes/x") ||
            path.contains("/keyframes/y") ||
            path.contains("/keyframes/z") ||
            path.contains("/keyframes/item_main_hand") ||
            path.contains("/keyframes/item_off_hand") ||
            path.contains("/keyframes/item_head") ||
            path.contains("/keyframes/item_chest") ||
            path.contains("/keyframes/item_legs") ||
            path.contains("/keyframes/item_feet") ||
            path.endsWith("/relativeOffset") ||
            path.endsWith("/actor") ||
            path.endsWith("/enabled") ||
            path.endsWith("/form")
        ) {
            return true;
        }

        /* Specifically for overwriting full replay like what's done when recording
         * data in the world! */
        if (value.getParent() != null && value.getParent().getId().equals("replays"))
        {
            return true;
        }

        while (value != null)
        {
            if (value instanceof Clips clips && clips.getFactory() == BBSMod.getFactoryActionClips())
            {
                return true;
            }

            value = value.getParent();
        }

        return false;
    }
}
