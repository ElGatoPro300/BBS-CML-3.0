package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;

/** The programs of the game, seen as the ones the drawing asks for. */
@Mixin(GlProgram.class)
public abstract class GlProgramMixin implements GpuProgram
{
    @Shadow
    public abstract int getProgramId();

    @Override
    public int bbs$id()
    {
        return this.getProgramId();
    }

    @Override
    public GpuUniform bbs$uniform(String name)
    {
        return GpuUniform.of((GlProgram) (Object) this, name);
    }

    @Override
    public void bbs$bind()
    {
        GlStateManager._glUseProgram(this.getProgramId());
    }

    @Override
    public void bbs$unbind()
    {
        GlStateManager._glUseProgram(0);
    }
}
