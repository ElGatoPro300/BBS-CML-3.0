package mchorse.bbs_mod.mcp.server;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.mcp.tools.McpTool;
import mchorse.bbs_mod.mcp.tools.McpToolException;
import mchorse.bbs_mod.mcp.tools.McpToolRunner;
import mchorse.bbs_mod.mcp.ui.UIMcpConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;

import net.minecraft.client.MinecraftClient;

import com.google.gson.JsonObject;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Asks the user in the game about a call, one at a time. */
final class McpConfirmationPrompt implements McpToolRunner.Confirmation
{
    /** Clients commonly give up on a call after a minute */
    private static final long TIMEOUT_SECONDS = 50L;

    @Override
    public synchronized boolean ask(McpTool tool, JsonObject arguments) throws InterruptedException
    {
        CompletableFuture<Boolean> answer = new CompletableFuture<>();
        UIMcpConfirmOverlayPanel panel = ClientThreadCall.run(() -> open(tool, arguments, answer));

        try
        {
            return answer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
        catch (TimeoutException | ExecutionException exception)
        {
            return false;
        }
        finally
        {
            /* What the user presses from here on is about a call that is over */
            answer.complete(false);
            MinecraftClient.getInstance().execute(() ->
            {
                if (panel.hasParent())
                {
                    panel.close();
                }
            });
        }
    }

    private static UIMcpConfirmOverlayPanel open(McpTool tool, JsonObject arguments, CompletableFuture<Boolean> answer)
    {
        if (UIScreen.getCurrentMenu() == null)
        {
            MinecraftClient client = MinecraftClient.getInstance();

            if (client.currentScreen != null || client.world == null)
            {
                throw new McpToolException("The user has to accept this call, and BBS is not on screen: ask them to open it");
            }

            UIScreen.open(BBSModClient.getDashboard());
        }

        UIBaseMenu menu = UIScreen.getCurrentMenu();

        if (menu == null)
        {
            throw new McpToolException("The user has to accept this call, and BBS could not be opened");
        }

        UIMcpConfirmOverlayPanel panel = new UIMcpConfirmOverlayPanel(tool.name(), arguments, answer::complete);

        UIOverlay.addOverlay(menu.context, panel, 320, 240);

        return panel;
    }
}
