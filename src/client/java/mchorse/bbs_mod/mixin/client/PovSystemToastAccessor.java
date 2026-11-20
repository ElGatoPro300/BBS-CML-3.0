package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(SystemToast.class)
public interface PovSystemToastAccessor
{
    @Accessor("title")
    Component bbs$getPovSystemTitle();

    @Accessor("lines")
    List<FormattedCharSequence> bbs$getPovSystemLines();
}
