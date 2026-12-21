package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.news.AboutEntry;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.listing.ListingChrome;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.UIProgressBarRenderer;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.api.textures.FilterMode;

import java.util.Locale;

/** Clickable banner card backed by NewsService's bounded remote image cache. */
public final class UIAboutBannerCard extends UIClickable<UIAboutBannerCard>
{
    public static final int BANNER_H = 72;
    public static final int FOOTER_H = 22;
    public static final int CARD_H = BANNER_H + FOOTER_H;

    private final NewsService service;
    private final AboutEntry entry;
    private final Icon platformIcon;

    public static Icon getIconForLink(String link)
    {
        if (link == null || link.isEmpty() || "...".equals(link))
        {
            return Icons.NONE;
        }

        String lower = link.toLowerCase(Locale.ROOT);

        if (lower.contains("discord.gg") || lower.contains("discord.com"))
        {
            return Icons.DISCORD;
        }
        else if (lower.contains("space.bilibili.com") || lower.contains("bilibili.com"))
        {
            return Icons.BILIBILI;
        }
        else if (lower.contains("douyin.com") || lower.contains("tiktok.com"))
        {
            return Icons.TIKTOK;
        }
        else if (lower.contains("youtube.com") || lower.contains("youtu.be"))
        {
            return Icons.YOUTUBE;
        }
        else if (lower.contains("twitter.com") || lower.contains("x.com"))
        {
            return Icons.TWITTER;
        }
        else if (lower.contains("twitch.tv") || lower.contains("twitch.com"))
        {
            return Icons.TWITCH;
        }

        return Icons.LINK;
    }

    public UIAboutBannerCard(NewsService service, AboutEntry entry)
    {
        super(null);

        this.service = service;
        this.entry = entry;
        this.platformIcon = getIconForLink(entry.link());
        this.h(CARD_H);

        this.callback = (button) ->
        {
            if (this.entry.hasLink())
            {
                UIUtils.openWebLink(this.entry.link());
            }
        };

        if (this.entry.hasRole() && this.entry.hasLink())
        {
            this.tooltip(IKey.constant(this.entry.role() + "\n" + this.entry.link()));
        }
        else if (this.entry.hasLink())
        {
            this.tooltip(IKey.constant(this.entry.link()));
        }
        else if (this.entry.hasRole())
        {
            this.tooltip(IKey.constant(this.entry.role()));
        }
    }

    @Override
    protected UIAboutBannerCard get()
    {
        return this;
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        int bx = this.area.x;
        int by = this.area.y;
        int bw = this.area.w;

        ListingChrome.paintHomeWash(context, bx, by, bx + bw, by + CARD_H,
            this.hover ? BBSSettings.neutralLight() : BBSSettings.neutralDarkest());

        this.renderBannerImage(context, bx, by, bw);

        /* Subtle bottom vignette so the banner transitions cleanly into the footer. */
        context.batcher.gradientVBox(bx, by + BANNER_H - 18, bx + bw, by + BANNER_H, 0x00000000, 0x88000000);

        if (this.hover)
        {
            context.batcher.box(bx, by, bx + bw, by + BANNER_H, Colors.setA(Colors.WHITE, 0.08F));
        }

        this.renderFooter(context, bx, by + BANNER_H, bw);

        int border = this.hover
            ? BBSSettings.primaryColor(Colors.A100)
            : BBSSettings.outlineFor(BBSSettings.neutralDarkest());

        context.batcher.outline(bx, by, bx + bw, by + CARD_H, border);
    }

    private void renderBannerImage(UIContext context, int bx, int by, int bw)
    {
        Link link = null;
        Texture texture = null;

        if (this.entry.hasBanner())
        {
            link = this.service.aboutImage(this.entry.banner(), this.entry.name());

            if (link != null)
            {
                texture = BBSModClient.getTextures().getTextureAsync(link, FilterMode.LINEAR);
            }
        }

        if (texture != null && texture.width > 0 && texture.height > 0)
        {
            float tw = texture.width;
            float th = texture.height;
            float texAR = tw / th;
            float boxAR = (float) bw / BANNER_H;
            float u1;
            float v1;
            float u2;
            float v2;

            if (texAR > boxAR)
            {
                float visibleW = th * boxAR;
                float offset = (tw - visibleW) / 2F;

                u1 = offset;
                v1 = 0F;
                u2 = offset + visibleW;
                v2 = th;
            }
            else
            {
                float visibleH = tw / boxAR;
                float offset = (th - visibleH) / 2F;

                u1 = 0F;
                v1 = offset;
                u2 = tw;
                v2 = offset + visibleH;
            }

            context.batcher.texturedBox(texture, Colors.WHITE, bx, by, bw, BANNER_H, u1, v1, u2, v2);
        }
        else
        {
            float hue = Math.abs(this.entry.name().hashCode() % 360) / 360F;
            int top = Colors.HSVtoRGB(hue, 0.55F, 0.58F).getARGBColor() | Colors.A100;
            int bottom = Colors.mulRGB(top, 0.45F) | Colors.A100;
            Icon watermark = this.platformIcon == Icons.NONE ? Icons.USER : this.platformIcon;

            context.batcher.gradientVBox(bx, by, bx + bw, by + BANNER_H, top, bottom);
            context.batcher.icon(watermark, Colors.setA(Colors.WHITE, 0.25F),
                bx + bw / 2F, by + BANNER_H / 2F, 0.5F, 0.5F);

            boolean downloading = this.entry.hasBanner() && this.service.isAboutImageDownloading(this.entry.banner());
            boolean loadingGpu = link != null && BBSModClient.getTextures().isTextureLoading(link);

            if ((downloading || loadingGpu) && bw > 36)
            {
                FontRenderer font = context.batcher.getFont();
                String statusText = font.limitToWidth((downloading
                    ? UIKeys.NEWS_STATUS_DOWNLOADING
                    : UIKeys.NEWS_STATUS_LOADING).get(), bw - 16);

                context.batcher.text(statusText, bx + 8, by + BANNER_H - 18, 0xCCFFFFFF, true);
                UIProgressBarRenderer.render(context, bx + 8, by + BANNER_H - 7, bw - 16, 4, -1F);
            }
        }
    }

    private void renderFooter(UIContext context, int bx, int stripY, int bw)
    {
        context.batcher.box(bx, stripY, bx + bw, stripY + FOOTER_H, this.hover ? 0xEE1D1D28 : 0xEE14141C);
        context.batcher.box(bx, stripY, bx + bw, stripY + 1, Colors.setA(Colors.WHITE, 0.08F));

        FontRenderer font = context.batcher.getFont();
        int reserve = this.platformIcon == Icons.NONE ? 10 : 24;
        String name = font.limitToWidth(this.entry.name(), Math.max(8, bw - reserve));
        int textY = stripY + (FOOTER_H - font.getHeight()) / 2 + 1;

        context.batcher.textShadow(name, bx + 6, textY, Colors.WHITE);

        if (this.platformIcon != Icons.NONE)
        {
            int iconColor = this.hover ? Colors.WHITE : Colors.LIGHTER_GRAY;

            context.batcher.icon(this.platformIcon, iconColor, bx + bw - 12, stripY + FOOTER_H / 2F, 0.5F, 0.5F);
        }
    }
}
