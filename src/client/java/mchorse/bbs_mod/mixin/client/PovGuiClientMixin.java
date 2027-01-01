package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class PovGuiClientMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void bbs$blockGuiReplayNavigation(Screen screen, CallbackInfo info)
    {
        Minecraft client = (Minecraft) (Object) this;
        if (client.isSameThread() && client.player instanceof PovGuiPlayer player)
        {
            player.blockScreen();
            info.cancel();

        }
    }

}
