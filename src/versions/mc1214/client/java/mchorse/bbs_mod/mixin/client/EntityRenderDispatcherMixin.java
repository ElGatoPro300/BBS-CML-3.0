package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.actions.RecordedWorldItem;
import mchorse.bbs_mod.client.renderer.MorphRenderer;
import mchorse.bbs_mod.film.capture.CapturedEntityHider;
import mchorse.bbs_mod.forms.renderers.mob.MobMotionSync;
import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import org.joml.Quaternionf;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin
{
    /** The entities of the world that a film plays with replays are not seen twice. */
    @Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z", at = @At("HEAD"), cancellable = true)
    private void bbs$hideCapturedEntity(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> info)
    {
        MatteWorld world = MatteWorld.current();

        if (CapturedEntityHider.hides(entity) || world != null && world.hides(entity))
        {
            info.setReturnValue(false);
        }
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/Entity;DDDFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void bbs$hideRemovedRecordedItem(Entity entity, double x, double y, double z,
        float tickDelta, PoseStack matrices, MultiBufferSource consumers, int light, CallbackInfo info)
    {
        if (entity instanceof RecordedWorldItem recorded && recorded.bbs$isRecorded() && entity.isInvisible())
        {
            info.cancel();
        }
    }

    @WrapOperation(
        method = "render(Lnet/minecraft/world/entity/Entity;DDDFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/EntityRenderer;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
        )
    )
    private <E extends Entity, S extends EntityRenderState> void wrapRender(
        EntityRenderer<E, S> renderer, S state,
        PoseStack matrices, MultiBufferSource vcp, int light,
        Operation<Void> original,
        @Local(argsOnly = true) E entity,
        @Local(argsOnly = true, ordinal = 0) float tickDelta
    ) {
        if (entity instanceof AbstractClientPlayer player)
        {
            if (MorphRenderer.renderPlayer(player, 0F, tickDelta, matrices, vcp, light))
            {
                return;
            }
        }
        else if (entity instanceof LivingEntity livingEntity && state instanceof LivingEntityRenderState livingState)
        {
            float whiteOverlayProgress = 0;

            if (renderer instanceof LivingEntityRendererInvoker invoker)
            {
                whiteOverlayProgress = invoker.bbs$getAnimationCounter(livingState);
            }

            int o = LivingEntityRenderer.getOverlayCoords(livingState, whiteOverlayProgress);

            if (MorphRenderer.renderLivingEntity(livingEntity, livingState.yRot, tickDelta, matrices, vcp, light, o))
            {
                return;
            }
        }

        original.call(renderer, state, matrices, vcp, light);
    }

    /**
     * The hitbox of the game (F3 + B) never turns: it is drawn in the world axes, only its line of sight follows the mob. A mob
     * of a form is drawn inside the matrix of the film, which is turned with the replay, so the boxes would turn with it. Here
     * that turn is taken back for the boxes and given to the line of sight, which is read from the yaw of the entity.
     */
    @WrapOperation(
        method = "render(Lnet/minecraft/world/entity/Entity;DDDFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/EntityRenderer;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;renderHitbox(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/world/entity/Entity;FFFF)V"
        )
    )
    private static void bbs$keepHitboxAxes(PoseStack matrices, VertexConsumer vertices, Entity entity, float tickDelta, float red, float green, float blue, Operation<Void> original)
    {
        /* The box of the entity of the world is the real one, the mob of its form would only add a second one */
        if (MobMotionSync.standsForWorldEntity(entity))
        {
            return;
        }

        Quaternionf turn = matrices.last().pose().getNormalizedRotation(new Quaternionf());
        float angle = (float) Math.atan2(2D * (turn.w * turn.y + turn.x * turn.z), 1D - 2D * (turn.y * turn.y + turn.z * turn.z));

        if (Math.abs(angle) < 1.0E-4F && MobMotionSync.lookYaw(entity, tickDelta) == null)
        {
            original.call(matrices, vertices, entity, tickDelta, red, green, blue);

            return;
        }

        float degrees = (float) Math.toDegrees(angle);
        float yaw = entity.getYRot();
        float prevYaw = entity.yRotO;
        float[] recorded = MobMotionSync.lookYaw(entity, tickDelta);
        LivingEntity living = entity instanceof LivingEntity l ? l : null;
        float head = living == null ? 0F : living.getYHeadRot();
        float prevHead = living == null ? 0F : living.yHeadRotO;

        matrices.pushPose();
        matrices.mulPose(new Quaternionf().rotationY(-angle));

        /* The line of sight is what was recorded, as in a real entity (a living one looks along its head); without it, the turn of the form */
        float lookYaw = recorded != null ? recorded[0] : yaw - degrees;
        float lookHead = recorded != null ? recorded[1] : head - degrees;

        entity.setYRot(lookYaw);
        entity.yRotO = lookYaw;

        if (living != null)
        {
            living.setYHeadRot(lookHead);
            living.yHeadRotO = lookHead;
        }

        try
        {
            original.call(matrices, vertices, entity, tickDelta, red, green, blue);
        }
        finally
        {
            entity.setYRot(yaw);
            entity.yRotO = prevYaw;

            if (living != null)
            {
                living.setYHeadRot(head);
                living.yHeadRotO = prevHead;
            }

            matrices.popPose();
        }
    }
}
