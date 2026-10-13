package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.structure.ModelBlockSolidCollisions;
import mchorse.bbs_mod.morphing.IMorphProvider;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin
{
    @Inject(method = "actuallyHurt", at = @At("HEAD"))
    public void onApplyDamage(ServerLevel world, DamageSource source, float amount, CallbackInfo info)
    {
        Entity attacker = source.getEntity();
        BBSMod.getActions().changedEntity((Entity) (Object) this);

        if (source.isDirect() && attacker != null && attacker.getClass() == ServerPlayer.class)
        {
            BBSMod.getActions().addAction((ServerPlayer) attacker, () ->
            {
                AttackActionClip clip = new AttackActionClip();

                clip.damage.set(amount);
                clip.target.capture((Entity) (Object) this);

                return clip;
            });
        }
    }

    /**
     * LivingEntity overrides Entity#getStepHeight(), so the boost must live here
     * so players receive the higher step for short solid hitboxes (slabs/steps).
     */
    @Inject(method = "maxUpStep", at = @At("RETURN"), cancellable = true)
    private void bbs$boostSolidHitboxStepHeight(CallbackInfoReturnable<Float> info)
    {
        Entity entity = (Entity) (Object) this;
        float boosted = ModelBlockSolidCollisions.boostStepHeight(entity, info.getReturnValueF());

        if (boosted > info.getReturnValueF())
        {
            info.setReturnValue(boosted);
        }
    }

    @Inject(method = "getDefaultDimensions", at = @At("RETURN"), cancellable = true)
    public void onGetBaseDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> info)
    {
        if (this instanceof IMorphProvider provider)
        {
            Form form = provider.getMorph().getForm();

            if (form != null && form.hitbox.get())
            {
                LivingEntity entity = (LivingEntity) (Object) this;
                EntityDimensions dimensions = info.getReturnValue();
                float height = form.hitboxHeight.get() * (entity.isShiftKeyDown() ? form.hitboxSneakMultiplier.get() : 1F);
                /* 1.21+ stores eye height on EntityDimensions; Camera/F3+B use standingEyeHeight
                 * from dimensions.eyeHeight(), not Entity.getEyeHeight(pose). fixed/changing()
                 * only bake the default (~0.85 * height), so form.hitboxEyeHeight must be applied. */
                float eyeHeight = form.hitboxEyeHeight.get() * height;
                EntityDimensions shaped = dimensions.fixed()
                    ? EntityDimensions.fixed(form.hitboxWidth.get(), height)
                    : EntityDimensions.scalable(form.hitboxWidth.get(), height);

                info.setReturnValue(shaped.withEyeHeight(eyeHeight));
            }
        }
    }
}
