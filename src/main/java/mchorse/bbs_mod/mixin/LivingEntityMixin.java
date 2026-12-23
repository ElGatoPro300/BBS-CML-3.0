package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.structure.ModelBlockSolidCollisions;
import mchorse.bbs_mod.morphing.IMorphProvider;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin
{
    @Inject(method = "applyDamage", at = @At("HEAD"))
    public void onApplyDamage(ServerWorld world, DamageSource source, float amount, CallbackInfo info)
    {
        Entity attacker = source.getAttacker();
        BBSMod.getActions().changedEntity((Entity) (Object) this);
        BBSMod.getActions().attackedWith(attacker);

        if (source.isDirect() && attacker != null && attacker.getClass() == ServerPlayerEntity.class)
        {
            BBSMod.getActions().addAction((ServerPlayerEntity) attacker, () ->
            {
                AttackActionClip clip = new AttackActionClip();

                clip.damage.set(amount);
                clip.target.capture((Entity) (Object) this);

                return clip;
            });
        }

        this.bbs$broadcastMobCombat(source, amount, attacker);
    }

    /**
     * Tell the recording players about a hit, so the mob capture can place combat clips
     * on the captured replays. Skipped entirely when nobody is recording or capturing in this world.
     */
    private void bbs$broadcastMobCombat(DamageSource source, float amount, Entity attacker)
    {
        LivingEntity target = (LivingEntity) (Object) this;

        if (!(target.getEntityWorld() instanceof ServerWorld serverWorld) || !BBSMod.getActions().isCapturing(serverWorld))
        {
            return;
        }

        byte kind = ServerNetwork.MOB_COMBAT_KIND_DAMAGE;
        int sourceEntityId = -1;
        int projectileEntityId = -1;
        Entity sourceEntity = source.getSource();

        if (source.isOf(DamageTypes.THORNS))
        {
            kind = ServerNetwork.MOB_COMBAT_KIND_DAMAGE;
        }
        else if (sourceEntity instanceof ProjectileEntity projectile)
        {
            Entity owner = projectile.getOwner();

            if (owner != null)
            {
                kind = ServerNetwork.MOB_COMBAT_KIND_PROJECTILE;
                sourceEntityId = owner.getId();
                projectileEntityId = projectile.getId();
            }
        }
        else if (source.isDirect() && attacker instanceof LivingEntity)
        {
            kind = ServerNetwork.MOB_COMBAT_KIND_MELEE;
            sourceEntityId = attacker.getId();
        }

        BBSMod.getActions().broadcastMobCombatHit(serverWorld, target.getId(), sourceEntityId, projectileEntityId, Math.max(0F, amount), kind);
    }

    /**
     * LivingEntity overrides Entity#getStepHeight(), so the boost must live here
     * so players receive the higher step for short solid hitboxes (slabs/steps).
     */
    @Inject(method = "getStepHeight", at = @At("RETURN"), cancellable = true)
    private void bbs$boostSolidHitboxStepHeight(CallbackInfoReturnable<Float> info)
    {
        Entity entity = (Entity) (Object) this;
        float boosted = ModelBlockSolidCollisions.boostStepHeight(entity, info.getReturnValueF());

        if (boosted > info.getReturnValueF())
        {
            info.setReturnValue(boosted);
        }
    }

    @Inject(method = "getBaseDimensions", at = @At("RETURN"), cancellable = true)
    public void onGetBaseDimensions(EntityPose pose, CallbackInfoReturnable<EntityDimensions> info)
    {
        if (this instanceof IMorphProvider provider)
        {
            Form form = provider.getMorph().getForm();

            if (form != null && form.hitbox.get())
            {
                LivingEntity entity = (LivingEntity) (Object) this;
                EntityDimensions dimensions = info.getReturnValue();
                float height = form.hitboxHeight.get() * (entity.isSneaking() ? form.hitboxSneakMultiplier.get() : 1F);
                /* 1.21+ stores eye height on EntityDimensions; Camera/F3+B use standingEyeHeight
                 * from dimensions.eyeHeight(), not Entity.getEyeHeight(pose). fixed/changing()
                 * only bake the default (~0.85 * height), so form.hitboxEyeHeight must be applied. */
                float eyeHeight = form.hitboxEyeHeight.get() * height;
                EntityDimensions shaped = dimensions.fixed()
                    ? EntityDimensions.fixed(form.hitboxWidth.get(), height)
                    : EntityDimensions.changing(form.hitboxWidth.get(), height);

                info.setReturnValue(shaped.withEyeHeight(eyeHeight));
            }
        }
    }
}
