package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.camera.clips.misc.SkyCurves;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The colors that a film gives to the sky and the clouds. */
@Mixin(ClientLevel.class)
public class SkyColorsMixin
{
    @Inject(method = "getSkyColor", at = @At("HEAD"), cancellable = true)
    private void bbs$getSkyColor(Vec3 camera, float delta, CallbackInfoReturnable<Vec3> info)
    {
        bbs$replace(SkyCurves.SKY_COLOR, info);
    }

    @Inject(method = "getCloudColor", at = @At("HEAD"), cancellable = true)
    private void bbs$getCloudsColor(float delta, CallbackInfoReturnable<Vec3> info)
    {
        bbs$replace(SkyCurves.CLOUDS_COLOR, info);
    }

    @Unique
    private static void bbs$replace(String id, CallbackInfoReturnable<Vec3> info)
    {
        Integer argb = BBSRendering.getSkyColor(id);

        if (argb != null)
        {
            Color color = Color.rgba(argb);

            info.setReturnValue(new Vec3(color.r, color.g, color.b));
        }
    }
}
