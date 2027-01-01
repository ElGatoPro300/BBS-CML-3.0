package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.actions.RecordedWorldItem;
import mchorse.bbs_mod.bridge.IEntityRenderState;
import mchorse.bbs_mod.client.renderer.MorphRenderer;
import mchorse.bbs_mod.film.capture.CapturedEntityHider;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(EntityRenderManager.class)
public class EntityRenderDispatcherMixin
{
    /** The entities of the world that a film plays with replays are not seen twice. */
    @Inject(method = "shouldRender(Lnet/minecraft/entity/Entity;Lnet/minecraft/client/render/Frustum;DDD)Z", at = @At("HEAD"), cancellable = true)
    private void bbs$hideCapturedEntity(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> info)
    {
        MatteWorld world = MatteWorld.current();

        if (CapturedEntityHider.hides(entity) || world != null && world.hides(entity))
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void bbs$hideRemovedRecordedItem(EntityRenderState state, CameraRenderState camera,
        double x, double y, double z, MatrixStack matrices, OrderedRenderCommandQueue queue, CallbackInfo info)
    {
        Entity entity = state instanceof IEntityRenderState accessor ? accessor.bbs$getEntity() : null;
        if (entity instanceof RecordedWorldItem recorded && recorded.bbs$isRecorded() && entity.isInvisible())
        {
            info.cancel();
        }
    }

    @WrapOperation(
        method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/EntityRenderer;render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V"
        )
    )
    private void wrapRender(
        EntityRenderer renderer, EntityRenderState state,
        MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState,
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

            int u = OverlayTexture.getU(whiteOverlayProgress);
            int v = OverlayTexture.getV(livingEntity.hurtTime > 0 || livingEntity.deathTime > 0);
            int o = u | (v << 16);
            CustomVertexConsumerProvider vcp = FormUtilsClient.getProvider();
            int light = livingState.light;
            float tickDelta = ((IEntityRenderState) state).bbs$getTickDelta();

            if (livingEntity instanceof AbstractClientPlayerEntity player
                && MorphRenderer.renderPlayer(player, livingState, tickDelta, matrices, vcp, light))
            {
                return;
            }

            if (MorphRenderer.renderLivingEntity(livingEntity, livingState.bodyYaw, tickDelta, matrices, vcp, light, o))
            {
                return;
            }
        }

        original.call(renderer, state, matrices, queue, cameraState);
    }
}
