package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/** Parts of the layers of BBS. */
public final class LayerStates
{
    private LayerStates()
    {}

    /** @param program asked each time something is drawn with the layer */
    public static RenderStateShard.ShaderStateShard program(Supplier<GpuProgram> program)
    {
        return new RenderStateShard.ShaderStateShard(() -> Programs.vanilla(program.get()));
    }

    public static RenderStateShard.TextureStateShard texture(ResourceLocation texture, boolean blur)
    {
        return new RenderStateShard.TextureStateShard(texture, blur, false);
    }
}
