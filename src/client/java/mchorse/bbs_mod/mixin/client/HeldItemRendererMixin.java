package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.FirstPersonHandBobbing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(ItemInHandRenderer.class)
public class HeldItemRendererMixin
{
    @WrapMethod(method = "submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V")
    private void bbs$renderReplayHands(float tickDelta, PoseStack matrices, SubmitNodeCollector consumers,
        LocalPlayer player, int light, Operation<Void> original)
    {
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.find(player, tickDelta);

        if (sample == null || !Minecraft.getInstance().options.bobView().get())
        {
            original.call(tickDelta, matrices, consumers, player, light);
            return;
        }

        matrices.pushPose();

        try
        {
            FirstPersonHandBobbing.apply(sample, matrices);
            original.call(tickDelta, matrices, consumers, player, light);
        }
        finally
        {
            matrices.popPose();
        }
    }
}
