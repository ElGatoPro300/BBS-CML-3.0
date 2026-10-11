package mchorse.bbs_mod.mixin.client.sodium;

import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.util.math.MatrixStack;

import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sodium 0.5 renders children without invoking ModelPart.render. */
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.immediate.model.EntityRenderer", remap = false)
public abstract class MobFeaturePoseMixin
{
    @Inject(method = "render", at = @At("HEAD"))
    private static void bbs$prepareFeature(MatrixStack matrices, VertexBufferWriter vertices, ModelPart part, int light, int overlay, int color, CallbackInfo info)
    {
        MobPoseRenderContext.prepare(part);
    }
}
