package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.items.GunItem;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** A shared proxy must not leak equipment or gun context into another action. */
final class ActionExecutionScope implements AutoCloseable
{
    private final SuperFakePlayer player;
    private final Entity gunActor;
    private final LivingEntity replayActor;
    private final boolean creative;
    private final int selectedSlot;
    private final List<ItemStack> inventory = new ArrayList<>();
    private final Vec3d position;
    private final float yaw;
    private final float pitch;
    private final float headYaw;
    private final float bodyYaw;

    ActionExecutionScope(SuperFakePlayer player, LivingEntity actor)
    {
        this.player = player;
        this.gunActor = GunItem.actor;
        this.replayActor = player.getReplayActor();
        this.creative = player.getAbilities().creativeMode;
        this.selectedSlot = player.getInventory().selectedSlot;
        this.position = player.getEntityPos();
        this.yaw = player.getYaw();
        this.pitch = player.getPitch();
        this.headYaw = player.headYaw;
        this.bodyYaw = player.bodyYaw;

        for (int i = 0; i < player.getInventory().size(); i++)
        {
            this.inventory.add(player.getInventory().getStack(i).copy());
        }

        player.getRecordedSession().fillProxy(player);
        GunItem.actor = actor;
        player.setReplayActor(actor);
    }

    @Override
    public void close()
    {
        this.player.clearActiveItem();

        for (int i = 0; i < this.inventory.size(); i++)
        {
            this.player.getInventory().setStack(i, this.inventory.get(i));
        }

        this.player.setPosition(this.position);
        this.player.setYaw(this.yaw);
        this.player.setPitch(this.pitch);
        this.player.setHeadYaw(this.headYaw);
        this.player.setBodyYaw(this.bodyYaw);
        this.player.getAbilities().creativeMode = this.creative;
        this.player.getInventory().selectedSlot = this.selectedSlot;
        this.player.setReplayActor(this.replayActor);
        GunItem.actor = this.gunActor;
    }
}
