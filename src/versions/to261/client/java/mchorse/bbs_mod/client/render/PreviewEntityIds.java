package mchorse.bbs_mod.client.render;

import net.minecraft.world.entity.Entity;

/** The numbers of the entities that are drawn without being in a world. The game gives one to each entity here; from 26.2 it does not. */
public final class PreviewEntityIds
{
    private PreviewEntityIds()
    {}

    public static <T extends Entity> T assign(T entity)
    {
        return entity;
    }
}
