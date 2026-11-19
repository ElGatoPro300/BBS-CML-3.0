package mchorse.bbs_mod.film;

import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.notifications.UINotifications;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.colors.Colors;

/** Client recording preconditions and BBS notifications, without constructing an editor. */
public final class ReplayRecordingGuard
{
    private final UINotifications notifications = new UINotifications();
    private IKey lastMessage;
    private int cooldown;

    public boolean canRecord(Film film, Replay replay)
    {
        IKey message = !BbsOpClientState.canRecord() ? UIKeys.COLLAB_BBSOP_RECORDING_DENIED
            : film == null ? UIKeys.FILM_RECORDING_NO_FILM
            : replay == null || CollectionUtils.getIndex(film.replays.getList(), replay) < 0 ? UIKeys.FILM_RECORDING_NO_REPLAY : null;

        if (message == null)
        {
            return true;
        }

        if (this.cooldown == 0 || this.lastMessage != message)
        {
            this.lastMessage = message;
            this.cooldown = 80;
            UIBaseMenu menu = UIScreen.getCurrentMenu();

            if (menu == null)
            {
                this.notifications.post(message, Colors.RED);
            }
            else
            {
                menu.context.notifyError(message);
            }
        }

        return false;
    }

    public void update()
    {
        this.cooldown = Math.max(0, this.cooldown - 1);
        this.notifications.update();
    }

    public void render(Batcher2D batcher, int width, float transition)
    {
        if (UIScreen.getCurrentMenu() == null)
        {
            this.notifications.render(batcher, width, transition);
        }
    }

    public void reset()
    {
        this.notifications.notifications.clear();
        this.lastMessage = null;
        this.cooldown = 0;
    }
}
