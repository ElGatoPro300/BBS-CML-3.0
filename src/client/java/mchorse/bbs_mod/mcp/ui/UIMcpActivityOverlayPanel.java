package mchorse.bbs_mod.mcp.ui;

import mchorse.bbs_mod.mcp.server.McpServerManager;
import mchorse.bbs_mod.mcp.tools.McpActivity;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIStringList;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** The calls that programs made, the latest one first. */
public final class UIMcpActivityOverlayPanel extends UIOverlayPanel
{
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final UIStringList list = new UIStringList(null);
    private final UILabel empty = UI.label(UIKeys.MCP_ACTIVITY_EMPTY).labelAnchor(0.5F, 0.5F);

    private List<McpActivity.Entry> shown;

    public UIMcpActivityOverlayPanel()
    {
        super(UIKeys.MCP_ACTIVITY);

        this.list.relative(this.content).full(this.content);
        this.empty.relative(this.content).full(this.content);
        this.content.add(this.list, this.empty);
    }

    @Override
    public void render(UIContext context)
    {
        List<McpActivity.Entry> entries = McpServerManager.INSTANCE.getActivity().getEntries();

        if (!entries.equals(this.shown))
        {
            this.shown = entries;
            this.list.clear();
            entries.forEach((entry) -> this.list.add(TIME.format(Instant.ofEpochMilli(entry.time())) + "  " + (entry.succeeded() ? "\u00a7a" : "\u00a7c") + entry.tool()));
            this.empty.setVisible(entries.isEmpty());
        }

        super.render(context);
    }
}
