package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.util.FormattedCharSequence;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(TutorialToast.class)
public interface PovTutorialToastAccessor
{
    @Accessor("icon")
    TutorialToast.Icons bbs$getType();

    @Accessor("lines")
    List<FormattedCharSequence> bbs$getLines();

    @Accessor("progressable")
    boolean bbs$hasProgressBar();

    @Accessor("progress")
    float bbs$getProgress();
}
