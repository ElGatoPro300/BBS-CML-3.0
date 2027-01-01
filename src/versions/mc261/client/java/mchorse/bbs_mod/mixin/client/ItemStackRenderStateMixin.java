package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.item.ItemDisplayContextTracker;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(ItemStackRenderState.class)
public class ItemStackRenderStateMixin
{
    @Inject(method = "submit", at = @At("RETURN"))
    private void bbs$clearDisplayContext(PoseStack poseStack, SubmitNodeCollector queue, int light, int overlay, int seed, CallbackInfo info)
    {
        ItemDisplayContextTracker.clear();
    }
}
