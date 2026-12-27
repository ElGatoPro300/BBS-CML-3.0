package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IEntityRenderState;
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
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.joml.Matrix4f;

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

    @WrapMethod(method = "renderArm")
    private void bbs$renderArm(MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, int light, Identifier playerTexture,
        ModelPart arm, boolean sleeve, Operation<Void> original)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        AbstractClientPlayerEntity player = client.player;

        if (player == null)
        {
            original.call(matrices, renderCommandQueue, light, playerTexture, arm, sleeve);

            return;
        }

        PovPlaybackFrame pov = PovPlaybackFrame.current(client.getRenderTickCounter().getTickProgress(false));
        PlayerEntityModel model = (PlayerEntityModel) ((PlayerEntityRenderer) (Object) this).getModel();
        boolean right = model.rightArm == arm;

        if (pov == null || !pov.hands())
        {
            if (this.bbs$renderMorphArm(matrices, light, player, right) == null)
            {
                original.call(matrices, renderCommandQueue, light, playerTexture, arm, sleeve);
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
                original.call(matrices, renderCommandQueue, light, playerTexture, arm, sleeve);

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
            matrices.pop();
        }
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
