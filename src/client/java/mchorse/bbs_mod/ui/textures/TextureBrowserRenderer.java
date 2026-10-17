package mchorse.bbs_mod.ui.textures;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.dashboard.textures.UITextureEditor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector2i;

import java.util.List;

/** Browser surface, status text and hovered pixel information. */
public final class TextureBrowserRenderer
{
    private TextureBrowserRenderer()
    {}

    public static void renderBackground(UITextureBrowser browser, UIContext context)
    {
        /* 1. Base Aurora Surface / Background (managed by BBSSettings) */
        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, browser.area);
        }
        else
        {
            browser.area.render(context.batcher, BBSSettings.surfaceDark());
        }



        if (!browser.isCurrentTabEditor())
        {
            /* 2. Sidebars subtle column tint & divider lines */
            int sidebarWash = 0x22000000;
            int outline = BBSSettings.outlineFor(BBSSettings.surfaceDark());

            context.batcher.box(browser.leftSidebar.area.x, browser.leftSidebar.area.y, browser.leftSidebar.area.ex(), browser.leftSidebar.area.ey(), sidebarWash);
            context.batcher.box(browser.rightSidebar.area.x, browser.rightSidebar.area.y, browser.rightSidebar.area.ex(), browser.rightSidebar.area.ey(), sidebarWash);

            context.batcher.box(browser.leftSidebar.area.ex() - 1, browser.leftSidebar.area.y, browser.leftSidebar.area.ex(), browser.leftSidebar.area.ey(), outline);
            context.batcher.box(browser.rightSidebar.area.x, browser.rightSidebar.area.y, browser.rightSidebar.area.x + 1, browser.rightSidebar.area.ey(), outline);

            /* 3. Top nav toolbar background & border */
            int navBg = 0x1e000000;
            context.batcher.box(browser.topBar.area.x, browser.topBar.area.y, browser.topBar.area.ex(), browser.topBar.area.ey(), navBg);
            context.batcher.box(browser.topBar.area.x, browser.topBar.area.ey() - 1, browser.topBar.area.ex(), browser.topBar.area.ey(), outline);

            /* 4. Bottom status bar background & border */
            int statusBg = 0x28000000;
            context.batcher.box(browser.area.x, browser.area.ey() - UITextureBrowser.STATUS_BAR_H, browser.area.ex(), browser.area.ey(), statusBg);
            context.batcher.box(browser.area.x, browser.area.ey() - UITextureBrowser.STATUS_BAR_H, browser.area.ex(), browser.area.ey() - UITextureBrowser.STATUS_BAR_H + 1, outline);

            /* Status bar along the bottom */
            FontRenderer font = context.batcher.getFont();
            int statusY = browser.area.ey() - UITextureBrowser.STATUS_BAR_H + (UITextureBrowser.STATUS_BAR_H - font.getHeight()) / 2 + 1;
            int statusX = browser.area.x + 8;
            String countStr = UIKeys.TEXTURES_BROWSER_ITEM_COUNT.format(browser.getEntries().size()).get();
            List<TextureEntry> sel = browser.grid.getSelected();

            if (!sel.isEmpty())
            {
                countStr += " | " + UIKeys.TEXTURES_BROWSER_SELECTION_COUNT.format(sel.size()).get();

                if (sel.size() == 1)
                {
                    countStr += " (" + sel.get(0).name() + ")";
                }
            }

            context.batcher.textShadow(countStr, statusX, statusY, Colors.LIGHTER_GRAY);
        }

    }

    public static void renderForeground(UITextureBrowser browser, UIContext context)
    {


        if (browser.isCurrentTabEditor())
        {
            UITextureEditor editor = browser.getCurrentEditor();

            if (editor != null && editor.area.isInside(context) && editor.getPixels() != null)
            {
                Vector2i pixel = editor.getHoverPixel(context.mouseX, context.mouseY);
                Color color = editor.getPixels().getColor(pixel.x, pixel.y);

                int r = 0;
                int g = 0;
                int b = 0;
                int a = 0;

                if (color != null)
                {
                    r = (int) Math.floor(color.r * 255);
                    g = (int) Math.floor(color.g * 255);
                    b = (int) Math.floor(color.b * 255);
                    a = (int) Math.floor(color.a * 255);
                }

                String[] information = {
                    editor.getPixels().width + "x" + editor.getPixels().height + " (" + pixel.x + ", " + pixel.y + ")",
                    "\u00A7cR\u00A7aG\u00A79B\u00A7rA (" + r + ", " + g + ", " + b + ", " + a + ")",
                };

                int x = browser.area.x + 10;
                int y = browser.area.ey() - context.batcher.getFont().getHeight() - 10 - (information.length - 1) * 14;

                for (String line : information)
                {
                    context.batcher.textCard(line, x, y);

                    y += 14;
                }
            }
        }
    }
}
