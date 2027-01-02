package mchorse.bbs_mod.platform;

import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;

/** The fluid that is still of the one that runs. */
public final class FluidSources
{
    private FluidSources()
    {}

    public static Fluid of(Fluid fluid)
    {
        return fluid instanceof FlowingFluid flowing ? flowing.getSource() : fluid;
    }
}
