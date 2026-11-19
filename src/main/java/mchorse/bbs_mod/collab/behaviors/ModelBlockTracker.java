package mchorse.bbs_mod.collab.behaviors;

import net.minecraft.util.math.BlockPos;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Correlates network thread model block form packets with server thread
 * {@link mchorse.bbs_mod.blocks.entities.ModelBlockEntity#updateForm} calls.
 */
public final class ModelBlockTracker
{
    private static final long EXPIRE_MS = 60_000L;
    private static final Map<BlockPos, Pending> PENDING = new ConcurrentHashMap<>();

    public static void arm(BlockPos pos, UUID playerId)
    {
        if (pos == null || playerId == null)
        {
            return;
        }

        PENDING.put(pos.toImmutable(), new Pending(playerId, System.currentTimeMillis()));

        if (PENDING.size() > 256)
        {
            long now = System.currentTimeMillis();
            Iterator<Map.Entry<BlockPos, Pending>> it = PENDING.entrySet().iterator();

            while (it.hasNext())
            {
                if (now - it.next().getValue().time > EXPIRE_MS)
                {
                    it.remove();
                }
            }
        }
    }

    public static UUID take(BlockPos pos)
    {
        if (pos == null)
        {
            return null;
        }

        Pending value = PENDING.remove(pos);

        return value == null ? null : value.playerId;
    }

    private ModelBlockTracker()
    {}

    private static final class Pending
    {
        private final UUID playerId;
        private final long time;

        private Pending(UUID playerId, long time)
        {
            this.playerId = playerId;
            this.time = time;
        }
    }
}
