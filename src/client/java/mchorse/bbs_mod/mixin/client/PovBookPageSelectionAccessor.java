package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.EditBox;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EditBox.class)
public interface PovBookPageSelectionAccessor
{
    @Accessor("selectionEnd")
    int bbs$getPovSelectionAnchor();
}
