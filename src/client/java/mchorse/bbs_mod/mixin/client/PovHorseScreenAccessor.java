package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractMountInventoryScreen;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractMountInventoryScreen.class)
public interface PovHorseScreenAccessor
{
    @Accessor("mount")
    LivingEntity bbs$getPovMount();

    @Accessor("inventoryColumns")
    int bbs$getPovHorseColumns();
}
