package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.platform.FormStage;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Holds the card of the replay until the game has drawn its interface, so its form in three dimensions never draws the interface before its time. */
public final class ReplayHudQueue
{
    private static GuiGraphicsExtractor pending;
    private static int offset;

    private ReplayHudQueue()
    {}

    public static void queue(GuiGraphicsExtractor context, int yOffset)
    {
        pending = context;
        offset = yOffset;
    }

    public static void clear()
    {
        pending = null;
    }

    public static void draw()
    {
        GuiGraphicsExtractor context = pending;
        Minecraft client = Minecraft.getInstance();

        pending = null;

        if (context == null || UIScreen.getCurrentMenu() != null || client.screen != null || client.getOverlay() != null)
        {
            return;
        }

        UIDashboard dashboard = BBSModClient.getDashboardIfCreated();
        UIFilmPanel film = dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);

        if (film == null || film.getData() == null || film.replayEditor == null || film.replayEditor.getReplay() == null)
        {
            return;
        }

        FormStage.afterHud(() ->
        {
            Batcher2D batcher = new Batcher2D(context);

            ReplayHudRenderer.render(context, batcher, offset);
            batcher.flush();
        });
    }
}
