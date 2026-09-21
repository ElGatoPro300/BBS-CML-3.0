package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.renderer.MorphRenderer;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin
{
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    public <E extends Entity> void onRender(
        E entity, double x, double y, double z, float tickDelta,
        MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light,
        CallbackInfo info
    ) {
        if (entity instanceof LivingEntity livingEntity)
        {
            int o = OverlayTexture.DEFAULT_UV;

            if (MorphRenderer.renderLivingEntity(livingEntity, 0F, tickDelta, matrices, vertexConsumers, light, o))
            {
                info.cancel();
            }
        }
    }
}
