package mchorse.bbs_mod.api.compat;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;
import java.util.Optional;

/** Common Minecraft adapter. Synthetic replay entities may have no underlying vanilla entity. */
public class VanillaAccess
{
    public static IEntity wrap(Entity entity)
    {
        return new MCEntity(Objects.requireNonNull(entity, "Entity"));
    }

    public static Optional<Entity> unwrap(IEntity entity)
    {
        return entity instanceof MCEntity wrapper ? Optional.of(wrapper.getMcEntity()) : Optional.empty();
    }

    public static Optional<LivingEntity> living(IEntity entity)
    {
        return unwrap(entity).filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast);
    }

    public static ItemStack activeItem(IEntity entity)
    {
        return living(entity).map(living -> living.getUseItem().copy()).orElse(ItemStack.EMPTY);
    }

    public static int itemUseTicks(IEntity entity)
    {
        return living(entity).map(LivingEntity::getTicksUsingItem).orElse(0);
    }
}
