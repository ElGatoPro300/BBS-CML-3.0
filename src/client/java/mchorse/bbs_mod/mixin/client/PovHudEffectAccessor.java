package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.Gui;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Gui.class)
public interface PovHudEffectAccessor
{
    @Accessor("scopeScale")
    float bbs$getPovSpyglassScale();
}
