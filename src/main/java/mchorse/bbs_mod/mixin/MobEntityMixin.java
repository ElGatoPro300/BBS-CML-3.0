package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ConversionParams;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tell the recording players when vanilla converts a mob into another type (villager to
 * zombie villager, hoglin to zoglin...), so the mob capture can hide the old replay and
 * continue the capture with the successor.
 */
@Mixin(Mob.class)
public class MobEntityMixin
{
    @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;", at = @At("RETURN"))
    private <T extends Mob> void bbs$onConvertTo(EntityType<T> entityType, ConversionParams context, EntitySpawnReason reason, ConversionParams.AfterConversion<T> finalizer, CallbackInfoReturnable<T> info)
    {
        T converted = info.getReturnValue();
        Mob self = (Mob) (Object) this;

        if (converted == null || !(self.level() instanceof ServerLevel serverWorld))
        {
            return;
        }

        if (BBSMod.getActions().hasActiveRecorders(serverWorld))
        {
            BBSMod.getActions().broadcastMobConversion(serverWorld, self.getId(), converted.getId());
        }
    }
}
