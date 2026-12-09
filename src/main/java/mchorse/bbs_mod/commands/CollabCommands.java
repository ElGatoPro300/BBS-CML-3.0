package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.collab.permissions.BbsOpCommand;
import mchorse.bbs_mod.collab.permissions.CollabModelCommands;

import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

/**
 * Registers the {@code /bbs collab} command category (permissions and asset tombstone recovery).
 */
public final class CollabCommands
{
    public static LiteralArgumentBuilder<ServerCommandSource> buildNode()
    {
        LiteralArgumentBuilder<ServerCommandSource> collab = CommandManager.literal("collab");

        collab.then(BbsOpCommand.buildNode());
        collab.then(CollabModelCommands.buildNode());

        return collab;
    }

    private CollabCommands()
    {}
}
