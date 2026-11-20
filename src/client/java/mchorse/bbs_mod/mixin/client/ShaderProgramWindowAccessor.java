package mchorse.bbs_mod.mixin.client;

import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Keeps Minecraft's existing shader binding cache consistent when restoring a render scope.
 */
@Mixin(GlProgram.class)
public interface ShaderProgramWindowAccessor
{
    @Accessor("activeProgram")
    static GlProgram bbs$getActiveProgram()
    {
        throw new AssertionError();
    }

    @Accessor("activeProgramGlRef")
    static int bbs$getActiveProgramRef()
    {
        throw new AssertionError();
    }

    @Accessor("activeProgram")
    static void bbs$setActiveProgram(GlProgram program)
    {
        throw new AssertionError();
    }

    @Accessor("activeProgramGlRef")
    static void bbs$setActiveProgramRef(int program)
    {
        throw new AssertionError();
    }
}
