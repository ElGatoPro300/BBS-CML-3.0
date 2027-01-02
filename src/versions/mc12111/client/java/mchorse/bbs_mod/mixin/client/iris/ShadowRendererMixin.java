package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.views.SceneViewContext;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.fabricmc.fabric.impl.client.rendering.world.WorldRenderContextImpl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.state.LevelRenderState;

import net.irisshaders.iris.mixin.LevelRendererAccessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import com.mojang.blaze3d.vertex.PoseStack;

/** Replays are not world entities, so Iris must submit them explicitly to its shadow pass. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
public class ShadowRendererMixin
{
    @Shadow
    private LevelRenderState levelRenderState;

    @Unique
    private final WorldRenderContextImpl bbs$shadowContext = new WorldRenderContextImpl();

    @Inject(method = "renderEntities", at = @At("RETURN"))
    private void bbs$renderReplayShadows(LevelRendererAccessor renderer, EntityRenderDispatcher entities,
        MultiBufferSource.BufferSource consumers, PoseStack matrices, float tickDelta, Frustum frustum,
        double x, double y, double z, CallbackInfoReturnable<Integer> info)
    {
        Minecraft client = Minecraft.getInstance();
        this.bbs$shadowContext.prepare(client.gameRenderer, client.levelRenderer, this.levelRenderState, null,
            client.gameRenderer.getFeatureRenderDispatcher().getSubmitNodeStorage(), FormUtilsClient.getProvider());
        this.bbs$shadowContext.setMatrixStack(matrices);

        SceneContext scene = SceneViewContext.wrap(this.bbs$shadowContext);

        try (RenderPassState state = new RenderPassState())
        {
            if (client.screen instanceof UIScreen screen)
            {
                screen.renderInWorld(scene);
            }
            for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
            {
                controller.renderShadowCasters(scene);
            }
            if (BBSModClient.getFilms().getRecorder() != null)
            {
                BBSModClient.getFilms().getRecorder().renderShadowCasters(scene);
            }
            FormUtilsClient.getProvider().endBatch();
        }
    }

    /** The terrain that the chroma sky hides casts no shadow: the pack draws it apart from the one that is seen. */
    @ModifyExpressionValue(method = "renderShadows", at = @At(value = "FIELD", target = "Lnet/irisshaders/iris/shadows/ShadowRenderer;shouldRenderTerrain:Z"), remap = false)
    private boolean bbs$hideChromaTerrain(boolean shown)
    {
        return shown && (!BBSRendering.isChromaSkyEnabled() || BBSRendering.isChromaSkyTerrain());
    }

    @ModifyExpressionValue(method = "renderShadows", at = @At(value = "FIELD", target = "Lnet/irisshaders/iris/shadows/ShadowRenderer;shouldRenderTranslucent:Z"), remap = false)
    private boolean bbs$hideChromaWater(boolean shown)
    {
        return this.bbs$hideChromaTerrain(shown);
    }
}
