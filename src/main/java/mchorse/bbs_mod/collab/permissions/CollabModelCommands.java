package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.platform.CommandNodes;
import mchorse.bbs_mod.platform.Operators;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

/**
 * Administrator recovery for deleted-model upload tombstones ({@code /bbs collab assets restore <model>}),
 * without restoring deleted files.
 */
public final class CollabModelCommands
{
    public static final String RESTORED_KEY = "bbs.collab.assets.restore_success";
    public static final String INVALID_KEY = "bbs.collab.assets.restore_invalid";

    public static LiteralArgumentBuilder<CommandSourceStack> buildNode()
    {
        return CommandNodes.visibleTo(Commands.literal("assets"), CollabModelCommands::canRestore)
            .then(Commands.literal("restore")
                .then(Commands.argument("model", StringArgumentType.greedyString())
                    .executes((context) -> restore(context.getSource(), StringArgumentType.getString(context, "model")))));
    }

    public static boolean canRestore(CommandSourceStack source)
    {
        return !source.isPlayer() || Operators.allows(source, 2)
            || BbsOpManager.getLevel(source.getPlayer()) >= BbsOpStore.LEVEL_ADMIN;
    }

    private static int restore(CommandSourceStack source, String modelId)
    {
        if (!canRestore(source))
        {
            return 0;
        }

        if (!AssetPaths.isSafeRelative(modelId))
        {
            source.sendFailure(Component.translatable(INVALID_KEY, modelId));

            return 0;
        }

        AssetTombstones.unmark(modelId);
        source.sendSuccess(() -> Component.translatable(RESTORED_KEY, modelId), true);

        return 1;
    }

    private CollabModelCommands()
    {}
}
