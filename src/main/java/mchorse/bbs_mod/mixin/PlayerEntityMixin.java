package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.EntityInteractionCapture;
import mchorse.bbs_mod.morphing.IMorphProvider;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/**
 * For some unknown reason to me, if these methods are used in {@link PlayerEntityMorphMixin}
 * then the world will be locked for some reason... by extracting write/read NBT method to
 * a separate mixin fixes it...
 */
@Mixin(Player.class)
public class PlayerEntityMixin
{
    @WrapMethod(method = "interactOn(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/InteractionResult;")
    private InteractionResult bbs$recordEntityInteraction(Entity entity, InteractionHand hand, Vec3 hit, Operation<InteractionResult> original)
    {
        return EntityInteractionCapture.record((Player) (Object) this, entity, hand, null, () -> original.call(entity, hand, hit));
    }

    /** A player is not damaged through the method of the other living entities. */
    @Inject(method = "actuallyHurt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)V", at = @At("HEAD"))
    private void bbs$saveAttacker(ServerLevel world, DamageSource source, float amount, CallbackInfo info)
    {
        BBSMod.getActions().attackedWith(source.getEntity());
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    public void onWriteCustomDataToNbt(ValueOutput view, CallbackInfo info)
    {
        if (this instanceof IMorphProvider provider)
        {
            view.store("BBSMorph", CompoundTag.CODEC, (CompoundTag) provider.getMorph().toNbt());
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    public void onReadCustomDataFromNbt(ValueInput view, CallbackInfo info)
    {
        if (this instanceof IMorphProvider provider)
        {
            view.read("BBSMorph", CompoundTag.CODEC).ifPresent((nbt) -> provider.getMorph().fromNbt(nbt));
        }
    }
}
