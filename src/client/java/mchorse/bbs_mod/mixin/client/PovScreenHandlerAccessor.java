package mchorse.bbs_mod.mixin.client;

import net.minecraft.screen.Property;
import net.minecraft.screen.ScreenHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ScreenHandler.class)
public interface PovScreenHandlerAccessor
{
    @Accessor("properties")
    List<Property> bbs$getPovProperties();
}
