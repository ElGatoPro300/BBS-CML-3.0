package mchorse.bbs_mod.mcp.ui;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.api.client.events.SettingsPanelEvents;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.mcp.server.McpRulesFiles;
import mchorse.bbs_mod.mcp.server.McpServerManager;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;

/** What the MCP section of the settings has besides its options: the state of the server and the setup of a client. */
public final class McpSettingsUi
{
    public static final String CATEGORY = "mcp";

    public static void register()
    {
        SettingsPanelEvents.AFTER_OPTIONS.register((options) ->
        {
            if (options.settings().getId().equals(BBSMod.MOD_ID) && options.category().getId().equals(CATEGORY))
            {
                UIButton copy = new UIButton(UIKeys.MCP_COPY_SETUP, (button) -> copySetup(button.getContext()));
                UIButton token = new UIButton(UIKeys.MCP_NEW_TOKEN, (button) -> askForNewToken(button.getContext()));

                copy.tooltip(UIKeys.MCP_COPY_SETUP_TOOLTIP);
                token.tooltip(UIKeys.MCP_NEW_TOKEN_TOOLTIP);
                options.options().add(new UIText(() -> describeState().get()).updates().marginTop(8));
                options.options().add(UI.row(copy, token).marginTop(8));
                options.options().add(createRules().marginTop(4));
                options.options().add(new UIButton(UIKeys.MCP_ACTIVITY, (button) ->
                    UIOverlay.addOverlay(button.getContext(), new UIMcpActivityOverlayPanel(), 280, 220)).marginTop(4));
            }
        });
    }

    private static UIElement createRules()
    {
        UIButton general = new UIButton(UIKeys.MCP_RULES, (button) -> UIMcpRulesOverlayPanel.open(button.getContext(), UIKeys.MCP_RULES, null));
        String key = McpRulesFiles.getWorld();
        UIButton world = new UIButton(UIKeys.MCP_RULES_WORLD, (button) -> UIMcpRulesOverlayPanel.open(button.getContext(), UIKeys.MCP_RULES_WORLD, key));

        world.setEnabled(key != null);

        return UI.row(general, world);
    }

    private static IKey describeState()
    {
        McpServerManager manager = McpServerManager.INSTANCE;

        return switch (manager.getState())
        {
            case OFF -> UIKeys.MCP_STATE_OFF;
            case RUNNING -> UIKeys.MCP_STATE_RUNNING.format(manager.getUrl());
            case PORT_BUSY -> UIKeys.MCP_STATE_PORT_BUSY;
            case FAILED -> UIKeys.MCP_STATE_FAILED;
        };
    }

    private static void copySetup(UIContext context)
    {
        String setup = McpServerManager.INSTANCE.createSetup();

        if (setup == null)
        {
            context.notifyError(UIKeys.MCP_STATE_FAILED);

            return;
        }

        Window.setClipboard(setup);
        context.notifySuccess(UIKeys.MCP_SETUP_COPIED);
    }

    private static void askForNewToken(UIContext context)
    {
        UIOverlay.addOverlay(context, new UIConfirmOverlayPanel(UIKeys.MCP_NEW_TOKEN, UIKeys.MCP_NEW_TOKEN_TOOLTIP, (confirmed) ->
        {
            if (!confirmed)
            {
                return;
            }

            if (McpServerManager.INSTANCE.regenerateToken())
            {
                context.notifySuccess(UIKeys.MCP_TOKEN_CHANGED);
            }
            else
            {
                context.notifyError(UIKeys.MCP_STATE_FAILED);
            }
        }));
    }

    private McpSettingsUi()
    {}
}
