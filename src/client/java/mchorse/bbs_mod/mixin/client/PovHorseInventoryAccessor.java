package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.inventory.SimpleInventory;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractHorseEntity.class)
public interface PovHorseInventoryAccessor
{
    @Accessor("items")
    SimpleInventory bbs$getPovHorseStorage();
}
