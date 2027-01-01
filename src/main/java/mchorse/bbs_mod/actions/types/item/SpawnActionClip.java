package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.platform.EntityData;
import mchorse.bbs_mod.platform.Tags;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueDouble;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

/** Shared spawn transform; inherited flat field names keep legacy drop clips compatible. */
public abstract class SpawnActionClip extends ItemActionClip
{
    public final ValueDouble posX = new ValueDouble("x", 0D);
    public final ValueDouble posY = new ValueDouble("y", 0D);
    public final ValueDouble posZ = new ValueDouble("z", 0D);
    public final ValueFloat velocityX = new ValueFloat("vx", 0F);
    public final ValueFloat velocityY = new ValueFloat("vy", 0F);
    public final ValueFloat velocityZ = new ValueFloat("vz", 0F);
    public final ValueBoolean relative = new ValueBoolean("relative", false);
    public final ValueString recordedIdentity = new ValueString("recorded_identity", "");
    public final ValueString entityData = new ValueString("entity_data", "");

    public SpawnActionClip()
    {
        this.add(this.posX);
        this.add(this.posY);
        this.add(this.posZ);
        this.add(this.velocityX);
        this.add(this.velocityY);
        this.add(this.velocityZ);
        this.add(this.relative);
        this.add(this.recordedIdentity);
        this.add(this.entityData);
    }

    /**
     * Captures the entity with its position as an offset from the one that made it (the shooter). The replay is put where its keyframes say
     * before the offset is added, so the spawn follows the keyframes when they are edited, which an absolute position of the world does not.
     */
    public void captureRelative(Entity entity, Entity origin)
    {
        this.capture(entity);

        if (origin == null)
        {
            return;
        }

        this.relative.set(true);
        this.posX.set(entity.getX() - origin.getX());
        this.posY.set(entity.getY() - origin.getY());
        this.posZ.set(entity.getZ() - origin.getZ());
    }

    public void capture(Entity entity)
    {
        this.recordedIdentity.set(entity.getStringUUID());
        Vec3 velocity = entity.getDeltaMovement();
        this.posX.set(entity.getX());
        this.posY.set(entity.getY());
        this.posZ.set(entity.getZ());
        this.velocityX.set((float) velocity.x);
        this.velocityY.set((float) velocity.y);
        this.velocityZ.set((float) velocity.z);
        CompoundTag data = EntityData.save(entity);
        data.putString("id", EntityType.getKey(entity.getType()).toString());
        data.remove("UUID");
        this.entityData.set(data.toString());
    }

    public CompoundTag data()
    {
        try
        {
            CompoundTag data = this.entityData.get().isEmpty() ? new CompoundTag() : Tags.parse(this.entityData.get());
            freshIdentities(data);
            return data;
        }
        catch (CommandSyntaxException exception)
        {
            return new CompoundTag();
        }
    }

    private static void freshIdentities(CompoundTag data)
    {
        data.remove("UUID");
        ListTag passengers = Tags.getList(data, "Passengers", Tag.TAG_COMPOUND);

        for (int i = 0; i < passengers.size(); i++)
        {
            freshIdentities(Tags.getCompound(passengers, i));
        }
    }

    protected void place(Entity entity, SuperFakePlayer player, Replay replay, int tick)
    {
        this.applyPositionRotation(player, replay, tick);
        Vec3 origin = this.relative.get() ? player.position() : Vec3.ZERO;
        entity.setPos(this.posX.get() + origin.x, this.posY.get() + origin.y, this.posZ.get() + origin.z);
        Vec3 recorded = entity.getDeltaMovement();
        entity.setDeltaMovement(velocity(this.velocityX.get(), recorded.x), velocity(this.velocityY.get(), recorded.y), velocity(this.velocityZ.get(), recorded.z));
    }

    private static double velocity(float edited, double recorded)
    {
        return edited == (float) recorded ? recorded : edited;
    }

    @Override
    public void shift(double dx, double dy, double dz)
    {
        if (!this.relative.get())
        {
            this.posX.set(this.posX.get() + dx);
            this.posY.set(this.posY.get() + dy);
            this.posZ.set(this.posZ.get() + dz);
        }
    }

    @Override
    public boolean canApplyOnSeek()
    {
        return false;
    }
}
