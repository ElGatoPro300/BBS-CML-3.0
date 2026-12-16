package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.level.ServerPlayer;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import java.util.Collection;
import java.util.function.Predicate;

/**
 * Registers the {@code /bbs film} command category (film playback and damage control).
 */
public final class FilmCommands
{
    private static final SuggestionProvider<CommandSourceStack> FILM_SUGGESTIONS = SuggestionProviders.serverOnly((server, ctx, builder) ->
    {
        for (String key : BBSMod.getFilms().getKeys())
        {
            /* Folders come back with a trailing slash and are not a film to play. */
            if (!key.endsWith("/"))
            {
                builder.suggest(key);
            }
        }

        return builder.buildFuture();
    });

    public static LiteralArgumentBuilder<CommandSourceStack> buildNode(Predicate<CommandSourceStack> hasPermissions)
    {
        LiteralArgumentBuilder<CommandSourceStack> film = Commands.literal("film")
            .requires(hasPermissions);

        LiteralArgumentBuilder<CommandSourceStack> play = Commands.literal("play");
        LiteralArgumentBuilder<CommandSourceStack> stop = Commands.literal("stop");
        RequiredArgumentBuilder<CommandSourceStack, EntitySelector> target = Commands.argument("target", EntityArgument.players());
        RequiredArgumentBuilder<CommandSourceStack, String> playFilm = Commands.argument("film", StringArgument.string())
            .suggests(FILM_SUGGESTIONS);
        RequiredArgumentBuilder<CommandSourceStack, String> stopFilm = Commands.argument("film", StringArgument.string())
            .suggests(FILM_SUGGESTIONS);
        RequiredArgumentBuilder<CommandSourceStack, Boolean> camera = Commands.argument("camera", BooleanArgument.bool());

        film.then(target
            .then(play.then(playFilm
                .executes((source) -> playFilm(source, true))
                .then(camera.executes((source) -> playFilm(source, BooleanArgument.getBool(source, "camera"))))))
            .then(stop.then(stopFilm
                .executes(FilmCommands::stopFilm))));

        film.then(Commands.literal("dc")
            .then(Commands.literal("start").executes(FilmCommands::startDamageControl))
            .then(Commands.literal("stop").executes(FilmCommands::stopDamageControl))
            .then(Commands.literal("shutdown").executes(FilmCommands::shutdownDamageControl)));

        return film;
    }

    private static int playFilm(CommandContext<CommandSourceStack> source, boolean withCamera) throws CommandSyntaxException
    {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(source, "target");
        String filmId = StringArgument.getString(source, "film");

        for (ServerPlayer player : players)
        {
            ServerNetwork.sendPlayFilm(player, filmId, withCamera);
        }

        return 1;
    }

    private static int stopFilm(CommandContext<CommandSourceStack> source) throws CommandSyntaxException
    {
        Collection<ServerPlayer> players = EntityArgument.getPlayers(source, "target");
        String filmId = StringArgument.getString(source, "film");

        /* The playback runs on the server, so stopping only the clients would leave it driving
         * the bound player and the actors: sprint, item use, sounds and so on. */
        BBSMod.getActions().stop(filmId);

        for (ServerPlayer player : players)
        {
            ServerNetwork.sendStopFilm(player, filmId);
        }

        return 1;
    }

    private static int startDamageControl(CommandContext<CommandSourceStack> source)
    {
        BBSMod.getActions().trackDamage(source.getSource().getLevel());

        return 1;
    }

    private static int stopDamageControl(CommandContext<CommandSourceStack> source)
    {
        BBSMod.getActions().stopDamage(source.getSource().getLevel());

        return 1;
    }

    private static int shutdownDamageControl(CommandContext<CommandSourceStack> source)
    {
        BBSMod.getActions().resetDamage(source.getSource().getLevel());

        return 1;
    }

    private FilmCommands()
    {}
}
