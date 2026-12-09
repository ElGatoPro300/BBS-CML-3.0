package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.command.EntitySelector;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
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
    private static final SuggestionProvider<ServerCommandSource> FILM_SUGGESTIONS = (ctx, builder) ->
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
    };

    public static LiteralArgumentBuilder<ServerCommandSource> buildNode(Predicate<ServerCommandSource> hasPermissions)
    {
        LiteralArgumentBuilder<ServerCommandSource> film = CommandManager.literal("film")
            .requires(hasPermissions);

        LiteralArgumentBuilder<ServerCommandSource> play = CommandManager.literal("play");
        LiteralArgumentBuilder<ServerCommandSource> stop = CommandManager.literal("stop");
        RequiredArgumentBuilder<ServerCommandSource, EntitySelector> target = CommandManager.argument("target", EntityArgumentType.players());
        RequiredArgumentBuilder<ServerCommandSource, String> playFilm = CommandManager.argument("film", StringArgumentType.string())
            .suggests(FILM_SUGGESTIONS);
        RequiredArgumentBuilder<ServerCommandSource, String> stopFilm = CommandManager.argument("film", StringArgumentType.string())
            .suggests(FILM_SUGGESTIONS);
        RequiredArgumentBuilder<ServerCommandSource, Boolean> camera = CommandManager.argument("camera", BoolArgumentType.bool());

        film.then(target
            .then(play.then(playFilm
                .executes((source) -> playFilm(source, true))
                .then(camera.executes((source) -> playFilm(source, BoolArgumentType.getBool(source, "camera"))))))
            .then(stop.then(stopFilm
                .executes(FilmCommands::stopFilm))));

        film.then(CommandManager.literal("dc")
            .then(CommandManager.literal("start").executes(FilmCommands::startDamageControl))
            .then(CommandManager.literal("stop").executes(FilmCommands::stopDamageControl))
            .then(CommandManager.literal("shutdown").executes(FilmCommands::shutdownDamageControl)));

        return film;
    }

    private static int playFilm(CommandContext<ServerCommandSource> source, boolean withCamera) throws CommandSyntaxException
    {
        Collection<ServerPlayerEntity> players = EntityArgumentType.getPlayers(source, "target");
        String filmId = StringArgumentType.getString(source, "film");

        for (ServerPlayerEntity player : players)
        {
            ServerNetwork.sendPlayFilm(player, filmId, withCamera);
        }

        return 1;
    }

    private static int stopFilm(CommandContext<ServerCommandSource> source) throws CommandSyntaxException
    {
        Collection<ServerPlayerEntity> players = EntityArgumentType.getPlayers(source, "target");
        String filmId = StringArgumentType.getString(source, "film");

        /* The playback runs on the server, so stopping only the clients would leave it driving
         * the bound player and the actors: sprint, item use, sounds and so on. */
        BBSMod.getActions().stop(filmId);

        for (ServerPlayerEntity player : players)
        {
            ServerNetwork.sendStopFilm(player, filmId);
        }

        return 1;
    }

    private static int startDamageControl(CommandContext<ServerCommandSource> source)
    {
        BBSMod.getActions().trackDamage(source.getSource().getWorld());

        return 1;
    }

    private static int stopDamageControl(CommandContext<ServerCommandSource> source)
    {
        BBSMod.getActions().stopDamage(source.getSource().getWorld());

        return 1;
    }

    private static int shutdownDamageControl(CommandContext<ServerCommandSource> source)
    {
        BBSMod.getActions().resetDamage(source.getSource().getWorld());

        return 1;
    }

    private FilmCommands()
    {}
}
