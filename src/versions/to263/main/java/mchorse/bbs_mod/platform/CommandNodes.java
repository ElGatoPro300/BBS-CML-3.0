package mchorse.bbs_mod.platform;

import net.minecraft.commands.CommandSourceStack;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;

import java.util.function.Predicate;

/** What a command is made of, which the game sends to the clients. */
public final class CommandNodes
{
    private CommandNodes()
    {}

    /** @param level from 0, for everybody, to 4, for the owners of the server */
    public static Predicate<CommandSourceStack> allows(int level)
    {
        return (source) -> Operators.allows(source, level);
    }

    /** Hides a command from who cannot use it. The command has to ask for it again when it runs. */
    public static LiteralArgumentBuilder<CommandSourceStack> visibleTo(LiteralArgumentBuilder<CommandSourceStack> node, Predicate<CommandSourceStack> condition)
    {
        return node.requires(condition);
    }

    /** What is only known by the server. */
    public static SuggestionProvider<CommandSourceStack> suggestions(SuggestionProvider<CommandSourceStack> provider)
    {
        return provider;
    }
}
