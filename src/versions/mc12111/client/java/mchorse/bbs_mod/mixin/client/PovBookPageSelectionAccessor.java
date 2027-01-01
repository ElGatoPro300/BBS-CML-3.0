package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.MultilineTextField;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MultilineTextField.class)
public interface PovBookPageSelectionAccessor
{
    @Accessor("selectCursor")
    int bbs$getPovSelectionAnchor();
}
