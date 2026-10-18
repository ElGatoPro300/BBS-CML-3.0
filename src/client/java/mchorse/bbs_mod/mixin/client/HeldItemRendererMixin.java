package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.FirstPersonHandBobbing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class HeldItemRendererMixin
{
    @WrapMethod(method = "submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V")
    private void bbs$renderReplayHands(float tickDelta, PoseStack matrices, SubmitNodeCollector consumers,
        PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handState, Operation<Void> original)
    {
        LocalPlayer player = Minecraft.getInstance().player;
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.find(player, tickDelta);

        if (sample == null || !Minecraft.getInstance().options.bobView().get())
        {
            original.call(tickDelta, matrices, consumers, playerState, handState);
            return;
        }

        matrices.pushPose();

        try
        {
            FirstPersonHandBobbing.apply(sample, matrices);
            original.call(tickDelta, matrices, consumers, playerState, handState);
        }
        finally
        {
            matrices.popPose();
        }
    }
}
