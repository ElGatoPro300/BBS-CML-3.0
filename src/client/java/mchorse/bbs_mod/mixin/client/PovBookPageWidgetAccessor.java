package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.EditBox;
import net.minecraft.client.gui.widget.EditBoxWidget;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EditBoxWidget.class)
public interface PovBookPageWidgetAccessor
{
    @Accessor("editBox")
    EditBox bbs$getPovPageModel();
}
