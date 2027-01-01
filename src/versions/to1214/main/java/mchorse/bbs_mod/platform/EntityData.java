package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;

/** The saved data of the entities. */
public final class EntityData
{
    private EntityData()
    {}

    /** @return all of its data, without its type */
    public static CompoundTag save(Entity entity)
    {
        return entity.saveWithoutId(new CompoundTag());
    }

    public static void load(Entity entity, CompoundTag data)
    {
        entity.load(data);
    }

    /** What an item has over the other entities: its owner and who threw it. */
    public static CompoundTag saveOwn(ItemEntity item)
    {
        CompoundTag data = new CompoundTag();

        item.addAdditionalSaveData(data);

        return data;
    }

    /** What an arrow has over the other entities: whether it is stuck, and how much it still shakes. */
    public static CompoundTag saveOwn(AbstractArrow arrow)
    {
        CompoundTag data = new CompoundTag();

        arrow.addAdditionalSaveData(data);

        return data;
    }

    public static CompoundTag saveFood(Player player)
    {
        CompoundTag data = new CompoundTag();

        player.getFoodData().addAdditionalSaveData(data);

        return data;
    }

    public static void loadFood(Player player, CompoundTag data)
    {
        player.getFoodData().readAdditionalSaveData(data);
    }

    /** All it has to say, without the kind of entity it is. */
    public static CompoundTag own(Entity entity)
    {
        return entity.saveWithoutId(new CompoundTag());
    }
}
