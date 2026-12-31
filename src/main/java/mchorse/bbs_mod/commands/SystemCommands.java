package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.data.DataToString;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.mixin.LevelPropertiesAccessor;
import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.settings.Settings;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.core.ValueGroup;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.WorldData;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

/**
 * Registers the {@code /bbs system} command category (server config and integrated-server cheats).
 */
public final class SystemCommands
{
    public static LiteralArgumentBuilder<CommandSourceStack> buildNode(Commands.CommandSelection environment)
    {
        LiteralArgumentBuilder<CommandSourceStack> system = Commands.literal("system");

        system.then(buildConfigNode());

        if (!environment.includeDedicated)
        {
            system.then(buildCheatsNode());
        }

        return system;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildConfigNode()
    {
        return Commands.literal("config")
            .requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_OWNER)))
            .then(Commands.literal("set")
                .then(Commands.argument("option", StringArgument.word())
                    .suggests(SuggestionProviders.serverOnly((server, ctx, builder) ->
                    {
                        Settings settings = BBSMod.getSettings().modules.get("bbs");

                        if (settings != null)
                        {
                            for (ValueGroup value : settings.categories.values())
                            {
                                if (isLocked(value.getId()))
                                {
                                    continue;
                                }

                                for (BaseValue baseValue : value.getAll())
                                {
                                    builder.suggest(value.getId() + "." + baseValue.getId());
                                }
                            }
                        }

                        return builder.buildFuture();
                    }))
                    .then(Commands.argument("value", StringArgument.greedyString())
                        .executes(SystemCommands::setConfigOption))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildCheatsNode()
    {
        return Commands.literal("cheats")
            .then(Commands.argument("enabled", BooleanArgument.bool())
                .executes(SystemCommands::setCheats));
    }

    /**
     * A program that runs commands through the MCP server must not give itself more permissions, nor choose with the
     * settings of the videos what the game executes. A command can hide in another one, so it is refused here.
     */
    private static boolean isLocked(String category)
    {
        return category.equals("mcp") || category.equals("video") && BBSSettings.mcpEnabled.get();
    }

    private static int setConfigOption(CommandContext<CommandSourceStack> ctx)
    {
        Settings settings = BBSMod.getSettings().modules.get("bbs");

        if (settings != null)
        {
            String option = StringArgument.getString(ctx, "option");
            String value = StringArgument.getString(ctx, "value");
            BaseType valueType = DataToString.fromString(value);
            String[] split = option.split("\\.");

            if (valueType != null && split.length >= 2 && !isLocked(split[0]))
            {
                BaseValue baseValue = settings.get(split[0], split[1]);

                if (baseValue != null)
                {
                    baseValue.fromData(valueType);
                    settings.saveLater();
                }
            }
        }

        return 1;
    }

    private static int setCheats(CommandContext<CommandSourceStack> ctx)
    {
        MinecraftServer server = ctx.getSource().getServer();
        boolean enabled = BooleanArgument.getBool(ctx, "enabled");
        WorldData saveProperties = server.getWorldData();

        if (saveProperties instanceof LevelPropertiesAccessor accessor)
        {
            LevelSettings levelInfo = saveProperties.getLevelSettings();

            accessor.bbs$setLevelInfo(new LevelSettings(
                levelInfo.levelName(),
                levelInfo.gameType(),
                levelInfo.difficultySettings(),
                enabled,
                levelInfo.dataConfiguration()
            ));

            for (ServerPlayer serverPlayerEntity : server.getPlayerList().getPlayers())
            {
                server.getCommands().sendCommands(serverPlayerEntity);
                ServerNetwork.sendCheatsPermission(serverPlayerEntity, enabled);
            }
        }

        return 1;
    }

    private SystemCommands()
    {}
}
