package mchorse.bbs_mod.mcp.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.mcp.rules.McpRules;
import mchorse.bbs_mod.mcp.server.McpRulesFiles;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UITextareaOverlayPanel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/** Where the user writes the rules for the programs, for everything or for a world. Closing it saves them. */
public final class UIMcpRulesOverlayPanel extends UITextareaOverlayPanel
{
    private static final Logger LOGGER = LoggerFactory.getLogger(UIMcpRulesOverlayPanel.class);

    /** The window is already out of the screen when it saves, and an error has to be shown there */
    private final UIContext context;
    private final McpRules rules;
    private final String world;
    private final String saved;

    /** @param world the key of a world, or null for the general rules */
    public static void open(UIContext context, IKey title, String world)
    {
        McpRules rules = McpRulesFiles.create();

        try
        {
            UIOverlay.addOverlay(context, new UIMcpRulesOverlayPanel(context, title, rules, world, rules.load(world)), 360, 260);
        }
        catch (IOException exception)
        {
            fail(context, exception);
        }
    }

    private static void fail(UIContext context, IOException exception)
    {
        LOGGER.error("Could not read or save the MCP rules", exception);
        context.notifyError(UIKeys.MCP_RULES_FAILED);
    }

    private UIMcpRulesOverlayPanel(UIContext context, IKey title, McpRules rules, String world, String text)
    {
        super(title, UIKeys.MCP_RULES_MESSAGE.format(McpRules.MAX_LENGTH));

        this.context = context;
        this.rules = rules;
        this.world = world;

        this.text.wrap();
        this.text.setText(text.replace("\r", ""));
        this.saved = this.text.getText();
    }

    @Override
    public void onClose()
    {
        super.onClose();

        String text = this.text.getText();

        if (text.equals(this.saved))
        {
            return;
        }

        try
        {
            this.rules.save(this.world, text);
        }
        catch (IOException exception)
        {
            fail(this.context, exception);
        }
    }
}
