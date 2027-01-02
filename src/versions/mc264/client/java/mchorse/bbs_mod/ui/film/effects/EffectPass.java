package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import java.util.Map;
import java.util.function.Supplier;

/** A shader over the whole picture, with its values. */
final class EffectPass
{
    private final Supplier<RenderPipeline> pipeline;
    private final UniformBlock block;
    private final int[] textures = new int[4];

    private static Supplier<RenderPipeline> pipelineOf(String shader)
    {
        return switch (shader)
        {
            case "pixel_sort.fsh" -> () -> PostProcessPipelines.pixelSortPipeline;
            case "scene_swirl.fsh" -> () -> PostProcessPipelines.swirlPipeline;
            default -> throw new IllegalArgumentException(shader);
        };
    }

    private static UniformBlock blockOf(String shader)
    {
        return switch (shader)
        {
            case "pixel_sort.fsh" -> PostProcessPipelines.PIXEL_SORT;
            case "scene_swirl.fsh" -> PostProcessPipelines.SWIRL;
            default -> throw new IllegalArgumentException(shader);
        };
    }

    EffectPass(Supplier<RenderPipeline> pipeline, UniformBlock block)
    {
        this.pipeline = pipeline;
        this.block = block;
    }

    /** @param shader the name of the fragment shader */
    EffectPass(String shader)
    {
        this(pipelineOf(shader), blockOf(shader));
    }

    boolean begin()
    {
        return this.isReady();
    }

    /** There is nothing to put back. */
    void end(Texture screen)
    {}

    void delete()
    {}

    /** Each texture has the place of its unit. */
    void setTexture(String name, int unit, int texture)
    {
        this.setTexture(unit, texture);
    }

    /** @return whether it can be used */
    boolean isReady()
    {
        return this.pipeline.get() != null;
    }

    void set(String name, float... values)
    {
        this.block.set(name, values);
    }

    void setInteger(String name, int value)
    {
        this.block.set(name, value);
    }

    void setColor(String name, Map<String, Integer> colors, String id, int fallback)
    {
        PostProcessShaderHelper.setColorUniform(this.block, name, colors, id, fallback);
    }

    void setTexture(int unit, int texture)
    {
        this.textures[unit] = texture;
    }

    /** Draws over the framebuffer in use. */
    void draw()
    {
        PostProcessShaderHelper.drawFullscreenPass(this.pipeline.get(), this.textures);
    }
}
