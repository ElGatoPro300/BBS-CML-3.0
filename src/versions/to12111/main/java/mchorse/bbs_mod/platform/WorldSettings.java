package mchorse.bbs_mod.platform;

import net.minecraft.world.level.LevelSettings;

public final class WorldSettings
{
    private WorldSettings()
    {}

    /** The same settings with the commands on or off. */
    public static LevelSettings withCommands(LevelSettings settings, boolean commands)
    {
        return new LevelSettings(settings.levelName(), settings.gameType(), settings.hardcore(), settings.difficulty(), commands,
            settings.gameRules(), settings.getDataConfiguration());
    }
}
