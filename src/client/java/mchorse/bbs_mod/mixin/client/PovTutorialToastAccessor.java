package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TutorialToast.class)
public interface PovTutorialToastAccessor
{
    @Accessor("icon")
    TutorialToast.Icons bbs$getPovTutorialType();

    @Accessor("title")
    Component bbs$getPovTutorialTitle();

    @Accessor("message")
    Component bbs$getPovTutorialDescription();

    @Accessor("progress")
    float bbs$getPovTutorialProgress();

    @Accessor("progressable")
    boolean bbs$hasPovTutorialProgress();
}
