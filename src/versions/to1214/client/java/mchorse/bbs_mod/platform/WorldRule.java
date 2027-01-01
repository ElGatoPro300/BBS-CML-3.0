package mchorse.bbs_mod.platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;

/** The rules of the world that the mod shows and changes. */
public enum WorldRule
{
    DAYLIGHT(GameRules.RULE_DAYLIGHT), WEATHER(GameRules.RULE_WEATHER_CYCLE), MOB_SPAWNING(GameRules.RULE_DOMOBSPAWNING);

    private final GameRules.Key<GameRules.BooleanValue> key;

    private WorldRule(GameRules.Key<GameRules.BooleanValue> key)
    {
        this.key = key;
    }

    public boolean get(ServerLevel world)
    {
        return world.getGameRules().getBoolean(this.key);
    }

    public void set(ServerLevel world, boolean value, MinecraftServer server)
    {
        world.getGameRules().getRule(this.key).set(value, server);
    }

    /** How the command of the game calls it. */
    public String id()
    {
        return this.key.getId();
    }

    /** The rule as the client knows it, or the given one. */
    public boolean known(boolean fallback)
    {
        return ClientCalls.gameRule(this.key, fallback);
    }
}
