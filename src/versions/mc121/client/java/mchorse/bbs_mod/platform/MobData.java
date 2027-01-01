package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.LivingEntityAccessor;
import mchorse.bbs_mod.mixin.client.DataTrackerEntriesAccessor;
import mchorse.bbs_mod.mixin.client.EntityShadowInvoker;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** What is read of a mob to record it. */
public final class MobData
{
    private MobData()
    {}

    /** The entries of the tracked data of an entity; some can be {@code null}. */
    public static SynchedEntityData.DataItem<?>[] entries(Entity entity)
    {
        return ((DataTrackerEntriesAccessor) entity.getEntityData()).bbs$getEntries();
    }

    /** What the tracked data does not hold: the armor of the body of a mob. */
    public static ItemStack bodyArmor(Entity entity)
    {
        return entity instanceof Mob mob ? mob.getBodyArmorItem() : ItemStack.EMPTY;
    }

    public static EntityDataSerializer<?> serializer(EntityDataAccessor<?> key)
    {
        return key.serializer();
    }

    public static int id(EntityDataAccessor<?> key)
    {
        return key.id();
    }

    /** The particles of the effects an entity has. */
    public static List<ParticleOptions> swirls(LivingEntity entity, boolean ambient)
    {
        return entity.getEntityData().get(LivingEntityAccessor.bbs$getPotionSwirls());
    }

    public static float shadowRadius(Entity entity)
    {
        return ((EntityShadowInvoker) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity)).bbs$getShadowRadius(entity);
    }
}
