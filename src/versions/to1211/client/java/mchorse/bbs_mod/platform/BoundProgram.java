package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.ShaderProgramWindowAccessor;

import net.minecraft.client.renderer.ShaderInstance;

/** The program the game thinks that is bound, to put it back after drawing with others. */
public final class BoundProgram implements AutoCloseable
{
    private final ShaderInstance shader = ShaderProgramWindowAccessor.bbs$getActiveProgram();
    private final int id = ShaderProgramWindowAccessor.bbs$getActiveProgramRef();

    @Override
    public void close()
    {
        ShaderProgramWindowAccessor.bbs$setActiveProgram(this.shader);
        ShaderProgramWindowAccessor.bbs$setActiveProgramRef(this.id);
    }
}
