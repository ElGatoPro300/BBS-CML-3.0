package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;

/** The fog of the programs at one moment. */
public record ShaderFog(float start, float end, float[] color, FogShape shape)
{
    public static ShaderFog capture()
    {
        return new ShaderFog(RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(), RenderSystem.getShaderFogColor().clone(), RenderSystem.getShaderFogShape());
    }

    /** Leaves the next draws without fog. */
    public static void remove()
    {
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
    }

    public void apply()
    {
        RenderSystem.setShaderFogStart(this.start);
        RenderSystem.setShaderFogEnd(this.end);
        RenderSystem.setShaderFogColor(this.color[0], this.color[1], this.color[2], this.color[3]);
        RenderSystem.setShaderFogShape(this.shape);
    }
}
