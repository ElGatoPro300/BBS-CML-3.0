package mchorse.bbs_mod.client.rendering.soft;

import net.minecraft.client.render.Fog;

import com.mojang.blaze3d.systems.RenderSystem;

/** The immutable shader fog captured when a soft draw was submitted. */
public record SoftFogSnapshot(Fog fog)
{
    public static SoftFogSnapshot capture()
    {
        return new SoftFogSnapshot(RenderSystem.getShaderFog());
    }

    public void apply()
    {
        RenderSystem.setShaderFog(this.fog);
    }
}
