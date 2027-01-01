package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovSystemToastText;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SystemToast.class)
public abstract class PovSystemToastTextMixin implements PovSystemToastText
{
    @Unique
    private Component bbs$povDescription;

    @Inject(method = "multiline", at = @At("RETURN"))
    private static void bbs$captureWrapped(Minecraft client, SystemToast.SystemToastIds type, Component title, Component description,
        CallbackInfoReturnable<SystemToast> info)
    {
        ((PovSystemToastText) info.getReturnValue()).bbs$povDescription(description);
    }

    @Inject(method = "<init>(Lnet/minecraft/client/gui/components/toasts/SystemToast$SystemToastIds;Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/Component;)V", at = @At("RETURN"))
    private void bbs$captureDescription(SystemToast.SystemToastIds type, Component title, Component description, CallbackInfo info)
    {
        this.bbs$povDescription(description);
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void bbs$updateDescription(Component title, Component description, CallbackInfo info)
    {
        this.bbs$povDescription(description);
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
