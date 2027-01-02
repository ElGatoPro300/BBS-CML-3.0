package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import java.util.function.Predicate;

/** What a command is made of, which the game sends to the clients. Since 26.4 all of it has to be something that can be written. */
public final class CommandNodes
{
    private CommandNodes()
    {}

    /** @param level from 0, for everybody, to 4, for the owners of the server */
    public static Predicate<CommandSourceStack> allows(int level)
    {
        return Commands.hasPermission(new PermissionCheck.Require(new Permission.HasCommandLevel(PermissionLevel.byId(level))));
    }

    /** Only a permission of the game can hide a command here, so this one is seen by everybody: the command has to ask for it when it runs. */
    public static LiteralArgumentBuilder<CommandSourceStack> visibleTo(LiteralArgumentBuilder<CommandSourceStack> node, Predicate<CommandSourceStack> condition)
    {
        return node;
    }

    /** What is only known by the server. */
    @SuppressWarnings("unchecked")
    public static SuggestionProvider<CommandSourceStack> suggestions(SuggestionProvider<CommandSourceStack> provider)
    {
        return SuggestionProviders.serverOnly((server, context, builder) -> context.getSource() instanceof CommandSourceStack
            ? provider.getSuggestions((CommandContext<CommandSourceStack>) (CommandContext<?>) context, builder)
            : builder.buildFuture());
    }
}
