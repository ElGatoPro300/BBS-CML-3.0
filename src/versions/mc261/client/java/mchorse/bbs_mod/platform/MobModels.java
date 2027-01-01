package mchorse.bbs_mod.platform;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.animal.chicken.ChickenModel;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;

/** How the models of the mobs are put together in this version of the game. */
public final class MobModels
{
    private MobModels()
    {}

    /** @return whether all its parts hung from a root that is a part as well, before every model did */
    public static boolean hasRoot(EntityModel<?> model)
    {
        return !(model instanceof HumanoidModel) && !(model instanceof QuadrupedModel) && !(model instanceof ChickenModel) && !(model instanceof AbstractFelineModel);
    }

    /** @return whether a part hangs from another that it was beside in older versions: it keeps the name it had, as the films have it */
    public static boolean wasBeside(String parent, String part)
    {
        return parent.equals("head") && (part.equals("hat") || part.equals("beak") || part.equals("red_thing"));
    }

    /** The sleeve of a player hangs from its arm, and is drawn with it. */
    public static boolean hasSleeveInArm()
    {
        return true;
    }
}
