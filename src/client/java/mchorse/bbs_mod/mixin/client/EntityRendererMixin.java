package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IEntityRenderState;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;

import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity>
{
    @Inject(method = "renderLabelIfPresent", at = @At("HEAD"), cancellable = true)
    public void onRenderLabelIfPresent(EntityRenderState state, MatrixStack matrices, OrderedRenderCommandQueue renderCommandQueue, CameraRenderState cameraRenderState, CallbackInfo info)
    {
        if (FormUtilsClient.getCurrentForm() instanceof MobForm form && form.isPlayer())
        {
            info.cancel();
        }
    }

    @Inject(method = "updateRenderState", at = @At("HEAD"))
    public void onUpdateRenderState(Entity entity, EntityRenderState state, float tickDelta, CallbackInfo info)
    {
        if (state instanceof IEntityRenderState accessor)
        {
            accessor.bbs$setEntity(entity);
            accessor.bbs$setTickDelta(tickDelta);
        }
    }

    @Inject(method = "getLight", at = @At("RETURN"), cancellable = true)
    private void bbs$applyDynamicEntityLight(T entity, float tickDelta, CallbackInfoReturnable<Integer> cir)
    {
        Vec3d pos = entity.getClientCameraPosVec(tickDelta);
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToPackedLightmap(original, pos.x, pos.y, pos.z);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }
}
