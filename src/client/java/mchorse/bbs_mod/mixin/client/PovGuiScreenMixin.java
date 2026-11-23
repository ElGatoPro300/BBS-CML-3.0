package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class PovGuiScreenMixin
{
    @Inject(method = "applyBlur", at = @At("HEAD"), cancellable = true)
    private void bbs$keepGuiReplaySurface(float delta, CallbackInfo info)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.isOnThread() && client.player instanceof PovGuiPlayer)
        {
            info.cancel();
        }
    }

}
