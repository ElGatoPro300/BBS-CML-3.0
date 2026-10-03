package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

/**
 * Tab bar strip at the top of the texture browser (Home dashboard tab style).
 */
public class UITextureBrowserTabs extends UIElement
{
    public static final int TABS_HEIGHT = 20;
    private static final int TAB_MIN_WIDTH = 80;
    private static final int TAB_MAX_WIDTH = 160;
    private static final int TAB_GAP = 2;
    private static final int LEFT_PAD = 8;
    private static final int ADD_GAP = 4;
    private static final int RIGHT_PAD = 26;

    private final UITextureBrowser browser;
    public final UIScrollView scroll;
    public final UIIcon add;
    private final List<UITextureBrowserTabElement> elements = new ArrayList<>();

    public UITextureBrowserTabs(UITextureBrowser browser)
    {
        this.browser = browser;

        this.scroll = new UIScrollView(ScrollDirection.HORIZONTAL);
        this.scroll.scroll.scrollSpeed = 20;
        this.scroll.scroll.noScrollbar();
        this.scroll.relative(this).x(LEFT_PAD).y(0).w(1F, -(LEFT_PAD + RIGHT_PAD)).h(TABS_HEIGHT);
        this.scroll.column(0).scroll();

        this.add = new UIIcon(Icons.ADD, (b) -> this.browser.newTab())
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                if (this.hover)
                {
                    UITextureBrowserTabElement.renderIdleGradient(context, this.area, false);
                }

                super.renderSkin(context);
            }
        };
        this.add.tooltip(L10n.lang("bbs.ui.textures.browser.new_tab"), Direction.BOTTOM);
        this.add.iconColor = UITextureBrowserTabElement.ICON_IDLE;
        this.add.hoverColor = Colors.WHITE;
        this.add.wh(TABS_HEIGHT, TABS_HEIGHT);
        this.add.marginLeft(ADD_GAP);

        this.add(this.scroll);
    }

    public void sync()
    {
        double scrollPos = this.scroll.scroll.getScroll();
        List<TextureTab> tabs = this.browser.getTabs();
        int count = tabs.size();

        while (this.elements.size() < count)
        {
            this.elements.add(new UITextureBrowserTabElement(this.browser, TABS_HEIGHT));
        }

        while (this.elements.size() > count)
        {
            UITextureBrowserTabElement removed = this.elements.remove(this.elements.size() - 1);

            removed.removeFromParent();
        }

        this.scroll.removeAll();

        FontRenderer font = Batcher2D.getDefaultTextRenderer();

        for (int i = 0; i < count; i++)
        {
            TextureTab tab = tabs.get(i);
            int w = UITextureBrowserTabElement.measureWidth(font, tab.getTitle());

            w = Math.max(TAB_MIN_WIDTH, Math.min(TAB_MAX_WIDTH, w));

            UITextureBrowserTabElement element = this.elements.get(i);

            element.setTab(i, tab);
            element.wh(w, TABS_HEIGHT);
            element.marginLeft(i == 0 ? 0 : TAB_GAP);

            this.scroll.add(element);
        }

        this.scroll.add(this.add);
        this.scroll.resize();
        this.scroll.scroll.setScroll(scrollPos);
    }

    @Override
    public void render(UIContext context)
    {
        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.surfaceRecessed());
        context.batcher.box(this.area.x, this.area.ey() - 1, this.area.ex(), this.area.ey(), BBSSettings.outlineFor(BBSSettings.surfaceDark()));

        super.render(context);
    }
}
