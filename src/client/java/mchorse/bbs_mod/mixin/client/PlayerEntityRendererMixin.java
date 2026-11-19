package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IEntityRenderState;
import mchorse.bbs_mod.film.pov.PovArmRenderer;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(AvatarRenderer.class)
public class PlayerEntityRendererMixin
{
    @Inject(method = "getRenderOffset(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    public void onPositionOffset(AvatarRenderState state, CallbackInfoReturnable<Vec3> info)
    {
        Entity player = ((IEntityRenderState) state).bbs$getEntity();

        if (player != null)
        {
            Morph morph = Morph.getMorph(player);

            if (morph != null && morph.getForm() != null)
            {
                info.setReturnValue(Vec3.ZERO);
            }
        }
    }

    @Inject(method = "renderRightHand", at = @At("HEAD"), cancellable = true)
    public void onRenderRightArm(PoseStack matrices, SubmitNodeCollector renderCommandQueue, int light, Identifier playerTexture, boolean sleeve, CallbackInfo info)
    {
        this.renderArm(matrices, light, InteractionHand.MAIN_HAND, info);
    }

    @Inject(method = "renderLeftHand", at = @At("HEAD"), cancellable = true)
    public void onRenderLeftArm(PoseStack matrices, SubmitNodeCollector renderCommandQueue, int light, Identifier playerTexture, boolean sleeve, CallbackInfo info)
    {
        this.renderArm(matrices, light, InteractionHand.OFF_HAND, info);
    }

    private void renderArm(PoseStack matrices, int light, InteractionHand hand, CallbackInfo info)
    {
        Minecraft client = Minecraft.getInstance();
        AbstractClientPlayer player = client.player;

        if (player == null)
        {
            return;
        }

        PovPlaybackFrame pov = PovPlaybackFrame.current(client.getDeltaTracker().getGameTimeDeltaPartialTick(false));

        if (pov != null && pov.hands() && PovArmRenderer.render(pov, player, matrices, light, hand == InteractionHand.MAIN_HAND))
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
