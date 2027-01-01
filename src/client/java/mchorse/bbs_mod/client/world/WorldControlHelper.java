package mchorse.bbs_mod.client.world;

import mchorse.bbs_mod.BBSSettings;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;

import java.util.function.IntConsumer;

/**
 * Adapter helper for world manipulation and commands (daylight cycle, time of day,
 * weather, mob spawning/killing, and brightness/gamma overrides).
 *
 * <p>Executes operations directly on the integrated server when available to eliminate
 * chat spam and command lag, falling back to silent network commands on the multiplayer
 * servers that have BBS.</p>
 */
public class WorldControlHelper
{
    private static volatile long clientTimeOverride = -1L;
    private static volatile double gammaOverride = -1D;

    private WorldControlHelper()
    {}

    /* Time & Daylight */

    public static void setClientTimeOverride(long time)
    {
        clientTimeOverride = time % 24000L;

        if (clientTimeOverride < 0L)
        {
            clientTimeOverride += 24000L;
        }
    }

    public static Long getClientTimeOverride()
    {
        return clientTimeOverride >= 0L ? clientTimeOverride : null;
    }

    public static void clearClientTimeOverride()
    {
        clientTimeOverride = -1L;
    }

    public static long getClientTime()
    {
        if (clientTimeOverride >= 0L)
        {
            return clientTimeOverride;
        }

        Minecraft mc = Minecraft.getInstance();

        return mc.level != null ? mc.level.getDayTime() % 24000L : 0L;
    }

    public static void setTimeOfDay(long time)
    {
        setClientTimeOverride(time);

        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();

        if (server != null)
        {
            server.execute(() ->
            {
                ServerLevel world = server.overworld();

                if (world != null)
                {
                    world.setDayTime(time);
                }
            });

            return;
        }

        sendSilentCommand("time set " + time);
    }

    /* Sun Path Rotation */

    public static void setSunPathRotation(float degrees)
    {
        if (degrees > 180F)
        {
            degrees = 180F;
        }
        else if (degrees < -180F)
        {
            degrees = -180F;
        }

        BBSSettings.worldSunPathRotation.set(degrees);
    }

    public static float getSunPathRotation()
    {
        return BBSSettings.worldSunPathRotation.get();
    }

    /* Gamma / Brightness */

    public static boolean isGammaOverrideEnabled()
    {
        return gammaOverride >= 0D;
    }

    public static void setGammaOverrideEnabled(boolean enabled)
    {
        if (enabled)
        {
            setGammaPercent(BBSSettings.worldGammaPercent.get());
        }
        else
        {
            clearGammaOverride();
        }
    }

    /** Back to the brightness of the game; saved, so it stays so the next time. */
    public static void clearGammaOverride()
    {
        BBSSettings.worldGammaOverride.set(false);
        applyGammaSettings();
    }

    /** Overrides the brightness of the game with this percentage; saved, so it comes back the next time. */
    public static void setGammaPercent(double percent)
    {
        BBSSettings.worldGammaPercent.set(percent);
        BBSSettings.worldGammaOverride.set(true);
        applyGammaSettings();
    }

    /** Makes the override be what the settings say, as at the start and when they are changed in the settings screen. */
    public static void applyGammaSettings()
    {
        gammaOverride = BBSSettings.worldGammaOverride.get() ? Math.max(0D, BBSSettings.worldGammaPercent.get()) / 100D : -1D;
    }

    public static Double getGammaOverride()
    {
        return gammaOverride >= 0D ? gammaOverride : null;
    }

    public static double getGammaPercent()
    {
        if (gammaOverride >= 0D)
        {
            return gammaOverride * 100D;
        }

        Minecraft mc = Minecraft.getInstance();

        return mc.options == null ? 100D : mc.options.gamma().get() * 100D;
    }

    public static void setNightVision(boolean enabled)
    {
        executeCommand(enabled
            ? "effect give @a minecraft:night_vision infinite 1 true"
            : "effect clear @a minecraft:night_vision");
    }

    public static boolean hasNightVision()
    {
        LocalPlayer player = Minecraft.getInstance().player;

        return player != null && player.hasEffect(MobEffects.NIGHT_VISION);
    }

    /* Gamerules */

    public static void setGamerule(GameRules.Key<GameRules.BooleanValue> key, boolean value)
    {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();

        if (server != null)
        {
            server.execute(() ->
            {
                ServerLevel world = server.overworld();

                if (world != null)
                {
                    world.getGameRules().getRule(key).set(value, server);
                }
            });

            return;
        }

        sendSilentCommand("gamerule " + key.getId() + " " + value);
    }

    public static boolean readGamerule(GameRules.Key<GameRules.BooleanValue> key, boolean fallback)
    {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();

        if (server != null)
        {
            ServerLevel world = server.overworld();

            if (world != null)
            {
                try
                {
                    return world.getGameRules().getBoolean(key);
                }
                catch (Exception e)
                {
                    return fallback;
                }
            }
        }

        ClientLevel world = mc.level;

        if (world == null)
        {
            return fallback;
        }

        try
        {
            return world.getGameRules().getBoolean(key);
        }
        catch (Exception e)
        {
            return fallback;
        }
    }

    /* Weather */

    public static void setWeatherClear()
    {
        executeCommand("weather clear");
    }

    public static void setWeatherRain()
    {
        executeCommand("weather rain");
    }

    public static void setWeatherThunder()
    {
        executeCommand("weather thunder");
    }

    /* Entities / Mobs */

    public static void killAllMobs(IntConsumer callback)
    {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();

        if (server != null)
        {
            server.execute(() ->
            {
                ServerLevel world = server.overworld();
                int count = 0;

                if (world != null)
                {
                    for (Entity entity : world.getAllEntities())
                    {
                        if (!(entity instanceof Player))
                        {
                            count++;
                        }
                    }
                }

                sendSilentCommandOnServer(server, "kill @e[type=!minecraft:player]");

                if (callback != null)
                {
                    int finalCount = count;
                    mc.execute(() -> callback.accept(finalCount));
                }
            });

            return;
        }

        sendSilentCommand("kill @e[type=!minecraft:player]");

        if (callback != null)
        {
            callback.accept(-1);
        }
    }

    /* Commands execution helpers */

    public static void executeCommand(String command)
    {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();

        if (server != null)
        {
            server.execute(() -> sendSilentCommandOnServer(server, command));

            return;
        }

        sendSilentCommand(command);
    }

    private static void sendSilentCommandOnServer(MinecraftServer server, String command)
    {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    private static void sendSilentCommand(String command)
    {
        LocalPlayer player = Minecraft.getInstance().player;

        if (player != null && ServerCommandGuard.allow())
        {
            player.connection.sendUnsignedCommand(command);
        }
    }
}
