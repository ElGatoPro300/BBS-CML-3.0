package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.AttackActionClip;
import mchorse.bbs_mod.forms.structure.ModelBlockSolidCollisions;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class LivingEntityMixin
{
    @Inject(method = "actuallyHurt", at = @At("HEAD"))
    public void onApplyDamage(DamageSource source, float amount, CallbackInfo info)
    {
        Entity attacker = source.getEntity();
        BBSMod.getActions().changedEntity((Entity) (Object) this);
        BBSMod.getActions().attackedWith(attacker);

        if (!source.isIndirect() && attacker != null && attacker.getClass() == ServerPlayer.class)
        {
            BBSMod.getActions().addAction((ServerPlayer) attacker, () ->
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

        if (!(target.level() instanceof ServerLevel serverWorld) || !BBSMod.getActions().isCapturing(serverWorld))
        {
            return;
        }

        byte kind = ServerNetwork.MOB_COMBAT_KIND_DAMAGE;
        int sourceEntityId = -1;
        int projectileEntityId = -1;
        Entity sourceEntity = source.getDirectEntity();

        if (source.is(DamageTypes.THORNS))
        {
            kind = ServerNetwork.MOB_COMBAT_KIND_DAMAGE;
        }
        else if (sourceEntity instanceof Projectile projectile)
        {
            Entity owner = projectile.getOwner();

            if (owner != null)
            {
                kind = ServerNetwork.MOB_COMBAT_KIND_PROJECTILE;
                sourceEntityId = owner.getId();
                projectileEntityId = projectile.getId();
            }
        }
        else if (source.getDirectEntity() == source.getEntity() && attacker instanceof LivingEntity)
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

    /* @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), cancellable = true)
    public void onSwingHand(InteractionHand hand, boolean fromServerPlayer, CallbackInfo info)
    {
        info.cancel();
    } */
}
