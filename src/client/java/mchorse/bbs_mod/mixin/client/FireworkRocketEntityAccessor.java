package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.FireworkRocketEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Who shot a firework rocket: the game keeps it in a private field that the owner of the projectile does not always hold. */
@Mixin(FireworkRocketEntity.class)
public interface FireworkRocketEntityAccessor
{
    @Accessor("shooter")
    LivingEntity bbs$getShooter();
}
