package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.pov.gui.PovGuiPlayer;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class PovGuiClientMixin
{
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void bbs$blockGuiReplayNavigation(Screen screen, CallbackInfo info)
    {
        Minecraft client = Minecraft.getInstance();
        if (client.isSameThread() && client.player instanceof PovGuiPlayer player)
        {
            player.blockScreen();
            info.cancel();
            return;
        }

        if (SceneRenderBackend.currentScreen() != screen)
        {
            BBSModClient.getWindows().closeAll();
        }
    }

}
