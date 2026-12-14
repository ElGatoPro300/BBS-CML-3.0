package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.network.ServerNetwork;
import mchorse.bbs_mod.utils.skin.MojangApiClient;
import mchorse.bbs_mod.utils.skin.SkinDownloader;
import mchorse.bbs_mod.utils.skin.SkinManager;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Predicate;

/** {@code /bbs getskin}: saves the skin of a player (by name, or from a web address) for every player to use in their forms. */
public final class SkinCommands
{
    private static final Executor EXECUTOR = Executors.newCachedThreadPool((runnable) ->
    {
        Thread thread = new Thread(runnable, "BBS-GetSkin");

        thread.setDaemon(true);

        return thread;
    });

    private static final MojangApiClient MOJANG_API = new MojangApiClient();
    private static final SkinDownloader DOWNLOADER = new SkinDownloader();

    private SkinCommands()
    {}

    public static LiteralArgumentBuilder<CommandSourceStack> buildNode(Predicate<CommandSourceStack> hasPermissions)
    {
        LiteralArgumentBuilder<CommandSourceStack> getSkin = Commands.literal("getskin").requires(hasPermissions);
        RequiredArgumentBuilder<CommandSourceStack, String> player = Commands.argument("player", StringArgumentType.word());
        RequiredArgumentBuilder<CommandSourceStack, String> link = Commands.argument("link", StringArgumentType.string());
        RequiredArgumentBuilder<CommandSourceStack, String> saveName = Commands.argument("name", StringArgumentType.word());

        player.executes(SkinCommands::executeByName);
        saveName.executes(SkinCommands::executeByUrl);

        getSkin.then(Commands.literal("name").then(player));
        getSkin.then(Commands.literal("url").then(link.then(saveName)));

        return getSkin;
    }

    private static int executeByName(CommandContext<CommandSourceStack> context)
    {
        String playerName = StringArgumentType.getString(context, "player");

        run(context.getSource(), () -> MOJANG_API.getSkinUrlFromName(playerName), playerName);

        return 1;
    }

    private static int executeByUrl(CommandContext<CommandSourceStack> context)
    {
        String link = StringArgumentType.getString(context, "link");

        run(context.getSource(), () -> link, StringArgumentType.getString(context, "name"));

        return 1;
    }

    private static void run(CommandSourceStack source, UrlSupplier urlSupplier, String saveName)
    {
        source.sendSuccess(() -> Component.translatable("bbs.command.getskin.downloading"), false);

        CompletableFuture
            .supplyAsync(() -> download(urlSupplier), EXECUTOR)
            .thenAcceptAsync((bytes) -> save(source, bytes, saveName), source.getServer())
            .exceptionally((throwable) -> fail(source, throwable));
    }

    private static byte[] download(UrlSupplier urlSupplier)
    {
        try
        {
            return DOWNLOADER.downloadSkin(urlSupplier.get());
        }
        catch (Exception e)
        {
            throw new RuntimeException(e);
        }
    }

    private static void save(CommandSourceStack source, byte[] bytes, String saveName)
    {
        try
        {
            SkinManager.saveSkin(saveName, bytes);
            ServerNetwork.sendSkinToAll(source.getServer(), bytes, saveName);
            source.sendSuccess(() -> Component.translatable("bbs.command.getskin.success"), true);
        }
        catch (Exception e)
        {
            source.sendFailure(Component.translatable("bbs.command.getskin.error", e.getMessage()));
        }
    }

    private static Void fail(CommandSourceStack source, Throwable throwable)
    {
        Throwable cause = throwable.getCause() == null ? throwable : throwable.getCause();

        source.sendFailure(Component.translatable("bbs.command.getskin.error", cause.getMessage()));

        return null;
    }

    @FunctionalInterface
    private interface UrlSupplier
    {
        String get() throws Exception;
    }
}
