package mchorse.bbs_mod.ui.framework;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowCloseConfirmOverlayPanel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import org.lwjgl.glfw.GLFW;

/** Intercepts accidental OS window close requests and shows a BBS confirmation overlay. */
public final class WindowCloseGuard
{
    private static boolean confirmedExit;
    private static UIWindowCloseConfirmOverlayPanel activePanel;

    private WindowCloseGuard()
    {}

    public static boolean interceptClose(long windowHandle)
    {
        if (confirmedExit || !GLFW.glfwWindowShouldClose(windowHandle))
        {
            return false;
        }

        if (BBSSettings.confirmWindowClose != null && !BBSSettings.confirmWindowClose.get())
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client == null || !client.isSameThread() || client.gui.overlay() != null)
        {
            return false;
        }

        if (client.gui.screen() == null && client.level == null)
        {
            return false;
        }

        /* Clear GLFW's close flag so the client keeps ticking while waiting for confirmation. */
        GLFW.glfwSetWindowShouldClose(windowHandle, false);

        if (activePanel != null && activePanel.hasParent())
        {
            return true;
        }

        openConfirmation(client);

        return true;
    }

    static void setActivePanel(UIWindowCloseConfirmOverlayPanel panel)
    {
        activePanel = panel;
    }

    static void clearActivePanel()
    {
        activePanel = null;
    }

    static UIWindowCloseConfirmOverlayPanel createPanel(Runnable onDismiss)
    {
        return new UIWindowCloseConfirmOverlayPanel(
            UIKeys.WINDOW_CLOSE_CONFIRM_TITLE,
            UIKeys.WINDOW_CLOSE_CONFIRM_MESSAGE,
            UIKeys.WINDOW_CLOSE_CONFIRM_ACTION,
            (confirmed) ->
            {
                activePanel = null;

                if (confirmed)
                {
                    confirmedExit = true;

                    Minecraft client = Minecraft.getInstance();

                    if (client != null)
                    {
                        client.stop();
                    }
                }
                else if (onDismiss != null)
                {
                    onDismiss.run();
                }
            }
        );
    }

    private static void openConfirmation(Minecraft client)
    {
        if (client.gui.screen() instanceof UIScreen uiScreen)
        {
            UIWindowCloseConfirmOverlayPanel panel = createPanel(null);

            activePanel = panel;
            UIOverlay.addOverlay(uiScreen.getMenu().context, panel, 300, 130);

            return;
        }

        Screen previousScreen = client.gui.screen();

        UIScreen.open(new UIWindowCloseMenu(previousScreen));
    }
}
