package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.EditBox;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EditBox.class)
public interface PovTextFieldAccessor
{
    @Accessor("selectionEnd")
    int bbs$getPovSelectionEnd();

    @Accessor("suggestion")
    String bbs$getPovSuggestion();
}
