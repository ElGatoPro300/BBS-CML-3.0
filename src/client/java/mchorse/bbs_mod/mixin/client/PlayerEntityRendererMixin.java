package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.MorphRenderer;
import mchorse.bbs_mod.film.pov.PovAnchorPlayback;
import mchorse.bbs_mod.film.pov.PovArmRenderer;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.film.pov.PovVanillaArmMesh;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderer;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.ui.film.pov.FilmPovHandEditor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(PlayerRenderer.class)
public class PlayerEntityRendererMixin
{
    @Unique
    private boolean bbs$posingPovArm;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    public void onRender(AbstractClientPlayer abstractClientPlayerEntity, float f, float g, PoseStack matrixStack, MultiBufferSource vertexConsumerProvider, int i, CallbackInfo info)
    {
        if (MorphRenderer.renderPlayer(abstractClientPlayerEntity, f, g, matrixStack, vertexConsumerProvider, i))
        {
            info.cancel();
        }
    }

    @Inject(method = "getRenderOffset", at = @At("HEAD"), cancellable = true)
    public void onPositionOffset(AbstractClientPlayer abstractClientPlayerEntity, float f, CallbackInfoReturnable<Vec3> info)
    {
        Morph morph = Morph.getMorph(abstractClientPlayerEntity);

        if (morph != null && morph.getForm() != null)
        {
            info.setReturnValue(Vec3.ZERO);
        }
    }

    @WrapMethod(method = "renderHand")
    private void bbs$renderArm(PoseStack matrices, MultiBufferSource vertexConsumers, int light, AbstractClientPlayer player, ModelPart arm, ModelPart sleeve, Operation<Void> original)
    {
        Minecraft client = Minecraft.getInstance();
        PovPlaybackFrame pov = player == client.player
            ? PovPlaybackFrame.current(client.gameRenderer.getMainCamera().getPartialTickTime()) : null;

        boolean right = ((PlayerRenderer) (Object) this).getModel().rightArm == arm;
        if (pov == null || !pov.hands())
        {
            if (this.bbs$renderMorphArm(matrices, light, player, right) == null)
            {
                original.call(matrices, vertexConsumers, light, player, arm, sleeve);
            }
            return;
        }

        PovAnchorPlayback.captureArm(pov, right, matrices.last().pose());

        if (!PovArmRenderer.visible(pov, right))
        {
            return;
        }

        FilmPovHandEditor editor = FilmPovHandEditor.capturing(pov);
        Matrix4f base = editor == null ? null : editor.captureBase(matrices);
        matrices.pushPose();
        try
        {
            PovArmRenderer.applyArmPose(pov, matrices, right);
            if (PovArmRenderer.renderPlayback(pov, player, matrices, light, right))
            {
                if (editor != null && PovArmRenderer.supportsModelPicking(pov))
                {
                    editor.captureArm(pov, right, base, light, null, null);
                }
                return;
            }

            FormRenderer<?> morph = this.bbs$renderMorphArm(matrices, light, player, right);
            if (morph == null)
            {
                boolean previous = this.bbs$posingPovArm;
                this.bbs$posingPovArm = true;
                try
                {
                    original.call(matrices, vertexConsumers, light, player, arm, sleeve);
                }
                finally
                {
                    this.bbs$posingPovArm = previous;
                }
                if (editor != null)
                {
                    editor.captureArm(pov, right, base, light, PovVanillaArmMesh.capture(arm, sleeve, player.getSkin().texture()), null);
                }
            }
            else if (editor != null && morph instanceof ModelFormRenderer)
            {
                editor.captureArm(pov, right, base, light, null, morph.getForm());
            }
        }
        finally
        {
            matrices.popPose();
        }
    }

    @WrapOperation(method = "setModelProperties", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/AbstractClientPlayer;isSpectator()Z"))
    private boolean bbs$hideSpectatorModel(AbstractClientPlayer player, Operation<Boolean> original)
    {
        /* Film may use a spectator as the viewer of a different replay's visible hands. */
        return !this.bbs$posingPovArm && original.call(player);
    }

    @Unique
    private FormRenderer<?> bbs$renderMorphArm(PoseStack matrices, int light, AbstractClientPlayer player, boolean right)
    {
        Morph morph = Morph.getMorph(player);

        if (morph != null)
        {
            Form form = morph.getForm();

            if (form != null)
            {
                FormRenderer renderer = FormUtilsClient.getRenderer(form);
                InteractionHand hand = right ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;

                if (renderer != null && renderer.renderArm(matrices, light, player, hand))
                {
                    return renderer;
                }
            }
        }
        return null;
    }
}
