package mchorse.bbs_mod.ui.dashboard;

import mchorse.bbs_mod.storage.ClientServerFilmStorage;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.Direction;

/**
 * Discreet pill indicator in the dashboard menu bar shown only when connected to a
 * multiplayer server that does not have BBS installed (local per-server film mode).
 */
public final class UILocalServerBadge extends UIElement
{
    public static final int MAX_WIDTH = 160;

    private static final int PAD_X = 6;
    private static final int PILL_H = 12;
    private static final int BG_COLOR = 0x993B2A14;
    private static final int BORDER_COLOR = 0xCCD99B38;
    private static final int TEXT_COLOR = 0xFFFFDDA6;

    private int lastPillX;
    private int lastPillW;
    private String lastServerLabel;

    public UILocalServerBadge()
    {}

    @Override
    public void render(UIContext context)
    {
        if (!ClientServerFilmStorage.isLocalServerMode())
        {
            this.lastPillW = 0;

            return;
        }

        String label = UIKeys.MENU_LOCAL_SERVER.get();
        FontRenderer font = context.batcher.getFont();
        int textW = font.getWidth(label);
        int pillW = Math.min(this.area.w, textW + PAD_X * 2);
        int pillX = this.area.ex() - pillW;
        int pillY = this.area.my(PILL_H);

        this.lastPillX = pillX;
        this.lastPillW = pillW;

        context.batcher.box(pillX, pillY, pillX + pillW, pillY + PILL_H, BG_COLOR);
        context.batcher.outline(pillX, pillY, pillX + pillW, pillY + PILL_H, BORDER_COLOR);
        context.batcher.text(label, pillX + PAD_X, pillY + (PILL_H - font.getHeight()) / 2 + 1, TEXT_COLOR);

        if (this.isMouseOverPill(context))
        {
            String serverLabel = ClientServerFilmStorage.getDisplayServerLabel();

            if (!serverLabel.equals(this.lastServerLabel))
            {
                this.lastServerLabel = serverLabel;
                this.tooltip(UIKeys.MENU_LOCAL_SERVER_TOOLTIP.format(serverLabel), Direction.BOTTOM);
            }

            context.tooltip.set(context, this);
        }
    }

    private boolean isMouseOverPill(UIContext context)
    {
        return this.lastPillW > 0
            && context.mouseX >= this.lastPillX
            && context.mouseX < this.lastPillX + this.lastPillW
            && context.mouseY >= this.area.y
            && context.mouseY < this.area.ey();
    }
}
