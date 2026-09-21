package mchorse.bbs_mod.ui.dashboard.panels.selection;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Banners;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Community banner strip: cross-fade, credit, and the glow edge under the artwork.
 */
public class SelectionBannerHost
{
    /** Author the banner credit was last built for, so it is formatted once per banner. */
    private String creditAuthor;
    private String credit;

    public void render(UIContext context, Area area)
    {
        int color1 = BBSSettings.primaryColor.get();
        int color2 = BBSSettings.secondaryColor.get();
        float fade = Banners.getFade();

        /* Under a second per transition, so the second draw is only ever momentary */
        if (fade < 1F)
        {
            this.renderImage(context, area, this.previousTexture(), 1F);
        }

        this.renderImage(context, area, this.currentTexture(), fade);

        context.batcher.box(area.x, area.y, area.w, area.h,
            Colors.A6 | color1, Colors.A6 | color2,
            Colors.A50 | color1, Colors.A50 | color2);

        String author = this.author();

        if (author != null && !author.isEmpty())
        {
            if (!author.equals(this.creditAuthor))
            {
                this.creditAuthor = author;
                this.credit = UIKeys.BANNER_CREDIT.format(author).get();
            }

            FontRenderer font = context.batcher.getFont();

            context.batcher.textCard(this.credit,
                area.ex() - SelectionLayout.CREDIT_MARGIN - font.getWidth(this.credit),
                area.ey() - SelectionLayout.CREDIT_MARGIN - font.getHeight(),
                Colors.WHITE, Colors.A75);
        }
    }

    /**
     * The banner's edge: a hairline in the primary colour and the glow falling off below
     * it. Drawn over everything the card holds rather than under it, so the glow washes
     * across the column headings and blends them into the banner instead of being cut
     * off by the first opaque surface underneath.
     */
    public void renderEdge(UIContext context, Area cardArea)
    {
        int highlight1 = BBSSettings.primaryColor.get();
        int highlight2 = BBSSettings.secondaryColor.get();
        int y = cardArea.y + SelectionLayout.BANNER_H;

        context.batcher.gradientHBox(cardArea.x, y, cardArea.ex(), y + 1, Colors.A100 | highlight1, Colors.A100 | highlight2);
        context.batcher.box(cardArea.x, y + 1, cardArea.w, SelectionLayout.GLOW_FALLOFF,
            Colors.A25 | highlight1, Colors.A25 | highlight2,
            0, 0);
    }

    private Link currentTexture()
    {
        Banners.Banner banner = Banners.get();

        return banner == null ? null : banner.link;
    }

    private Link previousTexture()
    {
        Banners.Banner banner = Banners.getPrevious();

        return banner == null ? null : banner.link;
    }

    /** Who made the artwork currently on the banner, or null to credit nobody. */
    private String author()
    {
        /* Swap the credit at the midpoint of the cross fade, whichever image is winning */
        Banners.Banner banner = Banners.getFade() < 0.5F ? Banners.getPrevious() : Banners.get();

        return banner == null ? null : banner.author;
    }

    private void renderImage(UIContext context, Area area, Link bannerLink, float alpha)
    {
        if (bannerLink == null || alpha <= 0F)
        {
            return;
        }

        Texture texture = BBSModClient.getTextures().getTexture(bannerLink);

        if (texture == null)
        {
            return;
        }

        float texW = texture.width;
        float texH = texture.height;
        float texAspect = texW / texH;
        float areaAspect = area.w / (float) area.h;

        /* Cover, not stretch: crop the axis the banner has to spare and centre the rest */
        float u1 = 0;
        float u2 = texW;
        float v1 = 0;
        float v2 = texH;

        if (areaAspect > texAspect)
        {
            float cropH = texW / areaAspect;

            v1 = (texH - cropH) * 0.5F;
            v2 = v1 + cropH;
        }
        else
        {
            float cropW = texH * areaAspect;

            u1 = (texW - cropW) * 0.5F;
            u2 = u1 + cropW;
        }

        context.batcher.texturedBox(texture, Colors.setA(Colors.WHITE, alpha),
            area.x, area.y, area.w, area.h, u1, v1, u2, v2, texture.width, texture.height);
    }
}
