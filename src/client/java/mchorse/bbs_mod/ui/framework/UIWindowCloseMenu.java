package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowCloseConfirmOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

/** Lightweight modal menu for confirming window close outside BBS screens. */
public class UIWindowCloseMenu extends UIBaseMenu
{
    private final Screen previousScreen;

    public UIWindowCloseMenu(Screen previousScreen)
    {
        super();

        this.previousScreen = previousScreen;

        UIWindowCloseConfirmOverlayPanel panel = WindowCloseGuard.createPanel(this::restorePreviousScreen);

        WindowCloseGuard.setActivePanel(panel);
        UIOverlay.addOverlay(this.context, panel, 300, 130);
    }

    @Override
    public boolean canHideHUD()
    {
        return false;
    }

    @Override
    protected void preRenderMenu(UIRenderingContext context)
    {
        if (MinecraftClient.getInstance().world == null)
        {
            this.context.batcher.box(0, 0, this.width, this.height, Colors.A100 | BBSSettings.surfaceDark());
        }
    }

    @Override
    protected void closeMenu()
    {
        this.restorePreviousScreen();
    }

    @Override
    public void onClose(UIBaseMenu nextMenu)
    {
        super.onClose(nextMenu);

        WindowCloseGuard.clearActivePanel();
    }

    private void restorePreviousScreen()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client != null && client.currentScreen instanceof UIScreen uiScreen && uiScreen.getMenu() == this)
        {
            client.setScreen(this.previousScreen);
        }
    }
}
