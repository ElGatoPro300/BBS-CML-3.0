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

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.SaveProperties;
import net.minecraft.world.level.LevelInfo;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

/**
 * Registers the {@code /bbs system} command category (server config and integrated-server cheats).
 */
public final class SystemCommands
{
    public static LiteralArgumentBuilder<ServerCommandSource> buildNode(CommandManager.RegistrationEnvironment environment)
    {
        LiteralArgumentBuilder<ServerCommandSource> system = CommandManager.literal("system");

        system.then(buildConfigNode());

        if (!environment.dedicated)
        {
            system.then(buildCheatsNode());
        }

        return system;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildConfigNode()
    {
        return CommandManager.literal("config")
            .requires(CommandManager.requirePermissionLevel(CommandManager.OWNERS_CHECK))
            .then(CommandManager.literal("set")
                .then(CommandManager.argument("option", StringArgumentType.word())
                    .suggests((ctx, builder) ->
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
                    })
                    .then(CommandManager.argument("value", StringArgumentType.greedyString())
                        .executes(SystemCommands::setConfigOption))));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildCheatsNode()
    {
        return CommandManager.literal("cheats")
            .then(CommandManager.argument("enabled", BoolArgumentType.bool())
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

    private static int setConfigOption(CommandContext<ServerCommandSource> ctx)
    {
        Settings settings = BBSMod.getSettings().modules.get("bbs");

        if (settings != null)
        {
            String option = StringArgumentType.getString(ctx, "option");
            String value = StringArgumentType.getString(ctx, "value");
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

    private static int setCheats(CommandContext<ServerCommandSource> ctx)
    {
        MinecraftServer server = ctx.getSource().getServer();
        boolean enabled = BoolArgumentType.getBool(ctx, "enabled");
        SaveProperties saveProperties = server.getSaveProperties();

        if (saveProperties instanceof LevelPropertiesAccessor accessor)
        {
            LevelInfo levelInfo = saveProperties.getLevelInfo();

            accessor.bbs$setLevelInfo(new LevelInfo(
                levelInfo.getLevelName(),
                levelInfo.getGameMode(),
                levelInfo.isHardcore(),
                levelInfo.getDifficulty(),
                enabled,
                levelInfo.getGameRules(),
                levelInfo.getDataConfiguration()
            ));

            for (ServerPlayerEntity serverPlayerEntity : server.getPlayerManager().getPlayerList())
            {
                server.getCommandManager().sendCommandTree(serverPlayerEntity);
                ServerNetwork.sendCheatsPermission(serverPlayerEntity, enabled);
            }
        }

        return 1;
    }

    private SystemCommands()
    {}
}
