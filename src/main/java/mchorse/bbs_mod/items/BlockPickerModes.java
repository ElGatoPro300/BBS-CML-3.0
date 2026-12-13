package mchorse.bbs_mod.items;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The mode each player has picked for the block picker, as their client told the server; a player that told nothing is in the model block mode. */
public final class BlockPickerModes
{
    private static final Map<UUID, BlockPickerMode> MODES = new ConcurrentHashMap<>();

    private BlockPickerModes()
    {}

    public static BlockPickerMode get(UUID player)
    {
        return MODES.getOrDefault(player, BlockPickerMode.MODEL_BLOCK);
    }

    public static void set(UUID player, BlockPickerMode mode)
    {
        MODES.put(player, mode);
    }

    public static void remove(UUID player)
    {
        MODES.remove(player);
    }
}
