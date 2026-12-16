package mchorse.bbs_mod;

import mchorse.bbs_mod.api.events.RegisterBBSCommandsEvent;
import mchorse.bbs_mod.commands.CollabCommands;
import mchorse.bbs_mod.commands.FilmCommands;
import mchorse.bbs_mod.commands.MorphCommands;
import mchorse.bbs_mod.commands.SkinCommands;
import mchorse.bbs_mod.commands.SystemCommands;
import mchorse.bbs_mod.commands.WorldCommands;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import java.util.function.Predicate;

/**
 * Root command orchestrator registering all BBS server commands under {@code /bbs}.
 */
public final class BBSCommands
{
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext registryAccess, Commands.CommandSelection environment)
    {
        Predicate<CommandSourceStack> hasPermissions = Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
        LiteralArgumentBuilder<CommandSourceStack> bbs = Commands.literal("bbs");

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
