package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.platform.Entities;
import mchorse.bbs_mod.platform.EntityShadows;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;

/** The sizes the game gives a mob, for the settings of the form and the replay that show it. */
public final class MobSizes
{
    private MobSizes()
    {}

    /** Gives the custom hitbox of the form the size and eye height of the entity, without turning it on. */
    public static void fitHitbox(MobForm form, Entity entity)
    {
        EntityDimensions dimensions = entity.getDimensions(Pose.STANDING);

        if (Entities.height(dimensions) <= 0F)
        {
            return;
        }

        /* Only players crouch */
        float sneak = entity instanceof Player ? Entities.height(entity.getDimensions(Pose.CROUCHING)) / Entities.height(dimensions) : 1F;

        form.hitboxWidth.set(Entities.width(dimensions));
        form.hitboxHeight.set(Entities.height(dimensions));
        form.hitboxSneakMultiplier.set(sneak);
        form.hitboxEyeHeight.set(Entities.eyeHeight(entity, dimensions) / Entities.height(dimensions));
    }

    /** The radius of the shadow the game draws under the entity. */
    public static float shadowRadius(Entity entity)
    {
        /* The slimes (and magma cubes) only size their shadow while they are drawn */
        if (entity instanceof Slime slime)
        {
            return 0.25F * slime.getSize();
        }

        return EntityShadows.radius(entity);
    }
}
