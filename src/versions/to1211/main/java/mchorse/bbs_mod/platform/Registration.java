package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** What is registered: since 1.21.2 it has to know the name it will have. */
public final class Registration
{
    private Registration()
    {}

    public static Item.Properties item(String name)
    {
        return new Item.Properties();
    }

    public static BlockBehaviour.Properties block(String name)
    {
        return BlockBehaviour.Properties.of();
    }

    /** @param range how many chunks away it is seen */
    public static <T extends Entity> EntityType<T> entity(String name, MobCategory category, EntityType.EntityFactory<T> factory, float width, float height, int range)
    {
        return FabricEntityTypeBuilder.create(category, factory)
            .dimensions(EntityDimensions.fixed(width, height))
            .trackRangeChunks(range)
            .trackedUpdateRate(1)
            .build();
    }
}
