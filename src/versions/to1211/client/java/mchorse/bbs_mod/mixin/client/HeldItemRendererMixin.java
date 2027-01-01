package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.MorphFirstPerson;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.renderers.item.ItemLayers;
import mchorse.bbs_mod.forms.renderers.mob.MobBevel;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasure;
import mchorse.bbs_mod.forms.renderers.mob.MobShape;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(ItemInHandRenderer.class)
public class HeldItemRendererMixin
{
    @Unique
    private PovPlaybackFrame bbs$povFrame;

    @WrapMethod(method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/player/LocalPlayer;I)V")
    private void bbs$renderReplayHands(float tickDelta, PoseStack matrices, MultiBufferSource.BufferSource consumers,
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

    /** An item held by a mob form goes with the bone that holds it, also when a geometry modifier changes its shape (see MobShape). */
    @WrapMethod(method = "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void bbs$renderMobItem(LivingEntity holder, ItemStack item, ItemDisplayContext mode, boolean left, PoseStack matrices, MultiBufferSource consumers, int light, Operation<Void> original)
    {
        if (MobMeasure.isActive())
        {
            MobMeasure.item(ItemLayers.of(item, holder.level(), holder, mode, left), mode, left, matrices);

            return;
        }

        MobShape.item(matrices, (parts) -> MobMeasure.item(ItemLayers.of(item, holder.level(), holder, mode, left), mode, left, matrices, parts), () -> MobBevel.without(() -> original.call(holder, item, mode, left, matrices, consumers, light)));
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"), cancellable = true)
    private void bbs$hidePovArm(PoseStack matrices, MultiBufferSource consumers, int light,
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
