package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(LightmapRenderStateExtractor.class)
public class PovLightmapMixin
{
    @Shadow private boolean needsUpdate;
    @Unique private float bbs$night = Float.NaN;
    @Unique private float bbs$dark = Float.NaN;
    @Unique private float bbs$phase = Float.NaN;

    @Inject(method = "extract", at = @At("HEAD"))
    private void bbs$refreshOnSeek(LightmapRenderState state, float delta, CallbackInfo info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        float night = frame == null ? -1F : PovScreenEffects.strength(frame, "night_vision");
        float dark = frame == null ? -1F : PovScreenEffects.strength(frame, "darkness");
        float phase = dark > 0F ? PovScreenEffects.phase(frame, "darkness") : 0F;
        if (night != this.bbs$night || dark != this.bbs$dark || phase != this.bbs$phase)
        {
            this.needsUpdate = true;
            this.bbs$night = night;
            this.bbs$dark = dark;
            this.bbs$phase = phase;
        }
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean bbs$recordedNightVision(LocalPlayer player, Holder<MobEffect> effect, Operation<Boolean> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null && effect.equals(MobEffects.NIGHT_VISION))
        {
            return PovScreenEffects.strength(frame, "night_vision") > 0F;
        }
        return original.call(player, effect);
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float bbs$nightVisionStrength(LivingEntity entity, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        return frame == null ? original.call(entity, delta) : PovScreenEffects.strength(frame, "night_vision");
    }

    @WrapOperation(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getEffectBlendFactor(Lnet/minecraft/core/Holder;F)F"))
    private float bbs$recordedDarkness(LocalPlayer player, Holder<MobEffect> effect, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null && effect.equals(MobEffects.DARKNESS))
        {
            return PovScreenEffects.strength(frame, "darkness");
        }
        return original.call(player, effect, delta);
    }

    @Inject(method = "calculateDarknessScale", at = @At("HEAD"), cancellable = true)
    private void bbs$darknessPulse(LivingEntity entity, float factor, float delta, CallbackInfoReturnable<Float> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            info.setReturnValue(PovEffectMath.darkness(PovScreenEffects.phase(frame, "darkness"), factor));
        }
    }
}
