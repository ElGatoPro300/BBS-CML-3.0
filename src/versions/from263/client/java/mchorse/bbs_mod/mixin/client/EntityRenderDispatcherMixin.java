package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.actions.RecordedWorldItem;
import mchorse.bbs_mod.bridge.IEntityRenderState;
import mchorse.bbs_mod.client.renderer.MorphRenderer;
import mchorse.bbs_mod.film.capture.CapturedEntityHider;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin
{
    /** The entities of the world that a film plays with replays are not seen twice. */
    @Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z", at = @At("HEAD"), cancellable = true)
    private void bbs$hideCapturedEntity(Entity entity, Frustum frustum, double x, double y, double z, float partialTick, CallbackInfoReturnable<Boolean> info)
    {
        MatteWorld world = MatteWorld.current();

        if (CapturedEntityHider.hides(entity) || world != null && world.hides(entity))
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true)
    private void bbs$hideRemovedRecordedItem(EntityRenderState state, CameraRenderState camera,
        double x, double y, double z, PoseStack matrices, SubmitNodeCollector queue, CallbackInfo info)
    {
        Entity entity = state instanceof IEntityRenderState accessor ? accessor.bbs$getEntity() : null;
        if (entity instanceof RecordedWorldItem recorded && recorded.bbs$isRecorded() && entity.isInvisible())
        {
            info.cancel();
        }
    }

    @WrapOperation(
        method = "submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDDLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V"
        )
    )
    private void wrapRender(
        EntityRenderer renderer, EntityRenderState state,
        PoseStack matrices, SubmitNodeCollector queue, CameraRenderState cameraState,
        Operation<Void> original
    )
    {
        Entity entity = state instanceof IEntityRenderState accessor ? accessor.bbs$getEntity() : null;

        if (entity instanceof LivingEntity livingEntity && state instanceof LivingEntityRenderState livingState)
        {
            float whiteOverlayProgress = 0F;

            if (renderer instanceof LivingEntityRendererInvoker invoker)
            {
                whiteOverlayProgress = invoker.bbs$getAnimationCounter(livingState);
            }

            int u = OverlayTexture.u(whiteOverlayProgress);
            int v = OverlayTexture.v(livingEntity.hurtTime > 0 || livingEntity.deathTime > 0);
            int o = u | (v << 16);
            CustomVertexConsumerProvider vcp = FormUtilsClient.getProvider();
            int light = livingState.lightCoords;
            float tickDelta = ((IEntityRenderState) state).bbs$getTickDelta();

            if (livingEntity instanceof AbstractClientPlayer player
                && MorphRenderer.renderPlayer(player, livingState, tickDelta, matrices, vcp, light))
            {
                return;
            }

            if (MorphRenderer.renderLivingEntity(livingEntity, livingState.bodyRot, tickDelta, matrices, vcp, light, o))
            {
                return;
            }
        }

        original.call(renderer, state, matrices, queue, cameraState);
    }
}
