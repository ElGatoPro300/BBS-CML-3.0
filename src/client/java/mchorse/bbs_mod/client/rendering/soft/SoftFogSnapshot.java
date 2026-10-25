package mchorse.bbs_mod.client.rendering.soft;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

/** The immutable shader fog captured when a soft draw was submitted. */
public record SoftFogSnapshot(GpuBufferSlice fog)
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
