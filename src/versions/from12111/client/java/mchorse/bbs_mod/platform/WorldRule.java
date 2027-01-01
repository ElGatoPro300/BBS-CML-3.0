package mchorse.bbs_mod.platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;

/** The rules of the world that the mod shows and changes. */
public enum WorldRule
{
    DAYLIGHT(GameRules.ADVANCE_TIME), WEATHER(GameRules.ADVANCE_WEATHER), MOB_SPAWNING(GameRules.SPAWN_MOBS);

    private final GameRule<Boolean> key;

    private WorldRule(GameRule<Boolean> key)
    {
        this.key = key;
    }

    public boolean get(ServerLevel world)
    {
        return world.getGameRules().get(this.key);
    }

    public void set(ServerLevel world, boolean value, MinecraftServer server)
    {
        world.getGameRules().set(this.key, value, server);
    }

    /** How the command of the game calls it. */
    public String id()
    {
        return this.key.getIdentifier().toString();
    }

    /** The server does not tell its rules to the clients. */
    public boolean known(boolean fallback)
    {
        return fallback;
    }
}
