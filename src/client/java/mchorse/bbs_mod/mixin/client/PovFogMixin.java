package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.systems.RenderSystem;

@Mixin(BackgroundRenderer.class)
public class PovFogMixin
{
    @Shadow private static float red;
    @Shadow private static float green;
    @Shadow private static float blue;

    @Inject(method = "getFogModifier", at = @At("HEAD"), cancellable = true)
    private static void bbs$ignoreLiveEffects(Entity entity, float delta, CallbackInfoReturnable<Object> info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.setReturnValue(null);
        }
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;hasStatusEffect(Lnet/minecraft/registry/entry/RegistryEntry;)Z"))
    private static boolean bbs$fogStatus(LivingEntity entity, RegistryEntry<StatusEffect> effect, Operation<Boolean> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null && effect.equals(StatusEffects.NIGHT_VISION))
        {
            return PovScreenEffects.strength(frame, "night_vision") > 0F;
        }
        if (frame != null && effect.equals(StatusEffects.DARKNESS))
        {
            return PovScreenEffects.strength(frame, "darkness") > 0F;
        }
        return original.call(entity, effect);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;getNightVisionStrength(Lnet/minecraft/entity/LivingEntity;F)F"))
    private static float bbs$fogNightVision(LivingEntity entity, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        return frame == null ? original.call(entity, delta) : PovScreenEffects.strength(frame, "night_vision");
    }

    @Inject(method = "render", at = @At("TAIL"))
    private static void bbs$recordedFogColor(Camera camera, float delta, ClientWorld world, int distance, float skyDarkness, CallbackInfo info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame == null)
        {
            return;
        }
        float blindness = PovScreenEffects.strength(frame, "blindness");
        float darkness = PovScreenEffects.strength(frame, "darkness");
        float multiplier = (1F - blindness) * (1F - blindness) * (1F - darkness);
        red *= multiplier;
        green *= multiplier;
        blue *= multiplier;
        RenderSystem.clearColor(red, green, blue, 0F);
    }

    @Inject(method = "applyFog", at = @At("TAIL"))
    private static void bbs$recordedFog(Camera camera, BackgroundRenderer.FogType type, float distance, boolean thick, float delta, CallbackInfo info)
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
        boolean sky = type == BackgroundRenderer.FogType.FOG_SKY;
        net.minecraft.client.render.Fog current = RenderSystem.getShaderFog();
        RenderSystem.setShaderFog(new net.minecraft.client.render.Fog(
            sky ? 0F : end * (blind ? 0.25F : 0.75F),
            sky && blind ? end * 0.8F : end,
            FogShape.SPHERE,
            current.red(), current.green(), current.blue(), current.alpha()
        ));
    }
}
