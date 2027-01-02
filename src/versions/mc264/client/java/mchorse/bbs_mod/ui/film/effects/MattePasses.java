package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.texture.Texture;

/** Finds the transparency of a picture that was drawn over black and over white, and puts it over other things. Both draw over the framebuffer in use. */
public final class MattePasses
{
    /** With a shader pack two pictures of the same place are never the same: less light than this is noise. */
    private static final float NOISE = 0.03F;
    private static final float LIGHT = 0.1F;

    private final EffectPass extract = new EffectPass(() -> PostProcessPipelines.matteExtractPipeline, PostProcessPipelines.MATTE_EXTRACT);
    private final EffectPass compose = new EffectPass(() -> PostProcessPipelines.matteComposePipeline, PostProcessPipelines.MATTE_COMPOSE);

    /**
     * @param color the picture that gives the color, over black
     * @param empty the same without the film, or {@code null} when it is only black
     */
    public boolean extract(Texture black, Texture white, Texture color, Texture empty, boolean premultiplied)
    {
        if (!this.extract.isReady())
        {
            return false;
        }

        this.extract.setTexture(0, black.id);
        this.extract.setTexture(1, white.id);
        this.extract.setTexture(2, color.id);
        this.extract.setTexture(3, empty == null ? black.id : empty.id);
        this.extract.set("u_hasEmpty", empty == null ? 0F : 1F);
        this.extract.set("u_lightGate", empty == null ? 0F : NOISE, empty == null ? 0F : LIGHT);
        this.extract.set("u_premultiplied", premultiplied ? 1F : 0F);
        this.extract.draw();

        return true;
    }

    /** @param background how bright what is behind is, from black to white */
    public void overFlat(Texture color, Texture alpha, float background)
    {
        this.compose(color, alpha, background, 0F, false);
    }

    /** @param square the side of a square, in pixels */
    public void overChecker(Texture picture, float square, boolean premultiplied)
    {
        this.compose(picture, picture, 0F, square, premultiplied);
    }

    private void compose(Texture color, Texture alpha, float background, float square, boolean premultiplied)
    {
        if (!this.compose.isReady())
        {
            return;
        }

        this.compose.setTexture(0, color.id);
        this.compose.setTexture(1, alpha.id);
        this.compose.set("u_background", background, background, background);
        this.compose.set("u_checker", square);
        this.compose.set("u_premultiplied", premultiplied ? 1F : 0F);
        this.compose.draw();
    }
}
