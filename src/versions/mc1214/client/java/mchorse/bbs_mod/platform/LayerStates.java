package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;

import java.util.function.Supplier;

/** Parts of the layers of BBS. */
public final class LayerStates
{
    private LayerStates()
    {}

    /** @param program asked each time something is drawn with the layer */
    public static RenderStateShard.ShaderStateShard program(Supplier<GpuProgram> program)
    {
        return new AskedProgram(program);
    }

    public static RenderStateShard.TextureStateShard texture(ResourceLocation texture, boolean blur)
    {
        return new RenderStateShard.TextureStateShard(texture, blur ? TriState.TRUE : TriState.FALSE, false);
    }

    private static final class AskedProgram extends RenderStateShard.ShaderStateShard
    {
        private final Supplier<GpuProgram> program;

        private AskedProgram(Supplier<GpuProgram> program)
        {
            this.program = program;
        }

        @Override
        public void setupRenderState()
        {
            Programs.use(this.program.get());
        }
    }
}
