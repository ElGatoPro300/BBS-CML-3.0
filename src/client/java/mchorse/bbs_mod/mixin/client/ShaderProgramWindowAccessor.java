package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.renderer.ShaderInstance;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Keeps Minecraft's existing shader binding cache consistent when restoring a render scope.
 */
@Mixin(ShaderInstance.class)
public interface ShaderProgramWindowAccessor
{
    @Accessor("lastAppliedShader")
    static ShaderInstance bbs$getActiveProgram()
    {
        throw new AssertionError();
    }

    @Accessor("lastProgramId")
    static int bbs$getActiveProgramRef()
    {
        throw new AssertionError();
    }

    @Accessor("lastAppliedShader")
    static void bbs$setActiveProgram(ShaderInstance program)
    {
        throw new AssertionError();
    }

    @Accessor("lastProgramId")
    static void bbs$setActiveProgramRef(int program)
    {
        throw new AssertionError();
    }
}
