package mchorse.bbs_mod.collab.permissions;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import java.util.Collection;

/**
 * Builds and executes {@code /bbs collab op <targets> ...} permission commands.
 */
public final class BbsOpCommand
{
    private static final SuggestionProvider<CommandSourceStack> DOMAIN_SUGGESTIONS = SuggestionProviders.serverOnly((server, ctx, builder) ->
    {
        for (BbsOpDomain domain : BbsOpDomain.values())
        {
            builder.suggest(domain.id);
        }

        return builder.buildFuture();
    });

    private static final SuggestionProvider<CommandSourceStack> MODE_SUGGESTIONS = SuggestionProviders.serverOnly((server, ctx, builder) ->
    {
        for (String mode : new String[]{"allow", "deny", "reset"})
        {
            builder.suggest(mode);
        }

        return builder.buildFuture();
    });

    public static LiteralArgumentBuilder<CommandSourceStack> buildNode()
    {
        RequiredArgumentBuilder<CommandSourceStack, EntitySelector> target = Commands.argument("targets", EntityArgument.players())
            .executes((ctx) -> queryLevels(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")));

        target.then(Commands.argument("level", IntegerArgument.integer(BbsOpStore.LEVEL_VIEW_ONLY, BbsOpStore.LEVEL_ADMIN))
            .executes((ctx) -> setLevels(
                ctx.getSource(),
                EntityArgument.getPlayers(ctx, "targets"),
                IntegerArgument.getInteger(ctx, "level")
            )));

        LiteralArgumentBuilder<CommandSourceStack> grant = Commands.literal("grant");

        grant.then(Commands.literal("reset")
            .executes((ctx) -> resetGrants(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"))));

        grant.then(Commands.argument("domain", StringArgument.word())
            .suggests(DOMAIN_SUGGESTIONS)
            .then(Commands.literal("reset")
                .executes((ctx) -> resetGrants(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"))))
            .then(Commands.argument("mode", StringArgument.word())
                .suggests(MODE_SUGGESTIONS)
                .executes((ctx) -> setGrant(
                    ctx.getSource(),
                    EntityArgument.getPlayers(ctx, "targets"),
                    StringArgument.getString(ctx, "domain"),
                    StringArgument.getString(ctx, "mode")
                ))));

        target.then(grant);

        return Commands.literal("op")
            .then(target);
    }

    private static boolean canUseBbsOp(CommandSourceStack source)
    {
        if (!source.isPlayer())
        {
            return true;
        }

        if (source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
        {
            return true;
        }

        ServerPlayer player = source.getPlayer();

        return player != null && BbsOpManager.getLevel(player) >= BbsOpStore.LEVEL_ADMIN;
    }

    private static int queryLevels(CommandSourceStack source, Collection<ServerPlayer> players)
    {
        if (!canUseBbsOp(source))
        {
            return 0;
        }

        for (ServerPlayer player : players)
        {
            int level = BbsOpManager.getLevel(player);
            String name = player.getGameProfile().name();

            source.sendSuccess(() -> Component.translatable("bbs.collab.bbsop.query", name, level), false);
        }

        return players.size();
    }

    private static int setLevels(CommandSourceStack source, Collection<ServerPlayer> players, int level)
    {
        if (!canUseBbsOp(source))
        {
            return 0;
        }

        for (ServerPlayer player : players)
        {
            BbsOpManager.setLevel(source.getServer(), player.getUUID(), level);

            String name = player.getGameProfile().name();

            source.sendSuccess(() -> Component.translatable("bbs.collab.bbsop.set", name, level), true);
        }

        return players.size();
    }

    private static int resetGrants(CommandSourceStack source, Collection<ServerPlayer> players)
    {
        if (!canUseBbsOp(source))
        {
            return 0;
        }

        for (ServerPlayer player : players)
        {
            BbsOpManager.resetGrants(source.getServer(), player.getUUID());

            String name = player.getGameProfile().name();

            source.sendSuccess(() -> Component.translatable("bbs.collab.bbsop.command.grants_reset", name), true);
        }

        return players.size();
    }

    private static int setGrant(CommandSourceStack source, Collection<ServerPlayer> players, String domainId, String mode)
    {
        if (!canUseBbsOp(source))
        {
            return 0;
        }

        BbsOpDomain domain = BbsOpDomain.byId(domainId);

        if (domain == null)
        {
            source.sendFailure(Component.translatable("bbs.collab.bbsop.command.unknown_domain", domainId));

            return 0;
        }

        if (mode.equalsIgnoreCase("reset"))
        {
            return resetGrants(source, players);
        }

        Boolean allow = parseMode(mode);

        if (allow == null)
        {
            source.sendFailure(Component.translatable("bbs.collab.bbsop.command.invalid_mode"));

            return 0;
        }

        for (ServerPlayer player : players)
        {
            BbsOpManager.setGrant(source.getServer(), player.getUUID(), domain, allow);

            String name = player.getGameProfile().name();
            String key = allow ? "bbs.collab.bbsop.command.grant_allowed" : "bbs.collab.bbsop.command.grant_denied";

            source.sendSuccess(() -> Component.translatable(key, domain.id, name), true);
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
