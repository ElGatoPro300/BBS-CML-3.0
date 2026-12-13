package mchorse.bbs_mod;

import mchorse.bbs_mod.api.events.RegisterBBSCommandsEvent;
import mchorse.bbs_mod.commands.CollabCommands;
import mchorse.bbs_mod.commands.FilmCommands;
import mchorse.bbs_mod.commands.MorphCommands;
import mchorse.bbs_mod.commands.SkinCommands;
import mchorse.bbs_mod.commands.SystemCommands;
import mchorse.bbs_mod.commands.WorldCommands;

import net.minecraft.command.CommandRegistryAccess;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import java.util.function.Predicate;

/**
 * Root command orchestrator registering all BBS server commands under {@code /bbs}.
 */
public final class BBSCommands
{
    public static void register(CommandDispatcher<ServerCommandSource> dispatcher, CommandRegistryAccess registryAccess, CommandManager.RegistrationEnvironment environment)
    {
        Predicate<ServerCommandSource> hasPermissions = CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK);
        LiteralArgumentBuilder<ServerCommandSource> bbs = CommandManager.literal("bbs")
            .requires((source) -> true);

        bbs.then(MorphCommands.buildNode(hasPermissions));
        bbs.then(FilmCommands.buildNode(hasPermissions));
        bbs.then(WorldCommands.buildNode(hasPermissions));
        bbs.then(SkinCommands.buildNode(hasPermissions));
        bbs.then(CollabCommands.buildNode());
        bbs.then(SystemCommands.buildNode(environment));

        BBSMod.events.post(new RegisterBBSCommandsEvent(bbs, registryAccess, environment));

        dispatcher.register(bbs);
    }

    private BBSCommands()
    {}
}
