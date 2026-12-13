package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tell the recording players when vanilla converts a mob into another type (villager to
 * zombie villager, hoglin to zoglin...), so the mob capture can hide the old replay and
 * continue the capture with the successor.
 */
@Mixin(MobEntity.class)
public class MobEntityMixin
{
    @Inject(method = "convertTo(Lnet/minecraft/entity/EntityType;Z)Lnet/minecraft/entity/mob/MobEntity;", at = @At("RETURN"))
    private <T extends MobEntity> void bbs$onConvertTo(EntityType<T> entityType, boolean keepEquipment, CallbackInfoReturnable<T> info)
    {
        T converted = info.getReturnValue();
        MobEntity self = (MobEntity) (Object) this;

        if (converted == null || !(self.getWorld() instanceof ServerWorld serverWorld))
        {
            return;
        }

        if (BBSMod.getActions().hasActiveRecorders(serverWorld))
        {
            BBSMod.getActions().broadcastMobConversion(serverWorld, self.getId(), converted.getId());
        }
    }
}
