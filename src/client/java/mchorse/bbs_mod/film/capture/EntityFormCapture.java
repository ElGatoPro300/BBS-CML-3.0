package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;
import mchorse.bbs_mod.forms.renderers.mob.MobSaddle;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

import java.util.List;

/** Turns a world entity into the mob form that shows it in a film. */
public final class EntityFormCapture
{
    /**
     * State that belongs to the moment, not to the look of the mob: it never goes into the form. The UUID is not on
     * the list: it picks the variant of the mods that choose one by it, so the render entity keeps the one captured.
     */
    private static final List<String> STRIPPED_KEYS = List.of(
        "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround",
        "Invulnerable", "PortalCooldown",
        "HurtTime", "HurtByTimestamp", "DeathTime", "AbsorptionAmount",
        "Brain", "Attributes", "ActiveEffects", "Passengers"
    );

    private EntityFormCapture()
    {}

    /** The form of an entity, or null when its type has no registry key. */
    public static Form capture(Entity target)
    {
        if (target == null)
        {
            return null;
        }

        MobForm form = new MobForm();

        form.mobID.set(BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).toString());
        form.mobNBT.set(lookNbt(target));

        return form;
    }

    /** The NBT of the entity without the state of the moment. */
    public static String lookNbt(Entity target)
    {
        CompoundTag compound = ActionEntityData.capture(target);

        MobSaddle.write(target, compound);

        for (String key : STRIPPED_KEYS)
        {
            compound.remove(key);
        }

        return compound.toString();
    }
}
