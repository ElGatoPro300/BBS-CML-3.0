package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.joml.Quaternionf;

/** Inventory and creative inventory share this entity preview entry point. */
@Mixin(InventoryScreen.class)
public class InventoryScreenMixin
{
    @WrapMethod(method = "renderEntityInInventory(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIILorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/world/entity/LivingEntity;)V")
    private static void bbs$inventoryContext(GuiGraphicsExtractor context, int x, int y, int size,
        Quaternionf rotation, Quaternionf camera, LivingEntity entity, Operation<Void> original)
    {
        Morph morph = Morph.getMorph(entity);
        boolean previous = morph != null && morph.entity.isRenderingInUI();
        if (morph != null) morph.entity.setRenderingInUI(true);
        try
        {
            original.call(context, x, y, size, rotation, camera, entity);
        }
        finally
        {
            if (morph != null) morph.entity.setRenderingInUI(previous);
        }
    }
}
