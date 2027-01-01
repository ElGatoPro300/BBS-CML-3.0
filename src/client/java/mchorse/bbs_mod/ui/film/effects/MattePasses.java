package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.texture.Texture;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/** Finds the transparency of a picture that was drawn over black and over white, and puts it over other things. Both draw over the framebuffer in use. */
public final class MattePasses implements AutoCloseable
{
    /** With a shader pack two pictures of the same place are never the same: less light than this is noise. */
    private static final float NOISE = 0.03F;
    private static final float LIGHT = 0.1F;

    private final EffectPass extract = new EffectPass("matte_extract.fsh");
    private final EffectPass compose = new EffectPass("matte_compose.fsh");

    /**
     * @param color the picture that gives the color, over black
     * @param empty the same without the film, or {@code null} when it is only black
     */
    public boolean extract(Texture black, Texture white, Texture color, Texture empty, boolean premultiplied)
    {
        if (!this.extract.begin())
        {
            return false;
        }

        this.extract.setTexture("u_black", 0, black.id);
        this.extract.setTexture("u_white", 1, white.id);
        this.extract.setTexture("u_color", 2, color.id);
        this.extract.setTexture("u_empty", 3, empty == null ? black.id : empty.id);
        this.extract.set("u_hasEmpty", empty == null ? 0F : 1F);
        this.extract.set("u_lightGate", empty == null ? 0F : NOISE, empty == null ? 0F : LIGHT);
        this.extract.set("u_premultiplied", premultiplied ? 1F : 0F);
        this.draw(this.extract, black);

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
        if (!this.compose.begin())
        {
            return;
        }

        this.compose.setTexture("u_color", 0, color.id);
        this.compose.setTexture("u_alpha", 1, alpha.id);
        this.compose.set("u_background", background, background, background);
        this.compose.set("u_checker", square);
        this.compose.set("u_premultiplied", premultiplied ? 1F : 0F);
        this.draw(this.compose, color);
    }

    private void draw(EffectPass pass, Texture first)
    {
        GlStateManager._colorMask(true, true, true, true);
        pass.draw();

        for (int unit = 2; unit < 4; unit++)
        {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        }

        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        pass.end(first);
    }

    @Override
    public void close()
    {
        this.extract.delete();
        this.compose.delete();
    }
}
