package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IEntityRenderState;
import mchorse.bbs_mod.film.pov.PovArmRenderer;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin
{
    @Inject(method = "getPositionOffset(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;)Lnet/minecraft/util/math/Vec3d;", at = @At("HEAD"), cancellable = true)
    public void onPositionOffset(PlayerEntityRenderState state, CallbackInfoReturnable<Vec3d> info)
    {
        Entity player = ((IEntityRenderState) state).bbs$getEntity();

        if (player != null)
        {
            Morph morph = Morph.getMorph(player);

            if (morph != null && morph.getForm() != null)
            {
                info.setReturnValue(Vec3d.ZERO);
            }
        }
    }

    @Inject(method = "renderRightArm", at = @At("HEAD"), cancellable = true)
    public void onRenderRightArm(MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, int light, Identifier playerTexture, boolean sleeve, CallbackInfo info)
    {
        this.renderArm(matrices, light, Hand.MAIN_HAND, info);
    }

    @Inject(method = "renderLeftArm", at = @At("HEAD"), cancellable = true)
    public void onRenderLeftArm(MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, int light, Identifier playerTexture, boolean sleeve, CallbackInfo info)
    {
        this.renderArm(matrices, light, Hand.OFF_HAND, info);
    }

    private void renderArm(MatrixStack matrices, int light, Hand hand, CallbackInfo info)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;

        if (player == null)
        {
            return;
        }

        PovPlaybackFrame pov = PovPlaybackFrame.current(client.getRenderTickCounter().getTickProgress(false));

        if (pov != null && pov.hands() && PovArmRenderer.render(pov, player, matrices, light, hand == Hand.MAIN_HAND))
        {
            info.cancel();
            return;
        }

        Morph morph = Morph.getMorph(player);

        if (morph != null)
        {
            Form form = morph.getForm();

            if (form != null)
            {
                FormRenderer renderer = FormUtilsClient.getRenderer(form);

                if (renderer != null && renderer.renderArm(matrices, light, player, hand))
                {
                    info.cancel();
                }
            }
        }
    }
}
