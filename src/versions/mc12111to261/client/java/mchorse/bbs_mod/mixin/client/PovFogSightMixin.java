package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;

import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** How much the recorded night vision clears the fog. */
@Mixin(FogRenderer.class)
public abstract class PovFogSightMixin
{
    @WrapOperation(method = "computeFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float bbs$fogNightVision(LivingEntity entity, float delta, Operation<Float> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();

        return frame == null ? original.call(entity, delta) : PovScreenEffects.strength(frame, "night_vision");
    }
}
