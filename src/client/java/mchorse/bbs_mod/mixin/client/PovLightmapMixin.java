package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(LightmapTextureManager.class)
public class PovLightmapMixin
{
    @Shadow private boolean dirty;
    @Unique private float bbs$night = Float.NaN;
    @Unique private float bbs$dark = Float.NaN;
    @Unique private float bbs$phase = Float.NaN;

    @Inject(method = "update", at = @At("HEAD"))
    private void bbs$refreshOnSeek(float delta, CallbackInfo info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        float night = frame == null ? -1F : PovScreenEffects.strength(frame, "night_vision");
        float dark = frame == null ? -1F : PovScreenEffects.strength(frame, "darkness");
        float phase = dark > 0F ? PovScreenEffects.phase(frame, "darkness") : 0F;
        if (night != this.bbs$night || dark != this.bbs$dark || phase != this.bbs$phase)
        {
            this.dirty = true;
            this.bbs$night = night;
            this.bbs$dark = dark;
            this.bbs$phase = phase;
        }
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;hasStatusEffect(Lnet/minecraft/registry/entry/RegistryEntry;)Z"))
    private boolean bbs$recordedNightVision(ClientPlayerEntity player, RegistryEntry<StatusEffect> effect, Operation<Boolean> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null && effect.equals(StatusEffects.NIGHT_VISION))
        {
            return PovScreenEffects.strength(frame, "night_vision") > 0F;
        }
        return original.call(player, effect);
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;getNightVisionStrength(Lnet/minecraft/entity/LivingEntity;F)F"))
    private float bbs$nightVisionStrength(LivingEntity entity, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        return frame == null ? original.call(entity, delta) : PovScreenEffects.strength(frame, "night_vision");
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/ClientPlayerEntity;getEffectFadeFactor(Lnet/minecraft/registry/entry/RegistryEntry;F)F"))
    private float bbs$recordedDarkness(ClientPlayerEntity player, RegistryEntry<StatusEffect> effect, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        return frame == null ? original.call(player, effect, delta) : PovScreenEffects.strength(frame, "darkness");
    }

    @Inject(method = "getDarkness", at = @At("HEAD"), cancellable = true)
    private void bbs$darknessPulse(LivingEntity entity, float factor, float delta, CallbackInfoReturnable<Float> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            info.setReturnValue(PovEffectMath.darkness(PovScreenEffects.phase(frame, "darkness"), factor));
        }
    }
}
