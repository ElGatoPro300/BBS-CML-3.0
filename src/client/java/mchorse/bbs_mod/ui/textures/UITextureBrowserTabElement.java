package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Individual tab element in the texture browser tab strip (Home dashboard tab style).
 */
public class UITextureBrowserTabElement extends UIClickable<UITextureBrowserTabElement>
{
    private static final int ICON_X = 5;
    private static final int ICON_SIZE = 12;
    private static final int ICON_GAP = 6;
    private static final int TEXT_X = ICON_X + ICON_SIZE + ICON_GAP;
    private static final int TEXT_RIGHT_PAD = 6;
    private static final int IDLE_TOP_MARGIN = 2;
    private static final int CLOSE_SIZE = 7;
    private static final int CLOSE_HIT = 12;
    private static final int CLOSE_GAP = 5;
    private static final int CLOSE_ZONE = CLOSE_HIT + TEXT_RIGHT_PAD;

    public static final int ICON_IDLE = Colors.setA(Colors.WHITE, 0.6F);
    public static final int LABEL_IDLE = Colors.setA(Colors.WHITE, 0.7F);

    private final UITextureBrowser browser;
    private int index;
    private TextureTab tab;

    public UITextureBrowserTabElement(UITextureBrowser browser, int h)
    {
        super(null);

        this.browser = browser;
        this.h(h);

        this.callback = (b) -> this.browser.switchTab(this.index);

        this.context((menu) ->
        {
            menu.action(Icons.COPY, L10n.lang("bbs.ui.textures.browser.duplicate_tab"), () -> this.browser.duplicateTab(this.index));

            if (this.browser.canCloseTab())
            {
                menu.action(Icons.CLOSE, UIKeys.GENERAL_CANCEL, () -> this.browser.closeTab(this.index));
            }

            menu.action(Icons.CLOSE, UIKeys.PANELS_TABS_CONTEXT_CLOSE_OTHERS, () -> this.browser.closeOtherTabs(this.index));
            menu.action(Icons.ARROW_LEFT, UIKeys.PANELS_TABS_CONTEXT_CLOSE_LEFT, () -> this.browser.closeTabsLeft(this.index));
            menu.action(Icons.ARROW_RIGHT, UIKeys.PANELS_TABS_CONTEXT_CLOSE_RIGHT, () -> this.browser.closeTabsRight(this.index));
        });
    }

    public static void renderIdleGradient(UIContext context, Area area, boolean hover)
    {
        int top = hover ? 0x35ffffff : 0x22ffffff;
        int bottom = hover ? 0x14ffffff : 0x0affffff;

        context.batcher.gradientVBox(area.x, area.y + IDLE_TOP_MARGIN, area.ex(), area.ey(), top, bottom);
    }

    public static int measureWidth(FontRenderer font, String title)
    {
        return TEXT_X + font.getWidth(title) + CLOSE_ZONE + 4;
    }

    public void setTab(int index, TextureTab tab)
    {
        this.index = index;
        this.tab = tab;
    }

    public int getIndex()
    {
        return this.index;
    }

    public TextureTab getTab()
    {
        return this.tab;
    }

    private boolean canClose()
    {
        return this.browser.canCloseTab() || (this.tab != null && this.tab.isEditor());
    }

    private int getCloseX()
    {
        return this.area.ex() - CLOSE_GAP - CLOSE_HIT;
    }

    private boolean isOverClose(UIContext context)
    {
        int x = this.getCloseX();
        int y = this.area.my() - CLOSE_HIT / 2;

        return context.mouseX >= x && context.mouseX < x + CLOSE_HIT
            && context.mouseY >= y && context.mouseY < y + CLOSE_HIT;
    }

    private void renderClose(UIContext context, int color)
    {
        int x = this.getCloseX() + (CLOSE_HIT - CLOSE_SIZE) / 2;
        int y = this.area.my() - CLOSE_SIZE / 2;

        for (int i = 0; i < CLOSE_SIZE; i++)
        {
            int mirror = CLOSE_SIZE - 1 - i;

            context.batcher.box(x + i, y + i, x + i + 1, y + i + 1, color);

            if (mirror != i)
            {
                context.batcher.box(x + mirror, y + i, x + mirror + 1, y + i + 1, color);
            }
        }
    }

    @Override
    protected UITextureBrowserTabElement get()
    {
        return this;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        if (this.area.isInside(context))
        {
            boolean middleClick = context.mouseButton == 2;
            boolean clickClose = context.mouseButton == 0 && this.canClose() && this.isOverClose(context);

            if ((middleClick || clickClose) && this.canClose())
            {
                this.browser.closeTab(this.index);

                return true;
            }
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        if (this.tab == null)
        {
            return;
        }

        boolean active = this.index == this.browser.getCurrentTabIndex();
        boolean hover = this.hover;

        int ex = this.area.ex();

        if (active)
        {
            int color = BBSSettings.primaryColor.get();

            context.batcher.box(this.area.x, this.area.ey() - 2, ex, this.area.ey(), Colors.A100 | color);
            context.batcher.gradientVBox(this.area.x, this.area.y, ex, this.area.ey() - 2, color, Colors.A75 | color);
        }
        else
        {
            renderIdleGradient(context, this.area, hover);
        }

        FontRenderer font = context.batcher.getFont();
        int availableW = this.area.w - TEXT_X - (this.canClose() ? CLOSE_ZONE : TEXT_RIGHT_PAD);
        String title = font.limitToWidth(this.tab.getTitle(), Math.max(10, availableW));
        int fg = active ? Colors.WHITE : LABEL_IDLE;

        Icon icon = this.tab.getIcon();
        context.batcher.icon(icon, fg, this.area.x + ICON_X, this.area.my(), 0F, 0.5F);
        context.batcher.text(title, this.area.x + TEXT_X, this.area.my() - font.getHeight() / 2, fg);

        if (this.canClose())
        {
            this.renderClose(context, this.isOverClose(context) ? Colors.WHITE : (active || hover ? ICON_IDLE : Colors.A50 | Colors.WHITE));
        }
    }
}
