package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.GameRendererAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.fog.FogRenderer;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderSystem;

/** The fog the programs read, kept to put it back after a draw without it. */
public record ShaderFog(GpuBufferSlice fog)
{
    public static ShaderFog capture()
    {
        return new ShaderFog(RenderSystem.getShaderFog());
    }

    public static void remove()
    {
        RenderSystem.setShaderFog(((GameRendererAccessor) Minecraft.getInstance().gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));
    }

    public void apply()
    {
        RenderSystem.setShaderFog(this.fog);
    }
}
