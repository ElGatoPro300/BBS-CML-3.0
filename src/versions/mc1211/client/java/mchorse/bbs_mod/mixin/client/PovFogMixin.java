package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;

@Mixin(FogRenderer.class)
public class PovFogMixin
{
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method = "getPriorityFogFunction", at = @At("HEAD"), cancellable = true)
    private static void bbs$ignoreLiveEffects(Entity entity, float delta, CallbackInfoReturnable<Object> info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.setReturnValue(null);
        }
    }

    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private static boolean bbs$fogStatus(LivingEntity entity, Holder<MobEffect> effect, Operation<Boolean> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null && effect.equals(MobEffects.NIGHT_VISION))
        {
            return PovScreenEffects.strength(frame, "night_vision") > 0F;
        }
        if (frame != null && effect.equals(MobEffects.DARKNESS))
        {
            return PovScreenEffects.strength(frame, "darkness") > 0F;
        }
        return original.call(entity, effect);
    }

    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private static float bbs$fogNightVision(LivingEntity entity, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        return frame == null ? original.call(entity, delta) : PovScreenEffects.strength(frame, "night_vision");
    }

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void bbs$recordedFogColor(Camera camera, float delta, ClientLevel world, int distance, float skyDarkness, CallbackInfo info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame == null)
        {
            return;
        }
        float blindness = PovScreenEffects.strength(frame, "blindness");
        float darkness = PovScreenEffects.strength(frame, "darkness");
        float multiplier = (1F - blindness) * (1F - blindness) * (1F - darkness);
        fogRed *= multiplier;
        fogGreen *= multiplier;
        fogBlue *= multiplier;
        RenderSystem.clearColor(fogRed, fogGreen, fogBlue, 0F);
    }

    @Inject(method = "setupFog", at = @At("TAIL"))
    private static void bbs$recordedFog(Camera camera, FogRenderer.FogMode type, float distance, boolean thick, float delta, CallbackInfo info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame == null)
        {
            return;
        }
        float blindness = PovScreenEffects.strength(frame, "blindness");
        float darkness = PovScreenEffects.strength(frame, "darkness");
        if (blindness <= 0F && darkness <= 0F)
        {
            return;
        }
        boolean blind = blindness > 0F;
        float end = PovEffectMath.fogDistance(distance, blind ? blindness : darkness, blind);
        boolean sky = type == FogRenderer.FogMode.FOG_SKY;
        RenderSystem.setShaderFogStart(sky ? 0F : end * (blind ? 0.25F : 0.75F));
        RenderSystem.setShaderFogEnd(sky && blind ? end * 0.8F : end);
        RenderSystem.setShaderFogShape(FogShape.SPHERE);
    }
}
