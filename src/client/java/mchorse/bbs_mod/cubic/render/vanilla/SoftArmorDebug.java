package mchorse.bbs_mod.cubic.render.vanilla;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

/**
 * Opt-in trace of the soft armor draws, for hunting artifacts: start the game with
 * {@code -Dbbs.softArmorDebug=true} or with the environment variable {@code BBS_SOFT_ARMOR_DEBUG} set to anything. It logs every piece queued (so a piece submitted twice for the same wearer in one
 * flush shows up) and every entry replayed with the draw state it runs under. Capped, so it cannot flood the log.
 */
public final class SoftArmorDebug
{
    public static final boolean ON = Boolean.getBoolean("bbs.softArmorDebug") || System.getenv("BBS_SOFT_ARMOR_DEBUG") != null;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_LINES = 4000;
    private static int lines;

    private SoftArmorDebug()
    {}

    public static void log(String message, Object... arguments)
    {
        if (!ON || lines >= MAX_LINES)
        {
            return;
        }

        lines += 1;
        LOGGER.info("[soft armor] " + message, arguments);

        if (lines == MAX_LINES)
        {
            LOGGER.info("[soft armor] log cap reached, no more lines");
        }
    }
}
