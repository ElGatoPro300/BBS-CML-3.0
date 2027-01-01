package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovTutorialToastText;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TutorialToast.class)
public class PovTutorialToastTextMixin implements PovTutorialToastText
{
    @Unique private Component bbs$title;
    @Unique private Component bbs$description;

    @Inject(method = "<init>(Lnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/components/toasts/TutorialToast$Icons;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;ZI)V", at = @At("RETURN"))
    private void bbs$captureText(Font renderer, TutorialToast.Icons type, Component title, Component description, boolean progress, int duration, CallbackInfo info)
    {
        this.bbs$title = title;
        this.bbs$description = description;
    }

    @Override
    public Component bbs$povTitle()
    {
        return this.bbs$title;
    }

    @Override
    public Component bbs$povDescription()
    {
        return this.bbs$description;
    }
}
