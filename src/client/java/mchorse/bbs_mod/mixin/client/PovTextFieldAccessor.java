package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.widget.TextFieldWidget;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextFieldWidget.class)
public interface PovTextFieldAccessor
{
    @Accessor("selectionEnd")
    int bbs$getPovSelectionEnd();

    @Accessor("suggestion")
    String bbs$getPovSuggestion();
}
