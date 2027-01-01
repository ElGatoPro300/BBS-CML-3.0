package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class PovGuiScreenMixin
{
    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void bbs$keepGuiReplaySurface(float delta, CallbackInfo info)
    {
        Minecraft client = Minecraft.getInstance();
        if (client.isSameThread() && client.player instanceof PovGuiPlayer)
        {
            info.cancel();
        }
    }

}
