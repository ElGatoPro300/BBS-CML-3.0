package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.morphing.Morph;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.joml.Quaternionf;

/** Inventory and creative inventory share this entity preview entry point. */
@Mixin(InventoryScreen.class)
public class InventoryScreenMixin
{
    @WrapMethod(method = "drawEntity(Lnet/minecraft/client/gui/DrawContext;IIILorg/joml/Quaternionf;Lorg/joml/Quaternionf;Lnet/minecraft/entity/LivingEntity;)V")
    private static void bbs$inventoryContext(DrawContext context, int x, int y, int size,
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
