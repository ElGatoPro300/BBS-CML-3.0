package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovScreenEffects;
import mchorse.bbs_mod.film.replays.pov.actions.PovEffectMath;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.PlayerRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;
import org.joml.Vector3f;

@Mixin(GameRenderer.class)
public class PovGameEffectsMixin
{
    @WrapOperation(method = "renderLevel", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/PlayerRenderState;portalEffectIntensity:F"))
    private float bbs$ignoreLiveDistortion0(PlayerRenderState state, Operation<Float> original)
    {
        return PovScreenEffects.current() == null ? original.call(state) : 0F;
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/PlayerRenderState;nauseaEffectIntensity:F"))
    private float bbs$ignoreLiveDistortion1(PlayerRenderState state, Operation<Float> original)
    {
        return PovScreenEffects.current() == null ? original.call(state) : 0F;
    }

    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"), index = 0)
    private Matrix4f bbs$recordedDistortion(Matrix4f projection)
    {
        PovPlaybackFrame frame = PovScreenEffects.current();
        if (frame == null)
        {
            return projection;
        }

        boolean nausea = PovScreenEffects.strength(frame, "nausea") > 0F;
        String effect = nausea ? "nausea" : "portal";
        float strength = PovScreenEffects.strength(frame, effect) * PovScreenEffects.scale(frame, effect);
        if (strength <= 0F)
        {
            return projection;
        }

        float angle = PovEffectMath.nauseaAngle(PovScreenEffects.phase(frame, effect), nausea);
        float diagonal = (float) Math.sqrt(0.5D);
        Vector3f axis = new Vector3f(0F, diagonal, diagonal);
        return new Matrix4f(projection).rotate(angle, axis)
            .scale(PovEffectMath.nauseaStretch(strength), 1F, 1F).rotate(-angle, axis);
    }
}
