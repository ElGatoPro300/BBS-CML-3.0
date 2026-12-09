package mchorse.bbs_mod.collab.permissions;

import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.utils.AssetPaths;

import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;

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

    public static LiteralArgumentBuilder<ServerCommandSource> buildNode()
    {
        return CommandManager.literal("assets")
            .requires(CollabModelCommands::canRestore)
            .then(CommandManager.literal("restore")
                .then(CommandManager.argument("model", StringArgumentType.greedyString())
                    .executes((context) -> restore(context.getSource(), StringArgumentType.getString(context, "model")))));
    }

    public static boolean canRestore(ServerCommandSource source)
    {
        return !source.isExecutedByPlayer() || CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK).test(source)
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

    private CollabModelCommands()
    {}
}
