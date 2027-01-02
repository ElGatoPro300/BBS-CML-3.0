package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.Uniform;

import java.util.List;

@Mixin(GlProgram.class)
public interface GlProgramAccessor
{
    @Accessor("uniforms")
    List<Uniform> bbs$getUniforms();

    @Invoker("<init>")
    static GlProgram bbs$create(int programId, String debugLabel)
    {
        throw new AssertionError();
    }
}
