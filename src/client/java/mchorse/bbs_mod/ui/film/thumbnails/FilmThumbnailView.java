package mchorse.bbs_mod.ui.film.thumbnails;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.joml.Vectors;

import org.joml.Vector2i;

import java.util.function.Supplier;

/** Shared aspect-preserving image presentation for film properties and browser tiles. */
public final class FilmThumbnailView extends UIElement
{
    private final Supplier<Texture> image;

    public FilmThumbnailView(Supplier<Texture> image)
    {
        this.image = image;
    }

    @Override
    public void render(UIContext context)
    {
        Texture texture = this.image.get();
        if (texture != null && this.area.w > 0 && this.area.h > 0)
        {
            Vector2i size = Vectors.resize(texture.width / (float) texture.height, this.area.w, this.area.h);
            this.area.render(context.batcher, 0xFF000000);
            context.batcher.texturedBox(texture, Colors.WHITE,
                this.area.x + (this.area.w - size.x) / 2, this.area.y + (this.area.h - size.y) / 2,
                size.x, size.y, 0, 0, texture.width, texture.height);
        }
        super.render(context);
    }
}
