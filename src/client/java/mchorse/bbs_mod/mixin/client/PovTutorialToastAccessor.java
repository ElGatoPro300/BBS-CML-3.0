package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.toast.TutorialToast;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TutorialToast.class)
public interface PovTutorialToastAccessor
{
    @Accessor("type")
    TutorialToast.Type bbs$getPovTutorialType();

    @Accessor("progress")
    float bbs$getPovTutorialProgress();

    @Accessor("hasProgressBar")
    boolean bbs$hasPovTutorialProgress();
}
