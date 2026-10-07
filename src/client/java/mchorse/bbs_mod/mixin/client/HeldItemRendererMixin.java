package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.FirstPersonHandBobbing;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(HeldItemRenderer.class)
public class HeldItemRendererMixin
{
    @WrapMethod(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V")
    private void bbs$renderReplayHands(float tickDelta, MatrixStack matrices, OrderedRenderCommandQueue consumers,
        ClientPlayerEntity player, int light, Operation<Void> original)
    {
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
}
