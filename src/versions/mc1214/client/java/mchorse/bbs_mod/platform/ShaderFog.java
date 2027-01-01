package mchorse.bbs_mod.platform;

import net.minecraft.client.renderer.FogParameters;

import com.mojang.blaze3d.systems.RenderSystem;

/** The fog of the programs at one moment. */
public record ShaderFog(FogParameters fog)
{
    public static ShaderFog capture()
    {
        return new ShaderFog(RenderSystem.getShaderFog());
    }

    /** Leaves the next draws without fog. */
    public static void remove()
    {
        RenderSystem.setShaderFog(FogParameters.NO_FOG);
    }

    public void apply()
    {
        RenderSystem.setShaderFog(this.fog);
    }
}
