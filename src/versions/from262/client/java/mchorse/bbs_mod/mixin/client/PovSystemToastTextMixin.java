package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovSystemToastText;

import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SystemToast.class)
public abstract class PovSystemToastTextMixin implements PovSystemToastText
{
    @Unique
    private Component bbs$povTitle;

    @Unique
    private Component bbs$povDescription;

    @Inject(method = "<init>(Lnet/minecraft/client/gui/components/toasts/SystemToast$SystemToastId;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;)V", at = @At("RETURN"))
    private void bbs$captureText(SystemToast.SystemToastId type, Component title, Component description, CallbackInfo info)
    {
        this.bbs$povTitle(title);
        this.bbs$povDescription(description);
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void bbs$updateText(Component title, Component description, CallbackInfo info)
    {
        this.bbs$povTitle(title);
        this.bbs$povDescription(description);
    }

    @Override
    public Component bbs$povTitle()
    {
        return this.bbs$povTitle;
    }

    @Override
    public void bbs$povTitle(Component title)
    {
        this.bbs$povTitle = title == null ? null : title.copy();
    }

    @Override
    public Component bbs$povDescription()
    {
        return this.bbs$povDescription;
    }

    @Override
    public void bbs$povDescription(Component description)
    {
        this.bbs$povDescription = description == null ? null : description.copy();
    }
}
