package mchorse.bbs_mod.mixin.client.sodium;

import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;

import net.minecraft.client.model.geom.ModelPart;

import net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

/** Sodium 0.5 renders children without invoking ModelPart.render. */
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.immediate.model.EntityRenderer", remap = false)
public abstract class MobFeaturePoseMixin
{
    @Inject(method = "render", at = @At("HEAD"))
    private static void bbs$prepareFeature(PoseStack matrices, VertexBufferWriter vertices, ModelPart part, int light, int overlay, int color, CallbackInfo info)
    {
        MobPoseRenderContext.prepare(part);
    }
}
