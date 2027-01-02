package mchorse.bbs_mod.client.render;

import net.minecraft.world.entity.Entity;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Network IDs for client-only entities that BBS renders without adding them to a level.
 *
 * <p>Since 26.2 entities only receive an ID when a server level adds them, and vanilla
 * render state extraction reads it. Negative IDs never collide with server-assigned ones.</p>
 */
public final class PreviewEntityIds
{
    private static final AtomicInteger COUNTER = new AtomicInteger(-1);

    public static <T extends Entity> T assign(T entity)
    {
        if (entity != null)
        {
            entity.setId(COUNTER.getAndDecrement());
        }

        return entity;
    }

    private PreviewEntityIds()
    {}
}
