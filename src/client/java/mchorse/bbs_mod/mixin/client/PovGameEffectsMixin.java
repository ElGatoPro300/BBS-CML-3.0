package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Vector3f;

@Mixin(GameRenderer.class)
public class PovGameEffectsMixin
{
    @WrapOperation(method = "renderLevel", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;spinningEffectIntensity:F"))
    private float bbs$ignoreLiveNausea(LocalPlayer player, Operation<Float> original)
    {
        return PovScreenEffects.current() == null ? original.call(player) : 0F;
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "FIELD", target = "Lnet/minecraft/client/player/LocalPlayer;oSpinningEffectIntensity:F"))
    private float bbs$ignorePreviousNausea(LocalPlayer player, Operation<Float> original)
    {
        return PovScreenEffects.current() == null ? original.call(player) : 0F;
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;resetProjectionMatrix(Lorg/joml/Matrix4f;)V"))
    private void bbs$recordedDistortion(GameRenderer renderer, Matrix4f projection, Operation<Void> original)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame != null)
        {
            String type = PovScreenEffects.strength(frame, "nausea") > 0F ? "nausea" : "portal";
            float strength = PovScreenEffects.strength(frame, type) * PovScreenEffects.scale(frame, type);
            if (strength > 0F)
            {
                float angle = PovEffectMath.nauseaAngle(PovScreenEffects.phase(frame, type), type.equals("nausea"));
                Vector3f axis = new Vector3f(0F, (float) Math.sqrt(0.5D), (float) Math.sqrt(0.5D));
                projection.rotate(angle, axis).scale(PovEffectMath.nauseaStretch(strength), 1F, 1F).rotate(-angle, axis);
            }
        }
        original.call(renderer, projection);
    }

    @Inject(method = {"renderItemActivationAnimation", "renderConfusionOverlay"}, at = @At("HEAD"), cancellable = true)
    private void bbs$ignoreLivePresentation(CallbackInfo info)
    {
        if (PovScreenEffects.current() != null)
        {
            info.cancel();
        }
    }
}
