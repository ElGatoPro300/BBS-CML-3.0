package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.MorphFirstPerson;
import mchorse.bbs_mod.film.FirstPersonHandBobbing;
import mchorse.bbs_mod.film.pov.PovHandPlayback;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.renderers.mob.MobBevel;
import mchorse.bbs_mod.forms.renderers.mob.MobMeasure;
import mchorse.bbs_mod.forms.renderers.mob.MobShape;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin
{
    @Unique
    private PovPlaybackFrame bbs$povFrame;

    @WrapMethod(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V")
    private void bbs$renderReplayHands(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate consumers,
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

        if (sample == null || !MinecraftClient.getInstance().options.getBobView().getValue())
        {
            original.call(tickDelta, matrices, consumers, player, light);
            return;
        }

        matrices.push();

        try
        {
            FirstPersonHandBobbing.apply(sample, matrices);
            original.call(tickDelta, matrices, consumers, player, light);
        }
        finally
        {
            matrices.pop();
        }
    }

    /** An item held by a mob form goes with the bone that holds it, also when a geometry modifier changes its shape (see MobShape). */
    @WrapMethod(method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/render/model/json/ModelTransformationMode;ZLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V")
    private void bbs$renderMobItem(LivingEntity holder, ItemStack item, ModelTransformationMode mode, boolean left, MatrixStack matrices, VertexConsumerProvider consumers, int light, Operation<Void> original)
    {
        if (MobMeasure.isActive())
        {
            MobMeasure.item(holder, item, mode, left, matrices);

            return;
        }

        MobShape.item(matrices, (parts) -> MobMeasure.item(holder, item, mode, left, matrices, parts), () -> MobBevel.without(() -> original.call(holder, item, mode, left, matrices, consumers, light)));
    }

    @Inject(method = "renderArmHoldingItem", at = @At("HEAD"), cancellable = true)
    private void bbs$hidePovArm(MatrixStack matrices, VertexConsumerProvider consumers, int light,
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
