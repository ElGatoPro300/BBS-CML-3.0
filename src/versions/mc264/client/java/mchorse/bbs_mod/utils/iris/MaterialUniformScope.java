package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/** The values of the block are restored even when a material draw fails or nests another draw. */
public final class MaterialUniformScope implements AutoCloseable
{
    private final int previousActive = BBSUniforms.MODEL.getInt("bbsMaterialActive");
    private final float previousNormal = BBSUniforms.MODEL.getFloat("bbsMaterialIntensity", 0);
    private final float previousSpecular = BBSUniforms.MODEL.getFloat("bbsMaterialIntensity", 1);
    private final int previousPackActive = BBSUniforms.PACK_EFFECTS.getInt("bbsMaterialActive");
    private final float previousPackNormal = BBSUniforms.PACK_EFFECTS.getFloat("bbsMaterialIntensity", 0);
    private final float previousPackSpecular = BBSUniforms.PACK_EFFECTS.getFloat("bbsMaterialIntensity", 1);

    /** All the programs read the same ones. */
    public MaterialUniformScope(RenderPipeline program, float normal, float specular)
    {
        this(normal, specular);
    }

    public MaterialUniformScope(float normal, float specular)
    {
        float clampedNormal = Math.max(0F, normal);
        float clampedSpecular = Math.max(0F, specular);

        BBSUniforms.PACK_EFFECTS.set("bbsMaterialActive", 1);
        BBSUniforms.PACK_EFFECTS.set("bbsMaterialIntensity", clampedNormal, clampedSpecular);
        BBSUniforms.MODEL.set("bbsMaterialActive", 1);
        BBSUniforms.MODEL.set("bbsMaterialIntensity", clampedNormal, clampedSpecular);
    }

    @Override
    public void close()
    {
        BBSUniforms.PACK_EFFECTS.set("bbsMaterialActive", this.previousPackActive);
        BBSUniforms.PACK_EFFECTS.set("bbsMaterialIntensity", this.previousPackNormal, this.previousPackSpecular);
        BBSUniforms.MODEL.set("bbsMaterialActive", this.previousActive);
        BBSUniforms.MODEL.set("bbsMaterialIntensity", this.previousNormal, this.previousSpecular);
    }
}
