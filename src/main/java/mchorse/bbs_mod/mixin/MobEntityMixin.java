package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/**
 * Tell the recording players when vanilla converts a mob into another type (villager to
 * zombie villager, hoglin to zoglin...), so the mob capture can hide the old replay and
 * continue the capture with the successor.
 */
@Mixin(Mob.class)
public class MobEntityMixin
{
    @WrapMethod(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;")
    private <T extends Mob> T bbs$convert(EntityType<T> entityType, ConversionParams context, EntitySpawnReason reason, ConversionParams.AfterConversion<T> finalizer, Operation<T> original)
    {
        Mob self = (Mob) (Object) this;

        if (!(self.level() instanceof ServerLevel serverWorld))
        {
            return original.call(entityType, context, reason, finalizer);
        }

        return BBSMod.getActions().convertMob(serverWorld, self, () -> original.call(entityType, context, reason, finalizer));
    }
}
