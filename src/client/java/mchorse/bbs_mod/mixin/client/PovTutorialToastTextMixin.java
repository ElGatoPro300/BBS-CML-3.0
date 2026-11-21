package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.pov.PovTutorialToastText;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.toast.TutorialToast;
import net.minecraft.text.Text;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TutorialToast.class)
public class PovTutorialToastTextMixin implements PovTutorialToastText
{
    @Unique private Text bbs$title;
    @Unique private Text bbs$description;

    @Inject(method = "<init>(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/client/toast/TutorialToast$Type;Lnet/minecraft/text/Text;Lnet/minecraft/text/Text;ZI)V", at = @At("RETURN"))
    private void bbs$captureText(TextRenderer renderer, TutorialToast.Type type, Text title, Text description, boolean progress, int duration, CallbackInfo info)
    {
        this.bbs$title = title;
        this.bbs$description = description;
    }

    @Override
    public Text bbs$povTitle()
    {
        return this.bbs$title;
    }

    @Override
    public Text bbs$povDescription()
    {
        return this.bbs$description;
    }
}
