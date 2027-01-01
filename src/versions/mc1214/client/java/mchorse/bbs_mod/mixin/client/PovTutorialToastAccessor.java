package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.TutorialToast;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TutorialToast.class)
public interface PovTutorialToastAccessor
{
    @Accessor("icon")
    TutorialToast.Icons bbs$getPovTutorialType();

    @Accessor("progress")
    float bbs$getPovTutorialProgress();

    @Accessor("progressable")
    boolean bbs$hasPovTutorialProgress();
}
