package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationEntity;
import mchorse.bbs_mod.cubic.animation.PlayerItemPose;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Restricts extra item poses to the unspawned BBS animation proxy. */
@Mixin(HumanoidModel.class)
public class BipedEntityModelMixin
{
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void preparePlayerItemPose(LivingEntity entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo info)
    {
        if (entity instanceof PlayerAnimationEntity player && player.getAnimationTarget() != null)
        {
            HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
            HumanoidModel.ArmPose[] poses = PlayerItemPose.getArmPoses(player.getAnimationTarget());

            model.rightArmPose = poses[0];
            model.leftArmPose = poses[1];
        }
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void applyPlayerItemPose(LivingEntity entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch, CallbackInfo info)
    {
        if (entity instanceof PlayerAnimationEntity player && player.getAnimationTarget() != null)
        {
            PlayerItemPose.applyConsumption((HumanoidModel<?>) (Object) this, player.getAnimationTarget(), player.getTransition(age));
        }
    }
}
