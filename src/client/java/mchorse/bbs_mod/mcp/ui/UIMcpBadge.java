package mchorse.bbs_mod.mcp.ui;

import mchorse.bbs_mod.mcp.server.McpServerManager;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;

/** Shows in the menu bar that a program is using BBS now, and opens the list of what it did. */
public final class UIMcpBadge extends UIIcon
{
    public static final int WIDTH = 20;

    private static final long RECENT_MS = 10000L;

    public UIMcpBadge()
    {
        super(Icons.CODE, (button) -> UIOverlay.addOverlay(button.getContext(), new UIMcpActivityOverlayPanel(), 280, 220));

        this.tooltip(UIKeys.MCP_BADGE_TOOLTIP, Direction.BOTTOM);
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        return this.isShown() && super.subMouseClicked(context);
    }

    @Override
    public void render(UIContext context)
    {
        if (this.isShown())
        {
            super.render(context);
        }
    }

    private boolean isShown()
    {
        return McpServerManager.INSTANCE.getActivity().isRecent(RECENT_MS);
    }
}
