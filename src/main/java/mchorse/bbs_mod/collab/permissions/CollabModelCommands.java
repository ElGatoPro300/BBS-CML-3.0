package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.utils.AssetPaths;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

/** Administrator recovery for deleted-model upload tombstones, without restoring deleted files. */
public final class CollabModelCommands
{
    public static final String RESTORED_KEY = "bbs.collab.assets.restore_success";
    public static final String INVALID_KEY = "bbs.collab.assets.restore_invalid";

    private CollabModelCommands()
    {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher)
    {
        dispatcher.register(Commands.literal("bbstogether")
            .then(Commands.literal("restore")
                .requires(CollabModelCommands::canRestore)
                .then(Commands.argument("model", StringArgumentType.greedyString())
                    .executes(context -> restore(context.getSource(), StringArgumentType.getString(context, "model"))))));
    }

    public static boolean canRestore(CommandSourceStack source)
    {
        return !source.isPlayer() || source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)
            || BbsOpManager.getLevel(source.getPlayer()) >= BbsOpStore.LEVEL_ADMIN;
    }

    private static int restore(CommandSourceStack source, String modelId)
    {
        if (!AssetPaths.isSafeRelative(modelId))
        {
            source.sendFailure(Component.translatable(INVALID_KEY, modelId));
            return 0;
        }

        AssetTombstones.unmark(modelId);
        source.sendSuccess(() -> Component.translatable(RESTORED_KEY, modelId), true);
        return 1;
    }
}
