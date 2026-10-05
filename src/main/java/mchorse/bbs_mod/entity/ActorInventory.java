package mchorse.bbs_mod.entity;

import mchorse.bbs_mod.BBSMod;

import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.ItemPickupAnimationS2CPacket;
import net.minecraft.server.world.ServerWorld;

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

    public void pickup(ActorEntity actor)
    {
        if (!(actor.getWorld() instanceof ServerWorld world) || !actor.isAlive() || !actor.hasReplayInteractions())
        {
            return;
        }

        for (ItemEntity item : world.getEntitiesByClass(ItemEntity.class, actor.getBoundingBox().expand(1D, 0.5D, 1D), entity -> !entity.isRemoved() && !entity.cannotPickup()))
        {
            NbtCompound data = new NbtCompound();

            item.writeCustomDataToNbt(data);

            if (data.containsUuid("Owner") && !data.getUuid("Owner").equals(actor.getUuid()))
            {
                continue;
            }

            ItemStack stack = item.getStack();

            if (!this.collected.canInsert(stack))
            {
                continue;
            }

            BBSMod.getActions().pickedUpItem(item);
            ItemStack remainder = this.collected.addStack(stack.copy());
            int amount = stack.getCount() - remainder.getCount();

            if (amount > 0)
            {
                world.getChunkManager().sendToOtherNearbyPlayers(item, new ItemPickupAnimationS2CPacket(item.getId(), actor.getId(), amount));

                if (remainder.isEmpty())
                {
                    item.discard();
                }
                else
                {
                    item.setStack(remainder);
                }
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
        if (actor.getWorld().isClient)
        {
            return;
        }

        for (int i = 0; i < this.collected.size(); i++)
        {
            ItemStack stack = this.collected.removeStack(i);

            if (!stack.isEmpty())
            {
                actor.dropStack(stack);
            }
        }

        if (includeEquipment)
        {
            for (ItemStack stack : this.equipment.values())
            {
                if (!stack.isEmpty())
                {
                    actor.dropStack(stack.copy());
                }
            }

            this.equipment.clear();
        }
    }
}
