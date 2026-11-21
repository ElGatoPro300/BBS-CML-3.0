package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Fog;
import net.minecraft.client.render.FogShape;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.entry.RegistryEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Vector4f;

@Mixin(BackgroundRenderer.class)
public class PovFogMixin
{

    @Inject(method = "getFogModifier", at = @At("HEAD"), cancellable = true)
    private static void bbs$ignoreLiveEffects(Entity entity, float delta, CallbackInfoReturnable<Object> info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.setReturnValue(null);
        }
    }

    @WrapOperation(method = "getFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;hasStatusEffect(Lnet/minecraft/registry/entry/RegistryEntry;)Z"))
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

    @WrapOperation(method = "getFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/GameRenderer;getNightVisionStrength(Lnet/minecraft/entity/LivingEntity;F)F"))
    private static float bbs$fogNightVision(LivingEntity entity, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        return frame == null ? original.call(entity, delta) : PovScreenEffects.strength(frame, "night_vision");
    }

    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private static void bbs$recordedFogColor(Camera camera, float delta, ClientWorld world, int distance, float skyDarkness, CallbackInfoReturnable<Vector4f> info)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame == null)
        {
            return;
        }
        float blindness = PovScreenEffects.strength(frame, "blindness");
        float darkness = PovScreenEffects.strength(frame, "darkness");
        float multiplier = (1F - blindness) * (1F - blindness) * (1F - darkness);
        Vector4f color = info.getReturnValue();
        info.setReturnValue(new Vector4f(color.x * multiplier, color.y * multiplier, color.z * multiplier, color.w));
    }

    @Inject(method = "applyFog", at = @At("RETURN"), cancellable = true)
    private static void bbs$recordedFog(Camera camera, BackgroundRenderer.FogType type, Vector4f color, float distance, boolean thick, float delta, CallbackInfoReturnable<Fog> info)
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
        Fog current = info.getReturnValue();
        info.setReturnValue(new Fog(
            sky ? 0F : end * (blind ? 0.25F : 0.75F),
            sky && blind ? end * 0.8F : end,
            FogShape.SPHERE,
            current.red(), current.green(), current.blue(), current.alpha()
        ));
    }
}
