package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.items.GunItem;
import mchorse.bbs_mod.platform.Players;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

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
    private final Vec3 position;
    private final float yaw;
    private final float pitch;
    private final float headYaw;
    private final float bodyYaw;

    ActionExecutionScope(SuperFakePlayer player, LivingEntity actor)
    {
        this.player = player;
        this.gunActor = GunItem.actor;
        this.replayActor = player.getReplayActor();
        this.creative = player.getAbilities().instabuild;
        this.selectedSlot = Players.selectedSlot(player);
        this.position = player.position();
        this.yaw = player.getYRot();
        this.pitch = player.getXRot();
        this.headYaw = player.yHeadRot;
        this.bodyYaw = player.yBodyRot;

        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
        {
            this.inventory.add(player.getInventory().getItem(i).copy());
        }

        player.getRecordedSession().fillProxy(player);
        GunItem.actor = actor;
        player.setReplayActor(actor);
    }

    @Override
    public void close()
    {
        this.player.stopUsingItem();

        for (int i = 0; i < this.inventory.size(); i++)
        {
            this.player.getInventory().setItem(i, this.inventory.get(i));
        }

        this.player.setPos(this.position);
        this.player.setYRot(this.yaw);
        this.player.setXRot(this.pitch);
        this.player.setYHeadRot(this.headYaw);
        this.player.setYBodyRot(this.bodyYaw);
        this.player.getAbilities().instabuild = this.creative;
        Players.selectSlot(this.player, this.selectedSlot);
        this.player.setReplayActor(this.replayActor);
        GunItem.actor = this.gunActor;
    }
}
