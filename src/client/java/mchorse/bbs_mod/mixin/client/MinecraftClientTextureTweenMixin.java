package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.graphics.texture.tween.TextureTweenManager;

import net.minecraft.client.MinecraftClient;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Waiting frames during disconnect can recreate textures after the networking cleanup. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientTextureTweenMixin
{
    @Inject(method = "disconnect(Lnet/minecraft/client/gui/screen/Screen;)V", at = @At("RETURN"))
    private void bbs$releaseDisconnectedTweens(CallbackInfo ci)
    {
        TextureTweenManager.get().invalidateAll();
    }
}
