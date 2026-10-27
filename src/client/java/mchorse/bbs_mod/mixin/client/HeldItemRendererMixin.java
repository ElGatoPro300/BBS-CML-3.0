package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;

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

        if (sample == null || playerState.avatarRenderState == null)
        {
            original.call(tickDelta, matrices, consumers, playerState, handState);
            return;
        }

        IEntity source = sample.entity();
        PlayerAnimationState state = source.getPlayerAnimationState();
        float previous = playerState.avatarRenderState.swingAnimation;
        LivingEntity.SwingDescription previousSwing = playerState.avatarRenderState.currentSwing;
        InteractionHand previousHand = handState.attackHand;
        InteractionHand hand = state.has(PlayerAnimationState.SWINGING_OFFHAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean bob = Minecraft.getInstance().options.bobView().get();

        playerState.avatarRenderState.swingAnimation = source.getHandSwingProgress(sample.transition());
        playerState.avatarRenderState.currentSwing = PlayerAnimationAdapter.getSwing(source);
        handState.attackHand = hand;

        if (bob)
        {
            matrices.pushPose();
        }

        try
        {
            if (bob)
            {
                FirstPersonHandBobbing.apply(sample, matrices);
            }

            original.call(tickDelta, matrices, consumers, playerState, handState);
        }
        finally
        {
            playerState.avatarRenderState.swingAnimation = previous;
            playerState.avatarRenderState.currentSwing = previousSwing;
            handState.attackHand = previousHand;

            if (bob)
            {
                matrices.popPose();
            }
        }
    }
}
