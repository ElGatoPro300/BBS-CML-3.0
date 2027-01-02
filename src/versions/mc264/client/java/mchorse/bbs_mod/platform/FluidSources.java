package mchorse.bbs_mod.platform;

import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/** The fluid that is still of the one that runs. */
public final class FluidSources
{
    private FluidSources()
    {}

    public static Fluid of(Fluid fluid)
    {
        if (fluid instanceof FlowingFluid flowing)
        {
            FluidState source = flowing.getSource();

            return source.isEmpty() ? fluid : source.getType();
        }

        return fluid;
    }
}
