package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.MorphFirstPerson;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(ItemInHandRenderer.class)
public class HeldItemRendererMixin
{
    @Unique
    private PovPlaybackFrame bbs$povFrame;

    @WrapMethod(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V")
    private void bbs$renderReplayHands(float tickDelta, PoseStack matrices, SubmitNodeCollector consumers,
        LocalPlayer player, int light, Operation<Void> original)
    {
        PovPlaybackFrame pov = PovPlaybackFrame.current(tickDelta);

        if (pov != null)
        {
            this.bbs$povFrame = pov;

            try
            {
                PovHandPlayback.render(pov, (ItemInHandRenderer) (Object) this, player, matrices, consumers, light);
            }
            finally
            {
                this.bbs$povFrame = null;
            }

            return;
        }

        if (MorphFirstPerson.render(player, matrices, light, tickDelta))
        {
            return;
        }

        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.find(player, tickDelta);

        if (sample == null)
        {
            original.call(tickDelta, matrices, consumers, player, light);
            return;
        }

        IEntity source = sample.entity();
        PlayerAnimationState state = source.getPlayerAnimationState();
        float previous = player.oAttackAnim;
        float current = player.attackAnim;
        InteractionHand hand = player.swingingArm;
        boolean bob = Minecraft.getInstance().options.bobView().get();

        float swing = source.getHandSwingProgress(sample.transition());

        player.oAttackAnim = swing;
        player.attackAnim = swing;
        player.swingingArm = state.has(PlayerAnimationState.SWINGING_OFFHAND) ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;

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

            original.call(tickDelta, matrices, consumers, player, light);
        }
        finally
        {
            player.oAttackAnim = previous;
            player.attackAnim = current;
            player.swingingArm = hand;

            if (bob)
            {
                matrices.popPose();
            }
        }
    }

    @WrapOperation(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getSwingAnimation()Lnet/minecraft/world/item/component/SwingAnimation;"))
    private SwingAnimation bbs$recordedSwingType(ItemStack stack, Operation<SwingAnimation> original)
    {
        SwingAnimation component = original.call(stack);
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.find(Minecraft.getInstance().player, 0F);

        if (sample == null || sample.entity().getPlayerAnimationState().swingType().isEmpty())
        {
            return component;
        }

        return new SwingAnimation(PlayerAnimationAdapter.getSwingType(sample.entity()),
            Math.max(1, sample.entity().getPlayerAnimationState().swingDuration()));
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"), cancellable = true)
    private void bbs$hidePovArm(PoseStack matrices, SubmitNodeCollector consumers, int light,
        float equip, float swing, HumanoidArm arm, CallbackInfo info)
    {
        PovPlaybackFrame pov = this.bbs$povFrame;

        if (pov != null && !(arm == HumanoidArm.RIGHT ? pov.replay().pov.hand.rightHandVisible : pov.replay().pov.hand.leftHandVisible)
            .interpolate(pov.tick(), true))
        {
            info.cancel();
        }
    }
}
