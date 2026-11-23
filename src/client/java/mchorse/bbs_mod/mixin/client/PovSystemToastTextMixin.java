package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovSystemToastText;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;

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
    private Text bbs$povDescription;

    @Inject(method = "create", at = @At("RETURN"))
    private static void bbs$captureWrapped(MinecraftClient client, SystemToast.Type type, Text title, Text description,
        CallbackInfoReturnable<SystemToast> info)
    {
        ((PovSystemToastText) info.getReturnValue()).bbs$povDescription(description);
    }

    @Inject(method = "<init>(Lnet/minecraft/client/toast/SystemToast$Type;Lnet/minecraft/text/Text;Lnet/minecraft/text/Text;)V", at = @At("RETURN"))
    private void bbs$captureDescription(SystemToast.Type type, Text title, Text description, CallbackInfo info)
    {
        this.bbs$povDescription(description);
    }

    @Inject(method = "setContent", at = @At("HEAD"))
    private void bbs$updateDescription(Text title, Text description, CallbackInfo info)
    {
        this.bbs$povDescription(description);
    }

    @Override
    public Text bbs$povDescription()
    {
        return this.bbs$povDescription;
    }

    @Override
    public void bbs$povDescription(Text description)
    {
        this.bbs$povDescription = description == null ? null : description.copy();
    }
}
