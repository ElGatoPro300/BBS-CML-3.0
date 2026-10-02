package mchorse.bbs_mod.mixin.client.iris;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.fabricmc.fabric.impl.client.rendering.world.WorldRenderContextImpl;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;

import net.irisshaders.iris.mixin.LevelRendererAccessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replays are not world entities, so Iris must submit them explicitly to its shadow pass. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.shadows.ShadowRenderer", remap = false)
public class ShadowRendererMixin
{
    @Shadow
    private WorldRenderState levelRenderState;

    @Unique
    private final WorldRenderContextImpl bbs$shadowContext = new WorldRenderContextImpl();

    @Inject(method = "renderEntities", at = @At("RETURN"))
    private void bbs$renderReplayShadows(LevelRendererAccessor renderer, EntityRenderManager entities,
        VertexConsumerProvider.Immediate consumers, MatrixStack matrices, float tickDelta, Frustum frustum,
        double x, double y, double z, CallbackInfoReturnable<Integer> info)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        this.bbs$shadowContext.prepare(client.gameRenderer, client.worldRenderer, this.levelRenderState, null,
            client.gameRenderer.getEntityRenderDispatcher().getQueue(), FormUtilsClient.getProvider());
        this.bbs$shadowContext.setMatrixStack(matrices);
        try (RenderPassState state = new RenderPassState())
        {
            if (client.currentScreen instanceof UIScreen screen)
            {
                screen.renderInWorld(this.bbs$shadowContext);
            }
            for (BaseFilmController controller : BBSModClient.getFilms().getControllers())
            {
                controller.renderShadowCasters(this.bbs$shadowContext);
            }
            if (BBSModClient.getFilms().getRecorder() != null)
            {
                BBSModClient.getFilms().getRecorder().renderShadowCasters(this.bbs$shadowContext);
            }
            FormUtilsClient.getProvider().draw();
        }
    }
}
