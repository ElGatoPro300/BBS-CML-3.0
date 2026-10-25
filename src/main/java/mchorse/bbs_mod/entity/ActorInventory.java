package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.actions.ItemTransfer;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;

import java.util.EnumMap;
import java.util.Map;

/** Collected inventory and initial equipment ownership are separate from replay display stacks. */
public final class ActorInventory
{
    private final SimpleInventory collected = new SimpleInventory(36);
    private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
    private boolean seeded;

    public SimpleInventory getCollected()
    {
        return this.collected;
    }

    public void seedEquipment(ActorEntity actor)
    {
        if (this.seeded)
        {
            return;
        }

        this.seeded = true;

        for (EquipmentSlot slot : EquipmentSlot.values())
        {
            this.equipment.put(slot, actor.getEquippedStack(slot).copy());
        }
    }

    public void changeSlot(int index, ItemStack before, ItemStack after, boolean force)
    {
        if (index < 36)
        {
            ItemStack owned = this.collected.getStack(index);
            if (force || ItemStack.areEqual(owned, before))
            {
                this.collected.setStack(index, after.copy());
            }
        }
        else
        {
            EquipmentSlot slot = switch (index)
            {
                case 36 -> EquipmentSlot.FEET;
                case 37 -> EquipmentSlot.LEGS;
                case 38 -> EquipmentSlot.CHEST;
                case 39 -> EquipmentSlot.HEAD;
                default -> EquipmentSlot.OFFHAND;
            };
            if (force || ItemStack.areEqual(this.equipment.getOrDefault(slot, ItemStack.EMPTY), before))
            {
                this.equipment.put(slot, after.copy());
            }
        }
        if (force)
        {
            this.seeded = true;
            this.equipment.remove(EquipmentSlot.MAINHAND);
        }
    }

    public void pickup(ActorEntity actor)
    {
        if (!(actor.getWorld() instanceof ServerWorld world) || !actor.isAlive() || !actor.hasReplayInteractions())
        {
            return;
        }

        for (ItemEntity item : world.getEntitiesByClass(ItemEntity.class, actor.getBoundingBox().expand(1D, 0.5D, 1D), entity -> !entity.isRemoved() && !entity.cannotPickup()))
        {
            this.pickup(actor, item, Integer.MAX_VALUE);
        }

        this.pickupProjectiles(actor, world);
    }

    /**
     * Arrows stuck in the ground go to the collected inventory, like they do for a player.
     * The shooter does not matter: a recorded shot comes from a stand-in player, and the
     * creative-only permission it may carry is for players, not for replay actors.
     */
    private void pickupProjectiles(ActorEntity actor, ServerWorld world)
    {
        for (PersistentProjectileEntity arrow : world.getEntitiesByClass(PersistentProjectileEntity.class, actor.getBoundingBox().expand(1D, 0.5D, 1D),
            entity -> !entity.isRemoved() && entity.pickupType != PersistentProjectileEntity.PickupPermission.DISALLOWED && isStuck(entity)))
        {
            ItemStack stack = arrow.getItemStack().copy();
            int count = stack.getCount();
            ItemStack rest = this.collected.addStack(stack);

            if (rest.getCount() < count)
            {
                actor.sendPickup(arrow, 1);
                world.playSound(null, actor.getX(), actor.getY(), actor.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.2F, 1F);
                arrow.discard();
            }
        }
    }

    /** Same condition as the player pickup: stuck in a block and done shaking, read from the saved data */
    private static boolean isStuck(PersistentProjectileEntity arrow)
    {
        NbtCompound data = new NbtCompound();

        arrow.writeCustomDataToNbt(data);

        return arrow.isNoClip() || (data.getBoolean("inGround") && data.getByte("shake") <= 0);
    }

    public int pickup(ActorEntity actor, ItemEntity item, int amount)
    {
        return ItemTransfer.pickup(actor, item, amount);
    }

    public void finishUse(ActorEntity actor, ItemStack original, ItemStack remaining, ItemStack result)
    {
        int count = original.getCount() - remaining.getCount();

        if (count > 0)
        {
            this.consume(original.copyWithCount(count));
        }

        if (!result.isEmpty() && !ItemStack.areItemsAndComponentsEqual(original, result))
        {
            ItemStack overflow = this.collected.addStack(result.copy());

            if (!overflow.isEmpty() && actor.getWorld() instanceof ServerWorld world)
            {
                actor.dropStack(world, overflow);
            }
        }
    }

    /** Consume actual ownership when a recorded drop corresponds to an owned stack. */
    public void consume(ItemStack requested)
    {
        int remaining = requested.getCount();

        for (int i = 0; i < this.collected.size() && remaining > 0; i++)
        {
            ItemStack stack = this.collected.getStack(i);
            remaining -= this.consume(stack, requested, remaining);
        }

        for (ItemStack stack : this.equipment.values())
        {
            remaining -= this.consume(stack, requested, remaining);
        }
    }

    private int consume(ItemStack stack, ItemStack requested, int amount)
    {
        if (amount <= 0 || !ItemStack.areItemsAndComponentsEqual(stack, requested))
        {
            return 0;
        }

        int consumed = Math.min(stack.getCount(), amount);

        stack.decrement(consumed);

        return consumed;
    }

    public void drop(ActorEntity actor, boolean includeEquipment)
    {
        if (!(actor.getWorld() instanceof ServerWorld world))
        {
            return;
        }

        for (int i = 0; i < this.collected.size(); i++)
        {
            ItemStack stack = this.collected.removeStack(i);

            if (!stack.isEmpty())
            {
                actor.dropStack(world, stack);
            }
        }

        if (includeEquipment)
        {
            for (ItemStack stack : this.equipment.values())
            {
                if (!stack.isEmpty())
                {
                    actor.dropStack(world, stack.copy());
                }
            }

            this.equipment.clear();
        }
    }
}
