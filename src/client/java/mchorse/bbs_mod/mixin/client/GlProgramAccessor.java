package mchorse.bbs_mod.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.Uniform;

import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;

@Mixin(GlProgram.class)
public interface GlProgramAccessor
{
    @Accessor("uniforms")
    Int2ReferenceMap<Uniform> bbs$getUniforms();

    @Invoker("<init>")
    static GlProgram bbs$create(int programId, String debugLabel)
    {
        throw new AssertionError();
    }
}
