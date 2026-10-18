package mchorse.bbs_mod.entity;

import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;

/**
 * Spawn requests for entities BBS restores, replays or previews.
 *
 * <p>Since 26.2 {@code EntityType.create} refuses monsters on peaceful difficulty unless
 * checks are ignored. BBS recreates recorded or previewed entities rather than spawning
 * new ones, so it keeps the pre-26.2 behavior of loading them regardless.</p>
 */
public final class EntitySpawnRequests
{
    public static final EntitySpawnRequest LOAD = new EntitySpawnRequest(EntitySpawnReason.LOAD, true);

    private EntitySpawnRequests()
    {}
}
