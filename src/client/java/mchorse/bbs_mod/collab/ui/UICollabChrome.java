package mchorse.bbs_mod.collab.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpStore;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Shared CML 3.0 surface chrome, status pills, and role labels for all collaborative panels.
 */
public final class UICollabChrome
{
    public static final int ONLINE_COLOR = 0xff3fd477;
    public static final int OFFLINE_COLOR = 0xff8a94a6;
    public static final int WARN_COLOR = 0xfff5b942;
    public static final int DANGER_COLOR = 0xffe05252;

    public static void renderPane(UIContext context, Area area)
    {
        if (area == null || area.w <= 0 || area.h <= 0)
        {
            return;
        }

        renderPane(context, area.x, area.y, area.ex(), area.ey());
    }

    public static void renderPane(UIContext context, int x, int y, int ex, int ey)
    {
        int surface = BBSSettings.isSurfaceBlur() ? 0x22000000 : BBSSettings.surfaceRecessed();

        context.batcher.box(x, y, ex, ey, surface);
        context.batcher.outline(x, y, ex, ey, BBSSettings.outlineFor(surface));
    }

    public static int renderPill(UIContext context, int x, int y, String text, int accentColor)
    {
        FontRenderer font = context.batcher.getFont();
        int textW = font.getWidth(text);
        int pillW = textW + 12;
        int pillH = 14;
        int bg = Colors.setA(accentColor, 0.22F);
        int border = Colors.setA(accentColor, 0.65F);

        context.batcher.box(x, y, x + pillW, y + pillH, bg);
        context.batcher.outline(x, y, x + pillW, y + pillH, border);
        context.batcher.textShadow(text, x + 6, y + (pillH - font.getHeight()) / 2, Colors.WHITE);

        return pillW;
    }

    public static String roleLabel()
    {
        if (!BbsOpClientState.isConnected())
        {
            return UIKeys.COLLAB_HUB_ROLE_LOCAL.get();
        }

        int level = BbsOpClientState.getLevel();

        if (level >= BbsOpStore.LEVEL_ADMIN)
        {
            return UIKeys.COLLAB_HUB_ROLE_ADMIN.get();
        }

        if (level >= BbsOpStore.LEVEL_EDITOR)
        {
            return UIKeys.COLLAB_HUB_ROLE_EDITOR.get();
        }

        return UIKeys.COLLAB_HUB_ROLE_VIEWER.get();
    }

    public static int roleColor()
    {
        if (!BbsOpClientState.isConnected())
        {
            return OFFLINE_COLOR;
        }

        int level = BbsOpClientState.getLevel();

        if (level >= BbsOpStore.LEVEL_ADMIN)
        {
            return Colors.A100 | BBSSettings.primaryColor.get();
        }

        if (level >= BbsOpStore.LEVEL_EDITOR)
        {
            return ONLINE_COLOR;
        }

        return WARN_COLOR;
    }

    public static boolean isCollabConnected()
    {
        return CollabFilmClientNetwork.isConnected() || BbsOpClientState.isConnected();
    }

    public static String connectionStatusLabel()
    {
        if (CoopSessionClient.isInSession())
        {
            return UIKeys.COLLAB_HUB_STATUS_COOP.get();
        }

        return isCollabConnected()
            ? UIKeys.COLLAB_HUB_STATUS_ONLINE.get()
            : UIKeys.COLLAB_HUB_STATUS_OFFLINE.get();
    }

    public static int connectionStatusColor()
    {
        if (CoopSessionClient.isInSession())
        {
            return Colors.A100 | BBSSettings.primaryColor.get();
        }

        return isCollabConnected() ? ONLINE_COLOR : OFFLINE_COLOR;
    }

    private UICollabChrome()
    {}
}
