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

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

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

@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin
{
    @Unique
    private boolean bbs$posingPovArm;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    public void onRender(AbstractClientPlayerEntity abstractClientPlayerEntity, float f, float g, MatrixStack matrixStack, VertexConsumerProvider vertexConsumerProvider, int i, CallbackInfo info)
    {
        if (MorphRenderer.renderPlayer(abstractClientPlayerEntity, f, g, matrixStack, vertexConsumerProvider, i))
        {
            info.cancel();
        }
    }

    @Inject(method = "getPositionOffset", at = @At("HEAD"), cancellable = true)
    public void onPositionOffset(AbstractClientPlayerEntity abstractClientPlayerEntity, float f, CallbackInfoReturnable<Vec3d> info)
    {
        Morph morph = Morph.getMorph(abstractClientPlayerEntity);

        if (morph != null && morph.getForm() != null)
        {
            info.setReturnValue(Vec3d.ZERO);
        }
    }

    @WrapMethod(method = "renderArm")
    private void bbs$renderArm(MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, AbstractClientPlayerEntity player, ModelPart arm, ModelPart sleeve, Operation<Void> original)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        PovPlaybackFrame pov = player == client.player
            ? PovPlaybackFrame.current(client.gameRenderer.getCamera().getLastTickDelta()) : null;

        boolean right = ((PlayerEntityRenderer) (Object) this).getModel().rightArm == arm;
        if (pov == null || !pov.hands())
        {
            if (this.bbs$renderMorphArm(matrices, light, player, right) == null)
            {
                original.call(matrices, vertexConsumers, light, player, arm, sleeve);
            }
            return;
        }

        PovAnchorPlayback.captureArm(pov, right, matrices.peek().getPositionMatrix());

        if (!PovArmRenderer.visible(pov, right))
        {
            return;
        }

        FilmPovHandEditor editor = FilmPovHandEditor.capturing(pov);
        Matrix4f base = editor == null ? null : editor.captureBase(matrices);
        matrices.push();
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
                    editor.captureArm(pov, right, base, light, PovVanillaArmMesh.capture(arm, sleeve, player.getSkinTextures().texture()), null);
                }
            }
            else if (editor != null && morph instanceof ModelFormRenderer)
            {
                editor.captureArm(pov, right, base, light, null, morph.getForm());
            }
        }
        finally
        {
            matrices.pop();
        }
    }

    @WrapOperation(method = "setModelPose", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/network/AbstractClientPlayerEntity;isSpectator()Z"))
    private boolean bbs$hideSpectatorModel(AbstractClientPlayerEntity player, Operation<Boolean> original)
    {
        /* Film may use a spectator as the viewer of a different replay's visible hands. */
        return !this.bbs$posingPovArm && original.call(player);
    }

    @Unique
    private FormRenderer<?> bbs$renderMorphArm(MatrixStack matrices, int light, AbstractClientPlayerEntity player, boolean right)
    {
        Morph morph = Morph.getMorph(player);

        if (morph != null)
        {
            Form form = morph.getForm();

            if (form != null)
            {
                FormRenderer renderer = FormUtilsClient.getRenderer(form);
                Hand hand = right ? Hand.MAIN_HAND : Hand.OFF_HAND;

                if (renderer != null && renderer.renderArm(matrices, light, player, hand))
                {
                    return renderer;
                }
            }
        }
        return null;
    }
}
