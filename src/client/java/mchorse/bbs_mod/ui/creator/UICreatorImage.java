package mchorse.bbs_mod.ui.creator;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.api.textures.FilterMode;

/**
 * UICreatorImage — Image and texture primitive element for UI Creator.
 *
 * <p>Supports Stretch, Fit (keep aspect ratio), and Tile repeat display modes,
 * customizable ARGB tint, and pixel-art or smooth linear filtering.</p>
 */
public class UICreatorImage extends UIElement
{
    public static final int MODE_STRETCH = 0;
    public static final int MODE_FIT = 1;
    public static final int MODE_TILE = 2;

    public Link texture;
    public int color = Colors.WHITE;
    public int displayMode = MODE_STRETCH;
    public boolean pixelArt = true;

    public UICreatorImage()
    {
        super();

        this.wh(80, 80);
    }

    public UICreatorImage(Link texture)
    {
        this();

        this.texture = texture;
    }

    public void setTexture(Link texture)
    {
        this.texture = texture;
    }

    public Link getTexture()
    {
        return this.texture;
    }

    public void setDisplayMode(int mode)
    {
        this.displayMode = mode;
    }

    public int getDisplayMode()
    {
        return this.displayMode;
    }

    public static String getModeName(int mode)
    {
        switch (mode)
        {
            case MODE_FIT: return UIKeys.UI_CREATOR_IMAGE_FIT.get();
            case MODE_TILE: return UIKeys.UI_CREATOR_IMAGE_TILE.get();
            default: return UIKeys.UI_CREATOR_IMAGE_STRETCH.get();
        }
    }

    @Override
    public void render(UIContext context)
    {
        boolean rendered = false;

        if (this.texture != null && BBSModClient.getTextures().has(this.texture))
        {
            Texture tex = BBSModClient.getTextures().getTexture(this.texture);

            if (tex != null && tex != BBSModClient.getTextures().getError())
            {
                tex.bind();
                tex.setFilter(this.pixelArt ? FilterMode.NEAREST : FilterMode.LINEAR);

                int drawColor = (this.color & 0xFF000000) == 0 ? (Colors.A100 | this.color) : this.color;

                if (this.displayMode == MODE_FIT)
                {
                    float aspect = (float) tex.width / (float) Math.max(1, tex.height);
                    float rw = this.area.w;
                    float rh = rw / aspect;

                    if (rh > this.area.h)
                    {
                        rh = this.area.h;
                        rw = rh * aspect;
                    }

                    float rx = this.area.x + (this.area.w - rw) / 2F;
                    float ry = this.area.y + (this.area.h - rh) / 2F;

                    context.batcher.texturedBox(tex, drawColor, rx, ry, rw, rh, 0, 0, tex.width, tex.height, tex.width, tex.height);
                }
                else if (this.displayMode == MODE_TILE)
                {
                    context.batcher.clip(this.area, context);

                    int tw = Math.max(1, tex.width);
                    int th = Math.max(1, tex.height);

                    for (int tx = this.area.x; tx < this.area.ex(); tx += tw)
                    {
                        for (int ty = this.area.y; ty < this.area.ey(); ty += th)
                        {
                            int cw = Math.min(tw, this.area.ex() - tx);
                            int ch = Math.min(th, this.area.ey() - ty);

                            context.batcher.texturedBox(tex, drawColor, tx, ty, cw, ch, 0, 0, cw, ch, tw, th);
                        }
                    }

                    context.batcher.unclip(context);
                }
                else
                {
                    /* MODE_STRETCH default */
                    context.batcher.texturedBox(tex, drawColor, this.area.x, this.area.y, this.area.w, this.area.h, 0, 0, tex.width, tex.height, tex.width, tex.height);
                }

                rendered = true;
            }
        }

        if (!rendered)
        {
            /* Placeholder card when no texture or texture is loading */
            context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x33000000);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x55FFFFFF);
            context.batcher.icon(Icons.IMAGE, this.area.mx() - 8, this.area.my() - (this.area.h >= 30 ? 12 : 8));

            if (this.area.h >= 30)
            {
                String label = this.texture == null ? UIKeys.UI_CREATOR_NO_IMAGE.get() : this.texture.path;

                if (label.length() > 24)
                {
                    label = label.substring(0, 21) + "...";
                }

                int strWidth = context.batcher.getFont().getWidth(label);

                context.batcher.text(label, this.area.mx() - strWidth / 2, this.area.my() + 6, 0xAAFFFFFF);
            }
        }
    }
}
