package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.animation.PlayerAnimationState;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;

import net.minecraft.entity.EquipmentSlot;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * Opt-in trace of what each replay entity animates with. Start the game with
 * {@code -Dbbs.replayDiag=true} or with the environment variable {@code BBS_REPLAY_DIAG}. Every key logs at most once per second, so it cannot
 * flood the console.
 */
public final class ReplayDiag
{
    public static final boolean ON = Boolean.getBoolean("bbs.replayDiag") || System.getenv("BBS_REPLAY_DIAG") != null;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long INTERVAL = 1000L;
    private static final Map<String, Long> LAST = new HashMap<>();

    private ReplayDiag()
    {}

    public static boolean allow(String key)
    {
        long now = System.currentTimeMillis();
        Long last = LAST.get(key);

        if (last != null && now - last < INTERVAL)
        {
            return false;
        }

        LAST.put(key, now);

        return true;
    }

    /** State of the entity right after the keyframes were applied to it. */
    public static void entity(String source, Replay replay, int tick, IEntity entity)
    {
        if (!ON || !allow("entity:" + source + ":" + replay.getId()))
        {
            return;
        }

        PlayerAnimationState state = entity.getPlayerAnimationState();

        LOGGER.info("[replay diag] {} replay={} actor={} tick={} entity={} form={} playerTracks={} pose={} flags={} useTicks={} useAction={} swing={} handSwing={} main={} off={} sprint={} eatingArm={}",
            source, replay.getId(), replay.actor.get(), tick, entity.getClass().getSimpleName(),
            entity.getForm() == null ? "none" : entity.getForm().getClass().getSimpleName(),
            replay.keyframes.hasPlayerAnimation(), state.pose(), Integer.toBinaryString(state.flags()), state.useTicks(), state.useAction(),
            state.swingProgress(), entity.getHandSwingProgress(0.5F),
            entity.getEquipmentStack(EquipmentSlot.MAINHAND).getItem(), entity.getEquipmentStack(EquipmentSlot.OFFHAND).getItem(),
            entity.isSprinting(), BBSSettings.eatingArmAnimation.get());
    }

    /** Which path drew an actor: the film sample or the entity's own renderer. */
    public static void path(String path, String detail)
    {
        if (ON && allow("path:" + path))
        {
            LOGGER.info("[replay diag] render path={} {}", path, detail);
        }
    }

    public static void event(String name, String detail)
    {
        if (ON && allow("event:" + name))
        {
            LOGGER.info("[replay diag] {} {}", name, detail);
        }
    }
}
