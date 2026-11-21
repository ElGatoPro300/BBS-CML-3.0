package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.ProjectionType;

@Mixin(GameRenderer.class)
public class PovGameEffectsMixin
{
    @WrapOperation(method = "renderWorld", at = @At(value = "FIELD", target = "Lnet/minecraft/client/network/ClientPlayerEntity;nauseaIntensity:F"))
    private float bbs$ignoreLiveNausea(ClientPlayerEntity player, Operation<Float> original)
    {
        return PovScreenEffects.current() == null ? original.call(player) : 0F;
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "FIELD", target = "Lnet/minecraft/client/network/ClientPlayerEntity;prevNauseaIntensity:F"))
    private float bbs$ignorePreviousNausea(ClientPlayerEntity player, Operation<Float> original)
    {
        return PovScreenEffects.current() == null ? original.call(player) : 0F;
    }

    @WrapOperation(method = "renderWorld", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setProjectionMatrix(Lorg/joml/Matrix4f;Lcom/mojang/blaze3d/systems/ProjectionType;)V"))
    private void bbs$recordedDistortion(Matrix4f projection, ProjectionType type, Operation<Void> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            String effect = PovScreenEffects.strength(frame, "nausea") > 0F ? "nausea" : "portal";
            float strength = PovScreenEffects.strength(frame, effect) * PovScreenEffects.scale(frame, effect);
            if (strength > 0F)
            {
                float angle = PovEffectMath.nauseaAngle(PovScreenEffects.phase(frame, effect), effect.equals("nausea"));
                Vector3f axis = new Vector3f(0F, (float) Math.sqrt(0.5D), (float) Math.sqrt(0.5D));
                projection.rotate(angle, axis).scale(PovEffectMath.nauseaStretch(strength), 1F, 1F).rotate(-angle, axis);
            }
        }
        original.call(projection, type);
    }

    @Inject(method = {"renderFloatingItem", "renderNausea"}, at = @At("HEAD"), cancellable = true)
    private void bbs$ignoreLivePresentation(CallbackInfo info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.cancel();
        }
    }
}
