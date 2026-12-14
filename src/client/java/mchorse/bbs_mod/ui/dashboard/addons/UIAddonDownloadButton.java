package mchorse.bbs_mod.ui.dashboard.addons;

import mchorse.bbs_mod.news.AddonDownloadLink;
import mchorse.bbs_mod.news.AddonPlatform;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Platform-branded external link chip (Modrinth, CurseForge, GitHub, Discord, Web).
 * Opens the suggested URL in the user's browser; never downloads or installs files directly.
 */
final class UIAddonDownloadButton extends UIClickable<UIAddonDownloadButton>
{
    public static final int HEIGHT = 20;

    private final AddonDownloadLink link;
    private final Icon icon;

    UIAddonDownloadButton(AddonDownloadLink link)
    {
        super(null);

        this.link = link;
        this.icon = resolveIcon(link.platform());
        this.h(HEIGHT);
        this.tooltip(UIKeys.ADDONS_OPEN_LINK_TOOLTIP.format(link.displayLabel(), link.url()));
        this.callback = (button) ->
        {
            UIUtils.playClick();
            UIUtils.openWebLink(this.link.url());
        };
    }

    int preferredWidth(FontRenderer font)
    {
        int textW = font != null ? font.getWidth(this.link.displayLabel()) : this.link.displayLabel().length() * 6;

        return 26 + textW + 8;
    }

    @Override
    protected UIAddonDownloadButton get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        int brand = this.link.platform().brandColor();
        int bg = Colors.setA(brand, this.hover ? 0.30F : 0.16F);
        int border = Colors.setA(brand, this.hover ? 0.85F : 0.45F);

        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), bg);
        context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), border);

        int iconColor = this.hover ? Colors.WHITE : brand;
        int textColor = Colors.WHITE;
        FontRenderer font = context.batcher.getFont();
        String label = font.limitToWidth(this.link.displayLabel(), Math.max(10, this.area.w - 28));

        context.batcher.icon(this.icon, iconColor, this.area.x + 12, this.area.my(), 0.5F, 0.5F);
        context.batcher.textShadow(label, this.area.x + 24, this.area.my() - font.getHeight() / 2, textColor);
    }

    private static Icon resolveIcon(AddonPlatform platform)
    {
        return switch (platform)
        {
            case MODRINTH, CURSEFORGE -> Icons.DOWNLOAD;
            case GITHUB -> Icons.LINK;
            case DISCORD -> Icons.DISCORD;
            case WEBSITE -> Icons.GLOBE;
        };
    }
}
