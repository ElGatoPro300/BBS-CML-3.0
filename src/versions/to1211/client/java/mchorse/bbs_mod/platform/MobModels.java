package mchorse.bbs_mod.platform;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;

/** How the models of the mobs are put together in this version of the game. */
public final class MobModels
{
    private MobModels()
    {}

    /** @return whether all its parts hang from a root that is a part as well */
    public static boolean hasRoot(EntityModel<?> model)
    {
        return model instanceof HierarchicalModel;
    }

    /** @return whether a part hangs from another that it was beside in older versions: it keeps the name it had, as the films have it */
    public static boolean wasBeside(String parent, String part)
    {
        return false;
    }

    /** The sleeve of a player is beside its arm. */
    public static boolean hasSleeveInArm()
    {
        return false;
    }
}
