package mchorse.bbs_mod.platform;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** The saved data of the entities. */
public final class EntityData
{
    private EntityData()
    {}

    /** @return all of its data, without its type */
    public static CompoundTag save(Entity entity)
    {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.level().registryAccess());

        entity.saveWithoutId(output);

        return output.buildResult();
    }

    public static void load(Entity entity, CompoundTag data)
    {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.level().registryAccess(), data));
    }

    /** What an item has over the other entities: its owner and who threw it. */
    public static CompoundTag saveOwn(ItemEntity item)
    {
        return save(item);
    }

    /** What an arrow has over the other entities: whether it is stuck, and how much it still shakes. */
    public static CompoundTag saveOwn(AbstractArrow arrow)
    {
        return save(arrow);
    }

    public static CompoundTag saveFood(Player player)
    {
        TagValueOutput output = TagValueOutput.createWithoutContext(ProblemReporter.DISCARDING);

        player.getFoodData().addAdditionalSaveData(output);

        return output.buildResult();
    }

    public static void loadFood(Player player, CompoundTag data)
    {
        player.getFoodData().readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, player.level().registryAccess(), data));
    }

    /** All it has to say, without the kind of entity it is. */
    public static CompoundTag own(Entity entity)
    {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());

        entity.saveWithoutId(output);

        return output.buildResult();
    }
}
