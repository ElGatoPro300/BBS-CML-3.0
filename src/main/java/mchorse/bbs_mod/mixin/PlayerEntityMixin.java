package mchorse.bbs_mod.mixin;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.EntityInteractionCapture;
import mchorse.bbs_mod.morphing.IMorphProvider;

import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.ReadView;
import net.minecraft.storage.WriteView;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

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
@Mixin(PlayerEntity.class)
public class PlayerEntityMixin
{
    @WrapMethod(method = "interact")
    private ActionResult bbs$recordEntityInteraction(Entity entity, Hand hand, Operation<ActionResult> original)
    {
        return EntityInteractionCapture.record((PlayerEntity) (Object) this, entity, hand, null, () -> original.call(entity, hand));
    }

    /** A player is not damaged through the method of the other living entities. */
    @Inject(method = "applyDamage(Lnet/minecraft/server/world/ServerWorld;Lnet/minecraft/entity/damage/DamageSource;F)V", at = @At("HEAD"))
    private void bbs$saveAttacker(ServerWorld world, DamageSource source, float amount, CallbackInfo info)
    {
        BBSMod.getActions().attackedWith(source.getAttacker());
    }

    @Inject(method = "writeCustomData", at = @At("TAIL"))
    public void onWriteCustomDataToNbt(WriteView view, CallbackInfo info)
    {
        if (this instanceof IMorphProvider provider)
        {
            view.put("BBSMorph", NbtCompound.CODEC, (NbtCompound) provider.getMorph().toNbt());
        }
    }

    @Inject(method = "readCustomData", at = @At("TAIL"))
    public void onReadCustomDataFromNbt(ReadView view, CallbackInfo info)
    {
        if (this instanceof IMorphProvider provider)
        {
            view.read("BBSMorph", NbtCompound.CODEC).ifPresent((nbt) -> provider.getMorph().fromNbt(nbt));
        }
    }
}
