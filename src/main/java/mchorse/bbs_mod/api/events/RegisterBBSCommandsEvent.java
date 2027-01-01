package mchorse.bbs_mod.api.events;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Set;

/**
 * Posted on {@code BBSMod.events} during command registration so addons can attach
 * custom subcommand trees directly under {@code /bbs}.
 */
public final class RegisterBBSCommandsEvent
{
    private static final Logger LOGGER = LoggerFactory.getLogger(RegisterBBSCommandsEvent.class);
    private static final Set<String> RESERVED = Set.of("morph", "film", "world", "collab", "system");

    private final LiteralArgumentBuilder<CommandSourceStack> root;
    private final CommandBuildContext registryAccess;
    private final Commands.CommandSelection environment;

    public RegisterBBSCommandsEvent(
        LiteralArgumentBuilder<CommandSourceStack> root,
        CommandBuildContext registryAccess,
        Commands.CommandSelection environment
    )
    {
        this.root = root;
        this.registryAccess = registryAccess;
        this.environment = environment;
    }

    public CommandBuildContext getRegistryAccess()
    {
        return this.registryAccess;
    }

    public Commands.CommandSelection getEnvironment()
    {
        return this.environment;
    }

    /**
     * Registers a subcommand node under {@code /bbs}. Returns {@code false} if the node is
     * {@code null} or collides with a built-in BBS category ({@code morph}, {@code film},
     * {@code world}, {@code collab}, {@code system}).
     */
    public boolean register(LiteralArgumentBuilder<CommandSourceStack> node)
    {
        if (node == null)
        {
            return false;
        }

        String literal = node.getLiteral();

        if (literal == null || literal.trim().isEmpty())
        {
            return false;
        }

        if (RESERVED.contains(literal.toLowerCase(Locale.ROOT)))
        {
            LOGGER.warn("Rejected addon /bbs subcommand '{}': name is reserved by built-in BBS categories.", literal);

            return false;
        }

        this.root.then(node);

        return true;
    }
}
