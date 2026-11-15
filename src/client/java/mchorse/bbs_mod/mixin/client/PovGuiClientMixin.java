package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class PovGuiClientMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void bbs$blockGuiReplayNavigation(Screen screen, CallbackInfo info)
    {
        MinecraftClient client = (MinecraftClient) (Object) this;
        if (client.isOnThread() && client.player instanceof PovGuiPlayer player)
        {
            player.blockScreen();
            info.cancel();

        }
    }

}
