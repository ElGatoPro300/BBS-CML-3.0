package mchorse.bbs_mod.collab.permissions;

import net.minecraft.command.CommandSource;
import net.minecraft.command.EntitySelector;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import java.util.Collection;

/**
 * Registers and executes {@code /bbsop <targets> ...} permission commands.
 */
public final class BbsOpCommand
{
    private static final SuggestionProvider<ServerCommandSource> DOMAIN_SUGGESTIONS = (ctx, builder) ->
    {
        for (BbsOpDomain domain : BbsOpDomain.values())
        {
            builder.suggest(domain.id);
        }

        return builder.buildFuture();
    };

    private static final SuggestionProvider<ServerCommandSource> MODE_SUGGESTIONS = (ctx, builder) ->
        CommandSource.suggestMatching(new String[]{"allow", "deny", "reset"}, builder);

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher)
    {
        RequiredArgumentBuilder<ServerCommandSource, EntitySelector> target = CommandManager.argument("targets", EntityArgumentType.players())
            .executes((ctx) -> queryLevels(ctx.getSource(), EntityArgumentType.getPlayers(ctx, "targets")));

        target.then(CommandManager.argument("level", IntegerArgumentType.integer(BbsOpStore.LEVEL_VIEW_ONLY, BbsOpStore.LEVEL_ADMIN))
            .executes((ctx) -> setLevels(
                ctx.getSource(),
                EntityArgumentType.getPlayers(ctx, "targets"),
                IntegerArgumentType.getInteger(ctx, "level")
            )));

        LiteralArgumentBuilder<ServerCommandSource> grant = CommandManager.literal("grant");

        grant.then(CommandManager.literal("reset")
            .executes((ctx) -> resetGrants(ctx.getSource(), EntityArgumentType.getPlayers(ctx, "targets"))));

        grant.then(CommandManager.argument("domain", StringArgumentType.word())
            .suggests(DOMAIN_SUGGESTIONS)
            .then(CommandManager.literal("reset")
                .executes((ctx) -> resetGrants(ctx.getSource(), EntityArgumentType.getPlayers(ctx, "targets"))))
            .then(CommandManager.argument("mode", StringArgumentType.word())
                .suggests(MODE_SUGGESTIONS)
                .executes((ctx) -> setGrant(
                    ctx.getSource(),
                    EntityArgumentType.getPlayers(ctx, "targets"),
                    StringArgumentType.getString(ctx, "domain"),
                    StringArgumentType.getString(ctx, "mode")
                ))));

        target.then(grant);

        LiteralArgumentBuilder<ServerCommandSource> root = CommandManager.literal("bbsop")
            .requires(BbsOpCommand::canUseBbsOp)
            .then(target);

        dispatcher.register(root);
    }

    private static boolean canUseBbsOp(ServerCommandSource source)
    {
        if (!source.isExecutedByPlayer())
        {
            return true;
        }

        if (net.minecraft.server.command.CommandManager.requirePermissionLevel(net.minecraft.server.command.CommandManager.GAMEMASTERS_CHECK).test(source))
        {
            return true;
        }

        ServerPlayerEntity player = source.getPlayer();

        return player != null && BbsOpManager.getLevel(player) >= BbsOpStore.LEVEL_ADMIN;
    }

    private static int queryLevels(ServerCommandSource source, Collection<ServerPlayerEntity> players)
    {
        for (ServerPlayerEntity player : players)
        {
            int level = BbsOpManager.getLevel(player);
            String name = player.getGameProfile().name();

            source.sendFeedback(() -> Text.translatable("bbs.collab.bbsop.query", name, level), false);
        }

        return players.size();
    }

    private static int setLevels(ServerCommandSource source, Collection<ServerPlayerEntity> players, int level)
    {
        for (ServerPlayerEntity player : players)
        {
            BbsOpManager.setLevel(source.getServer(), player.getUuid(), level);

            String name = player.getGameProfile().name();

            source.sendFeedback(() -> Text.translatable("bbs.collab.bbsop.set", name, level), true);
        }

        return players.size();
    }

    private static int resetGrants(ServerCommandSource source, Collection<ServerPlayerEntity> players)
    {
        for (ServerPlayerEntity player : players)
        {
            BbsOpManager.resetGrants(source.getServer(), player.getUuid());

            String name = player.getGameProfile().name();

            source.sendFeedback(() -> Text.translatable("bbs.collab.bbsop.command.grants_reset", name), true);
        }

        return players.size();
    }

    private static int setGrant(ServerCommandSource source, Collection<ServerPlayerEntity> players, String domainId, String mode)
    {
        BbsOpDomain domain = BbsOpDomain.byId(domainId);

        if (domain == null)
        {
            source.sendError(Text.translatable("bbs.collab.bbsop.command.unknown_domain", domainId));

            return 0;
        }

        if (mode.equalsIgnoreCase("reset"))
        {
            return resetGrants(source, players);
        }

        Boolean allow = parseMode(mode);

        if (allow == null)
        {
            source.sendError(Text.translatable("bbs.collab.bbsop.command.invalid_mode"));

            return 0;
        }

        for (ServerPlayerEntity player : players)
        {
            BbsOpManager.setGrant(source.getServer(), player.getUuid(), domain, allow);

            String name = player.getGameProfile().name();
            String key = allow ? "bbs.collab.bbsop.command.grant_allowed" : "bbs.collab.bbsop.command.grant_denied";

            source.sendFeedback(() -> Text.translatable(key, domain.id, name), true);
        }

        return players.size();
    }

    private static Boolean parseMode(String mode)
    {
        if (mode.equalsIgnoreCase("allow") || mode.equalsIgnoreCase("on") || mode.equalsIgnoreCase("true"))
        {
            return Boolean.TRUE;
        }

        if (mode.equalsIgnoreCase("deny") || mode.equalsIgnoreCase("off") || mode.equalsIgnoreCase("false"))
        {
            return Boolean.FALSE;
        }

        return null;
    }

    private BbsOpCommand()
    {}
}
