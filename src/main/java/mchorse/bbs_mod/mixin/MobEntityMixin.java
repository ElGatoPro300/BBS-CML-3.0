package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.conversion.EntityConversionContext;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/**
 * Tell the recording players when vanilla converts a mob into another type (villager to
 * zombie villager, hoglin to zoglin...), so the mob capture can hide the old replay and
 * continue the capture with the successor.
 */
@Mixin(MobEntity.class)
public class MobEntityMixin
{
    @WrapMethod(method = "convertTo(Lnet/minecraft/entity/EntityType;Lnet/minecraft/entity/conversion/EntityConversionContext;Lnet/minecraft/entity/SpawnReason;Lnet/minecraft/entity/conversion/EntityConversionContext$Finalizer;)Lnet/minecraft/entity/mob/MobEntity;")
    private <T extends MobEntity> T bbs$convert(EntityType<T> entityType, EntityConversionContext context, SpawnReason reason, EntityConversionContext.Finalizer<T> finalizer, Operation<T> original)
    {
        MobEntity self = (MobEntity) (Object) this;

        if (!(self.getEntityWorld() instanceof ServerWorld serverWorld))
        {
            return original.call(entityType, context, reason, finalizer);
        }

        return BBSMod.getActions().convertMob(serverWorld, self, () -> original.call(entityType, context, reason, finalizer));
    }
}
