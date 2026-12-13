package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.ActionEntityData;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.MobForm;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;

import java.util.List;

/** Turns a world entity into the mob form that shows it in a film. */
public final class EntityFormCapture
{
    /** State that belongs to the moment, not to the look of the mob: it never goes into the form. */
    private static final List<String> STRIPPED_KEYS = List.of(
        "Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air", "OnGround",
        "Invulnerable", "PortalCooldown", "UUID",
        "HurtTime", "HurtByTimestamp", "DeathTime", "AbsorptionAmount",
        "FallFlying", "Brain", "Attributes", "ActiveEffects", "Passengers",
        "SleepingX", "SleepingY", "SleepingZ"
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

        form.mobID.set(Registries.ENTITY_TYPE.getId(target.getType()).toString());
        form.mobNBT.set(lookNbt(target));

        return form;
    }

    /** The NBT of the entity without the state of the moment. */
    public static String lookNbt(Entity target)
    {
        NbtCompound compound = ActionEntityData.capture(target);

        for (String key : STRIPPED_KEYS)
        {
            compound.remove(key);
        }

        return compound.toString();
    }
}
