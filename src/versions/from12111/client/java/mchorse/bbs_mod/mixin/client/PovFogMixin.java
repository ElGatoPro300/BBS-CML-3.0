package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;

import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** The night vision of the fog of a first person replay is the recorded one. */
@Mixin(FogRenderer.class)
public abstract class PovFogMixin
{
    @WrapOperation(method = "computeFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean bbs$fogStatus(LivingEntity entity, Holder<MobEffect> effect, Operation<Boolean> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();

        if (frame != null && effect.equals(MobEffects.NIGHT_VISION))
        {
            return PovScreenEffects.strength(frame, "night_vision") > 0F;
        }

        return original.call(entity, effect);
    }
}
