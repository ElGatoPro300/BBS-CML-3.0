package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.collab.permissions.BbsOpCommand;
import mchorse.bbs_mod.collab.permissions.CollabModelCommands;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

/**
 * Registers the {@code /bbs collab} command category (permissions and asset tombstone recovery).
 */
public final class CollabCommands
{
    public static LiteralArgumentBuilder<CommandSourceStack> buildNode()
    {
        LiteralArgumentBuilder<CommandSourceStack> collab = Commands.literal("collab");

        collab.then(BbsOpCommand.buildNode());
        collab.then(CollabModelCommands.buildNode());

        return collab;
    }

    private CollabCommands()
    {}
}
