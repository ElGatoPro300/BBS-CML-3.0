package mchorse.bbs_mod.ui.items;

import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Shows a panel over the world, as the game keeps running behind it, and gives the screen that was open back when it closes. */
public final class UIInGameOverlay
{
    private UIInGameOverlay()
    {}

    public static void open(UIOverlayPanel panel, int width, int height)
    {
        Minecraft client = Minecraft.getInstance();
        Screen returnScreen = client.gui.screen();

        panel.onClose((event) -> client.gui.setScreen(returnScreen));

        UIScreen.open(new UIBaseMenu()
        {
            @Override
            public boolean canHideHUD()
            {
                return false;
            }

            @Override
            public boolean canPause()
            {
                return false;
            }

            @Override
            public void onOpen(UIBaseMenu oldMenu)
            {
                super.onOpen(oldMenu);

                UIOverlay.addOverlay(this.context, panel, width, height);
            }
        });
    }
}
