package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.ICameraController;
import mchorse.bbs_mod.camera.controller.PlayCameraController;
import mchorse.bbs_mod.film.pov.PovPlaybackFrame;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.model_blocks.UIModelBlockEditorMenu;
import mchorse.bbs_mod.ui.structurepicker.UIStructurePickerMenu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class InGameHudMixin
{
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At(value = "HEAD"), cancellable = true)
    public void render(GuiGraphicsExtractor drawContext, CallbackInfo info)
    {
        ICameraController current = BBSModClient.getCameraController().getCurrent();
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);

        if (current instanceof PlayCameraController || UIScreen.getCurrentMenu() instanceof UIModelBlockEditorMenu
            || UIScreen.getCurrentMenu() instanceof UIStructurePickerMenu
            || PovPlaybackFrame.current(partialTick) != null)
        {
            info.cancel();
        }
    }
}
