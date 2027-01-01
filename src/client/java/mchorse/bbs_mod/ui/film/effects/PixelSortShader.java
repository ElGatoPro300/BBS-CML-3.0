package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.camera.clips.effects.EffectsParameters;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import java.util.function.Supplier;

/** Puts the pixels of a row or a column in order: a pixel goes as far as there are steps. */
final class PixelSortShader
{
    private static final int LEFT = 1;
    private static final int DOWN = 2;

    private final EffectPass pass = new EffectPass("pixel_sort.fsh");
    /** Each step reads one and writes the other. */
    private final Framebuffer[] pictures = new Framebuffer[2];

    private static float get(Map<String, Double> values, String id)
    {
        return values.getOrDefault(id, EffectsParameters.neutral(id)).floatValue();
    }

    void apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        float strength = get(values, EffectsClip.SORT_STRENGTH);

        if (strength <= 0.0001F)
        {
            return;
        }

        Texture screen = screenCapture.get();

        this.resize(screen.width, screen.height);

        if (!this.pass.begin())
        {
            return;
        }

        int steps = Math.max(1, Math.round(get(values, EffectsClip.SORT_LENGTH) * PictureScale.get(values, "sort", screen.height)));
        int direction = Math.round(get(values, EffectsClip.SORT_DIRECTION));
        boolean vertical = direction >= DOWN;

        this.pass.set("u_range", get(values, EffectsClip.SORT_LOW), get(values, EffectsClip.SORT_HIGH));
        this.pass.setInteger("u_vertical", vertical ? 1 : 0);
        /* The rows of the picture go up */
        this.pass.setInteger("u_reverse", direction == LEFT || direction == DOWN ? 1 : 0);
        this.pass.setInteger("u_mode", Math.round(get(values, EffectsClip.SORT_MODE)));
        this.pass.setInteger("u_invert", get(values, EffectsClip.SORT_INVERT) >= 0.5F ? 1 : 0);
        this.pass.set("u_strength", -1F);
        this.pass.setTexture("u_original", 1, screen.id);

        int source = screen.id;

        for (int i = 0; i < steps; i++)
        {
            Framebuffer target = this.pictures[i & 1];

            target.apply();
            this.pass.setTexture("u_sampler", 0, source);
            this.pass.setInteger("u_step", i & 1);
            this.pass.draw();
            source = target.getMainTexture().id;
        }

        RenderBackend.bindFramebuffer(Minecraft.getInstance().getMainRenderTarget());
        this.pass.setTexture("u_sampler", 0, source);
        this.pass.set("u_strength", strength);
        this.pass.draw();
        this.pass.end(screen);
    }

    private void resize(int width, int height)
    {
        Framebuffer old = this.pictures[0];

        if (old != null && old.getMainTexture().width == width && old.getMainTexture().height == height)
        {
            return;
        }

        this.deletePictures();

        for (int i = 0; i < this.pictures.length; i++)
        {
            Framebuffer picture = new Framebuffer().deleteTextures();

            picture.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_U8, GL11.GL_NEAREST), GL30.GL_COLOR_ATTACHMENT0);
            picture.unbind();
            this.pictures[i] = picture;
        }
    }

    private void deletePictures()
    {
        for (int i = 0; i < this.pictures.length; i++)
        {
            if (this.pictures[i] != null)
            {
                this.pictures[i].delete();
                this.pictures[i] = null;
            }
        }
    }

    void delete()
    {
        this.pass.delete();
        this.deletePictures();
    }
}
