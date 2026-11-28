package mchorse.bbs_mod.forms.renderers.item;

import mchorse.bbs_mod.forms.forms.ItemForm;
import mchorse.bbs_mod.mixin.client.LivingEntityItemAccessor;
import mchorse.bbs_mod.utils.MathUtils;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Prepares per-frame {@link ItemStack} component overrides (custom model data, glint override)
 * and a lightweight synthetic {@link LivingEntity} so vanilla and resource-pack item model
 * predicates (bow pull, crossbow charge, shield blocking, trident, brush, spyglass) can be
 * animated cleanly without mutating the stored form stack.
 */
public class ItemRenderStateAdapter
{
    private static final int USING_ITEM_FLAG = 1;

    private Level cachedWorld;
    private ArmorStand user;

    public ItemStack prepareStack(ItemForm form)
    {
        ItemStack base = form.stack.get();

        if (base == null || base.isEmpty())
        {
            return ItemStack.EMPTY;
        }

        int cmd = form.customModelData.get();
        int glint = form.glint.get();

        if (cmd < 0 && glint == ItemForm.GLINT_AUTO)
        {
            return base;
        }

        ItemStack copy = base.copy();

        if (cmd >= 0)
        {
            copy.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) cmd), List.of(), List.of(), List.of()));
        }

        if (glint == ItemForm.GLINT_ON)
        {
            copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
        }
        else if (glint == ItemForm.GLINT_OFF)
        {
            copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.FALSE);
        }

        return copy;
    }

    public LivingEntity prepareEntity(ItemForm form, ItemStack stack, Level world)
    {
        if (world == null || stack == null || stack.isEmpty())
        {
            return null;
        }

        boolean using = form.using.get();
        float progress = MathUtils.clamp(form.useProgress.get(), 0F, 1F);

        if (!using && progress <= 0F)
        {
            return null;
        }

        if (this.user == null || this.cachedWorld != world)
        {
            this.cachedWorld = world;
            this.user = new ArmorStand(EntityType.ARMOR_STAND, world);
        }

        LivingEntityItemAccessor accessor = (LivingEntityItemAccessor) this.user;
        int maxUse = stack.getUseDuration(this.user);
        int remaining = this.computeRemainingTicks(stack, this.user, maxUse, progress);

        accessor.setActiveItemStack(stack);
        accessor.bbs$setLivingFlag(USING_ITEM_FLAG, true);
        accessor.setItemUseTimeLeft(remaining);

        return this.user;
    }

    private int computeRemainingTicks(ItemStack stack, LivingEntity entity, int maxUse, float progress)
    {
        Item item = stack.getItem();

        if (item instanceof BowItem)
        {
            return Math.max(0, maxUse - Math.round(progress * 20F));
        }

        if (item instanceof CrossbowItem)
        {
            int pullTime = Math.max(1, CrossbowItem.getChargeDuration(stack, entity));

            return Math.max(0, maxUse - Math.round(progress * pullTime));
        }

        if (item instanceof BrushItem)
        {
            return Math.max(0, 10 - Math.round(progress * 10F));
        }

        int span = maxUse > 0 ? Math.min(maxUse, 20) : 20;

        return Math.max(0, maxUse - Math.round(progress * span));
    }
}
