package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.actions.types.item.ItemActionClip;
import mchorse.bbs_mod.actions.values.EntityActionTarget;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.utils.clips.Clip;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class InteractEntityActionClip extends ItemActionClip
{
    public final EntityActionTarget target = new EntityActionTarget("target");
    public final ValueBoolean precise = new ValueBoolean("precise", false);
    public final ValueDouble hitX = new ValueDouble("hit_x", 0D);
    public final ValueDouble hitY = new ValueDouble("hit_y", 0D);
    public final ValueDouble hitZ = new ValueDouble("hit_z", 0D);

    public InteractEntityActionClip()
    {
        this.add(this.target);
        this.add(this.precise);
        this.add(this.hitX);
        this.add(this.hitY);
        this.add(this.hitZ);
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        this.target.shift(dx, dy, dz);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        Entity entity = this.target.find(player, film, value -> true);

        if (entity == null)
        {
            return;
        }

        Player user = actor instanceof Player actual ? actual : player;

        /* A lead tied to the stand-in would hang from nobody and drop on its own later: the ropes of the film show it */
        if (user == player && this.itemStack.get().is(Items.LEAD) && entity instanceof Leashable leashable && leashable.canBeLeashed())
        {
            return;
        }

        BBSMod.getActions().changedEntity(entity);
        this.applyPositionRotation(player, replay, tick);
        InteractionHand hand = this.hand.get() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        user.setItemInHand(hand, this.itemStack.get().copy());

        if (this.precise.get())
        {
            entity.interact(user, hand, new Vec3(this.hitX.get(), this.hitY.get(), this.hitZ.get()));
        }
        else
        {
            user.interactOn(entity, hand, entity.position());
        }

        if (actor != null && user == player)
        {
            if (entity instanceof TamableAnimal tameable && tameable.getOwnerReference() != null && tameable.getOwnerReference().matches(player))
            {
                tameable.setOwner(actor);
            }
            else if (entity instanceof AbstractHorse horse && horse.getOwnerReference() != null && horse.getOwnerReference().matches(player))
            {
                horse.setOwner(actor);
            }
        }
    }

    @Override
    protected Clip create()
    {
        return new InteractEntityActionClip();
    }
}
