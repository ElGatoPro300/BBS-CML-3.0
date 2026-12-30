package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.MorphFirstPerson;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.PlayerAnimationAdapter;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.type.SwingAnimationComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin
{
    @Unique
    private PovPlaybackFrame bbs$povFrame;

    @WrapMethod(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V")
    private void bbs$renderReplayHands(float tickDelta, MatrixStack matrices, OrderedRenderCommandQueue consumers,
        ClientPlayerEntity player, int light, Operation<Void> original)
    {
        PovPlaybackFrame pov = PovPlaybackFrame.current(tickDelta);

        if (pov != null)
        {
            this.bbs$povFrame = pov;

            try
            {
                PovHandPlayback.render(pov, (HeldItemRenderer) (Object) this, player, matrices, consumers, light);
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
        float previous = player.lastHandSwingProgress;
        float current = player.handSwingProgress;
        Hand hand = player.preferredHand;
        boolean bob = MinecraftClient.getInstance().options.getBobView().getValue();

        float swing = source.getHandSwingProgress(sample.transition());

        player.lastHandSwingProgress = swing;
        player.handSwingProgress = swing;
        player.preferredHand = state.has(PlayerAnimationState.SWINGING_OFFHAND) ? Hand.OFF_HAND : Hand.MAIN_HAND;

        if (bob)
        {
            matrices.push();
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
            player.lastHandSwingProgress = previous;
            player.handSwingProgress = current;
            player.preferredHand = hand;

            if (bob)
            {
                matrices.pop();
            }
        }
    }

    @WrapOperation(method = "renderFirstPersonItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;getSwingAnimation()Lnet/minecraft/component/type/SwingAnimationComponent;"))
    private SwingAnimationComponent bbs$recordedSwingType(ItemStack stack, Operation<SwingAnimationComponent> original)
    {
        SwingAnimationComponent component = original.call(stack);
        FirstPersonHandBobbing.Sample sample = FirstPersonHandBobbing.find(MinecraftClient.getInstance().player, 0F);

        if (sample == null || sample.entity().getPlayerAnimationState().swingType().isEmpty())
        {
            return component;
        }

        return new SwingAnimationComponent(PlayerAnimationAdapter.getSwingType(sample.entity()),
            Math.max(1, sample.entity().getPlayerAnimationState().swingDuration()));
    }

    @Inject(method = "renderArmHoldingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$hidePovArm(MatrixStack matrices, OrderedRenderCommandQueue consumers, int light,
        float equip, float swing, Arm arm, CallbackInfo info)
    {
        PovPlaybackFrame pov = this.bbs$povFrame;

        if (pov != null && !(arm == Arm.RIGHT ? pov.replay().pov.hand.rightHandVisible : pov.replay().pov.hand.leftHandVisible)
            .interpolate(pov.tick(), true))
        {
            info.cancel();
        }
    }
}
