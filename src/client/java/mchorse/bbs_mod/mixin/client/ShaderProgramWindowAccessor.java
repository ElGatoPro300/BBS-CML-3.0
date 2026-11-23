package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gl.ShaderProgram;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Keeps Minecraft's existing shader binding cache consistent when restoring a render scope.
 */
@Mixin(ShaderProgram.class)
public interface ShaderProgramWindowAccessor
{
    @Accessor("activeProgram")
    static ShaderProgram bbs$getActiveProgram()
    {
        throw new AssertionError();
    }

    @Accessor("activeProgramGlRef")
    static int bbs$getActiveProgramRef()
    {
        throw new AssertionError();
    }

    @Accessor("activeProgram")
    static void bbs$setActiveProgram(ShaderProgram program)
    {
        throw new AssertionError();
    }

    @Accessor("activeProgramGlRef")
    static void bbs$setActiveProgramRef(int program)
    {
        throw new AssertionError();
    }
}
