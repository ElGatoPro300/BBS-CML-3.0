package mchorse.bbs_mod.mixin.client;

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
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(PlayerRenderer.class)
public class PlayerEntityRendererMixin
{
    @Inject(method = "getRenderOffset(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;)Lnet/minecraft/world/phys/Vec3;", at = @At("HEAD"), cancellable = true)
    public void onPositionOffset(PlayerRenderState state, CallbackInfoReturnable<Vec3> info)
    {
        AbstractClientPlayer player = Minecraft.getInstance().player;

        if (player != null)
        {
            Morph morph = Morph.getMorph(player);

            if (morph != null && morph.getForm() != null)
            {
                info.setReturnValue(Vec3.ZERO);
            }
        }
    }

    @WrapMethod(method = "renderHand")
    private void bbs$renderArm(PoseStack matrices, MultiBufferSource vertexConsumers, int light, ResourceLocation playerTexture,
        ModelPart arm, boolean sleeve, Operation<Void> original)
    {
        Minecraft client = Minecraft.getInstance();
        AbstractClientPlayer player = client.player;

        if (player == null)
        {
            original.call(matrices, vertexConsumers, light, playerTexture, arm, sleeve);

            return;
        }

        PovPlaybackFrame pov = PovPlaybackFrame.current(client.gameRenderer.getMainCamera().getPartialTickTime());
        PlayerModel model = ((PlayerRenderer) (Object) this).getModel();
        boolean right = model.rightArm == arm;

        if (pov == null || !pov.hands())
        {
            if (this.bbs$renderMorphArm(matrices, light, player, right) == null)
            {
                original.call(matrices, vertexConsumers, light, playerTexture, arm, sleeve);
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
                original.call(matrices, vertexConsumers, light, playerTexture, arm, sleeve);

                if (editor != null)
                {
                    ModelPart sleevePart = right ? model.rightSleeve : model.leftSleeve;
                    editor.captureArm(pov, right, base, light, PovVanillaArmMesh.capture(arm, sleevePart, playerTexture), null);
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
