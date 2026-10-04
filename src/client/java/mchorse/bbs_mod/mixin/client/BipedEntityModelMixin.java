package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;

import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Restricts extra item poses to the unspawned BBS animation proxy. */
@Mixin(BipedEntityModel.class)
public class BipedEntityModelMixin
{
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void preparePlayerItemPose(LivingEntity entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo info)
    {
        if (entity instanceof PlayerAnimationEntity player)
        {
            player.prepareItemPose((BipedEntityModel<?>) (Object) this);
        }
    }

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void applyPlayerItemPose(LivingEntity entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo info)
    {
        if (entity instanceof PlayerAnimationEntity player)
        {
            player.applyItemPose((BipedEntityModel<?>) (Object) this, age);
        }
    }
}
