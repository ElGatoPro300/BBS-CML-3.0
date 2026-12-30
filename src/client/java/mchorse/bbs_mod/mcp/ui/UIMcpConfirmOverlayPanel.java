package mchorse.bbs_mod.mcp.ui;

import mchorse.bbs_mod.mcp.tools.ToolCallText;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;

import com.google.gson.JsonObject;

import java.util.function.Consumer;

/** Shows all that a program asks for. Only its button accepts: closing the window in any other way is a no. */
public final class UIMcpConfirmOverlayPanel extends UIOverlayPanel
{
    private static final int PADDING = 10;

    /** A click that was meant for what was there before must not accept either */
    private static final long GUARD_MS = 1000L;

    private final Consumer<Boolean> callback;

    private final UIButton allow = new UIButton(UIKeys.MCP_ALLOW, (button) -> this.accept());
    private final long openTime = System.currentTimeMillis();

    private boolean accepted;

    public UIMcpConfirmOverlayPanel(String tool, JsonObject arguments, Consumer<Boolean> callback)
    {
        super(UIKeys.MCP_CONFIRM_TITLE);

        this.callback = callback;

        UIScrollView scroll = UI.scrollView(8, PADDING, new UIText(UIKeys.MCP_CONFIRM_MESSAGE.format(tool)));
        UIElement buttons = UI.row(new UIButton(UIKeys.GENERAL_CANCEL, (button) -> this.close()), this.allow);

        for (String line : ToolCallText.describe(arguments))
        {
            scroll.add(new UIText(line));
        }

        scroll.relative(this.content).w(1F).h(1F, -20 - PADDING * 2);
        buttons.relative(this.content).x(PADDING).y(1F, -20 - PADDING).w(1F, -PADDING * 2).h(20);
        this.allow.setEnabled(false);
        this.content.add(scroll, buttons);
    }

    @Override
    public void render(UIContext context)
    {
        this.allow.setEnabled(System.currentTimeMillis() - this.openTime >= GUARD_MS);

        super.render(context);
    }

    /** The window can appear while the user types: a key must not accept what they have not read */
    @Override
    public void confirm()
    {}

    @Override
    public void onClose()
    {
        super.onClose();

        this.callback.accept(this.accepted);
    }

    private void accept()
    {
        this.accepted = true;
        this.close();
    }
}
