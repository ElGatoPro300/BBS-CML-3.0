package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.inventory.HorseInventoryScreen;
import net.minecraft.world.entity.animal.equine.AbstractHorse;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HorseInventoryScreen.class)
public interface PovHorseScreenAccessor
{
    @Accessor("entity")
    AbstractHorse bbs$getPovHorse();

    @Accessor("slotColumnCount")
    int bbs$getPovHorseColumns();
}
