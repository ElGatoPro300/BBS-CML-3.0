package mchorse.bbs_mod.client.rendering.soft;

import net.minecraft.client.render.FogShape;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * The shader fog at the moment a soft draw was submitted. The flush happens
 * later, when the world has set other fog, so each entry restores its own.
 */
public record SoftFogSnapshot(float start, float end, float[] color, FogShape shape)
{
    public static SoftFogSnapshot capture()
    {
        return new SoftFogSnapshot(
            RenderSystem.getShaderFogStart(),
            RenderSystem.getShaderFogEnd(),
            RenderSystem.getShaderFogColor().clone(),
            RenderSystem.getShaderFogShape()
        );
    }

    public void apply()
    {
        RenderSystem.setShaderFogStart(this.start);
        RenderSystem.setShaderFogEnd(this.end);
        RenderSystem.setShaderFogColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        RenderSystem.setShaderFogShape(this.shape);
    }
}
