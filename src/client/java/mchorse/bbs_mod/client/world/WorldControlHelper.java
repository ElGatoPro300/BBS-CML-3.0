package mchorse.bbs_mod.client.world;

import mchorse.bbs_mod.BBSSettings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.GameRules;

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

        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.world != null ? mc.world.getTimeOfDay() % 24000L : 0L;
    }

    public static void setTimeOfDay(long time)
    {
        setClientTimeOverride(time);

        MinecraftClient mc = MinecraftClient.getInstance();
        MinecraftServer server = mc.getServer();

        if (server != null)
        {
            server.execute(() ->
            {
                ServerWorld world = server.getOverworld();

                if (world != null)
                {
                    world.setTimeOfDay(time);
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

        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.options == null ? 100D : mc.options.getGamma().getValue() * 100D;
    }

    public static void setNightVision(boolean enabled)
    {
        executeCommand(enabled
            ? "effect give @a minecraft:night_vision infinite 1 true"
            : "effect clear @a minecraft:night_vision");
    }

    public static boolean hasNightVision()
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        return player != null && player.hasStatusEffect(StatusEffects.NIGHT_VISION);
    }

    /* Gamerules */

    public static void setGamerule(GameRules.Key<GameRules.BooleanRule> key, boolean value)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        MinecraftServer server = mc.getServer();

        if (server != null)
        {
            server.execute(() ->
            {
                ServerWorld world = server.getOverworld();

                if (world != null)
                {
                    world.getGameRules().get(key).set(value, server);
                }
            });

            return;
        }

        sendSilentCommand("gamerule " + key.getName() + " " + value);
    }

    public static boolean readGamerule(GameRules.Key<GameRules.BooleanRule> key, boolean fallback)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        MinecraftServer server = mc.getServer();

        if (server != null)
        {
            ServerWorld world = server.getOverworld();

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

        ClientWorld world = mc.world;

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
        MinecraftClient mc = MinecraftClient.getInstance();
        MinecraftServer server = mc.getServer();

        if (server != null)
        {
            server.execute(() ->
            {
                ServerWorld world = server.getOverworld();
                int count = 0;

                if (world != null)
                {
                    for (Entity entity : world.iterateEntities())
                    {
                        if (!(entity instanceof PlayerEntity))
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
        MinecraftClient mc = MinecraftClient.getInstance();
        MinecraftServer server = mc.getServer();

        if (server != null)
        {
            server.execute(() -> sendSilentCommandOnServer(server, command));

            return;
        }

        sendSilentCommand(command);
    }

    private static void sendSilentCommandOnServer(MinecraftServer server, String command)
    {
        server.getCommandManager().executeWithPrefix(server.getCommandSource(), command);
    }

    private static void sendSilentCommand(String command)
    {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;

        if (player != null && ServerCommandGuard.allow())
        {
            player.networkHandler.sendCommand(command);
        }
    }
}
