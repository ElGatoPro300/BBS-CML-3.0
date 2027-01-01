package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.bridge.IEntityRenderState;
import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.PoseStack;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity>
{
    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    public void onRenderLabelIfPresent(EntityRenderState state, PoseStack matrices, SubmitNodeCollector renderCommandQueue, CameraRenderState cameraRenderState, CallbackInfo info)
    {
        if (FormUtilsClient.getCurrentForm() instanceof MobForm form && form.isPlayer())
        {
            info.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    public void onUpdateRenderState(Entity entity, EntityRenderState state, float tickDelta, CallbackInfo info)
    {
        if (state instanceof IEntityRenderState accessor)
        {
            accessor.bbs$setEntity(entity);
            accessor.bbs$setTickDelta(tickDelta);
        }
    }

    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void bbs$applyDynamicEntityLight(T entity, float tickDelta, CallbackInfoReturnable<Integer> cir)
    {
        Vec3 pos = entity.getEyePosition(tickDelta);
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToPackedLightmap(original, pos.x, pos.y, pos.z);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }
}
