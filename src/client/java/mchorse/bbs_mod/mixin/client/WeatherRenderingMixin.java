package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.ui.film.views.MatteWorld;

import net.minecraft.client.render.WeatherRendering;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only the rain and the snow: the pass they are drawn in also has the border of the world, and its target has to be written. */
@Mixin(WeatherRendering.class)
public class WeatherRenderingMixin
{
    @Inject(method = "renderPrecipitation(Lnet/minecraft/world/World;Lnet/minecraft/client/render/VertexConsumerProvider;IFLnet/minecraft/util/math/Vec3d;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$matteWeather(CallbackInfo info)
    {
        MatteWorld world = MatteWorld.current();

        if (world != null && world.hidesWeather())
        {
            info.cancel();
        }
    }
}
