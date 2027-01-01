package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.client.lighting.BBSDynamicLights;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.MobForm;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity>
{
    @Inject(method = "renderNameTag", at = @At("HEAD"), cancellable = true)
    public void onRenderLabelIfPresent(CallbackInfo info)
    {
        if (FormUtilsClient.getCurrentForm() instanceof MobForm form && form.isPlayer())
        {
            info.cancel();
        }
    }

    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void bbs$applyDynamicEntityLight(T entity, float tickDelta, CallbackInfoReturnable<Integer> cir)
    {
        Vec3 pos = entity.getLightProbePosition(tickDelta);
        int original = cir.getReturnValue();
        int updated = BBSDynamicLights.applyToPackedLightmap(original, pos.x, pos.y, pos.z);

        if (updated != original)
        {
            cir.setReturnValue(updated);
        }
    }
}
