package mchorse.bbs_mod.mixin.client;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.components.toasts.AdvancementToast;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AdvancementToast.class)
public interface PovAdvancementToastAccessor
{
    @Accessor("advancement")
    AdvancementHolder bbs$getPovAdvancement();
}
