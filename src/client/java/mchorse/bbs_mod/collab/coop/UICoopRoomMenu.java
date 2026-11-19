package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.collab.coop.CoopSessionClient.Room;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

/**
 * Minimal standalone screen menu hosting {@link UICoopRoomPanel} so the cooperative
 * picking room opens cleanly from either the world HUD or any editor menu.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public class UICoopRoomMenu extends UIBaseMenu
{
    private static final int WIDTH = 560;
    private static final int HEIGHT = 400;

    @Override
    public void onOpen(UIBaseMenu oldMenu)
    {
        super.onOpen(oldMenu);

        UICoopRoomPanel panel = new UICoopRoomPanel();

        panel.onClose((e) ->
        {
            Room room = CoopSessionClient.room;

            if (room != null)
            {
                CollabCoopClientNetwork.sendLeave(room.id);
                CoopSessionClient.room = null;
            }

            this.closeThisMenu();
        });

        UIOverlay.addOverlay(this.context, panel, WIDTH, HEIGHT);
    }
}
