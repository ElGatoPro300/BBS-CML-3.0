package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.utils.AssetPaths;

import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

/** Administrator recovery for deleted-model upload tombstones, without restoring deleted files. */
public final class CollabModelCommands
{
    public static final String RESTORED_KEY = "bbs.collab.assets.restore_success";
    public static final String INVALID_KEY = "bbs.collab.assets.restore_invalid";

    private CollabModelCommands()
    {}

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher)
    {
        dispatcher.register(CommandManager.literal("bbstogether")
            .then(CommandManager.literal("restore")
                .requires(CollabModelCommands::canRestore)
                .then(CommandManager.argument("model", StringArgumentType.greedyString())
                    .executes(context -> restore(context.getSource(), StringArgumentType.getString(context, "model"))))));
    }

    public static boolean canRestore(ServerCommandSource source)
    {
        return !source.isExecutedByPlayer() || net.minecraft.server.command.CommandManager.requirePermissionLevel(net.minecraft.server.command.CommandManager.GAMEMASTERS_CHECK).test(source)
            || BbsOpManager.getLevel(source.getPlayer()) >= BbsOpStore.LEVEL_ADMIN;
    }

    private static int restore(ServerCommandSource source, String modelId)
    {
        if (!AssetPaths.isSafeRelative(modelId))
        {
            source.sendError(Text.translatable(INVALID_KEY, modelId));
            return 0;
        }

        AssetTombstones.unmark(modelId);
        source.sendFeedback(() -> Text.translatable(RESTORED_KEY, modelId), true);
        return 1;
    }
}
