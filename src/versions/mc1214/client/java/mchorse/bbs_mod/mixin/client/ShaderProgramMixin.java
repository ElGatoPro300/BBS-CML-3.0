package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.GpuUniform;

import net.minecraft.client.renderer.CompiledShaderProgram;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.mojang.blaze3d.shaders.Uniform;

/** The programs of the game, as the shared code knows them. */
@Mixin(CompiledShaderProgram.class)
public abstract class ShaderProgramMixin implements GpuProgram
{
    @Shadow
    public abstract int getProgramId();

    @Shadow
    public abstract Uniform getUniform(String name);

    @Shadow
    public abstract void apply();

    @Shadow
    public abstract void clear();

    @Override
    public int bbs$id()
    {
        return this.getProgramId();
    }

    @Override
    public GpuUniform bbs$uniform(String name)
    {
        return GpuUniform.of(this.getUniform(name));
    }

    @Override
    public void bbs$bind()
    {
        this.apply();
    }

    @Override
    public void bbs$unbind()
    {
        this.clear();
    }
}
