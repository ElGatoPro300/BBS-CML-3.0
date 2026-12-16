package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.IdentifierException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.phys.Vec3;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.List;
import java.util.function.Predicate;

/**
 * Registers the {@code /bbs world} command category (model blocks, structures, and explosions).
 */
public final class WorldCommands
{
    public static LiteralArgumentBuilder<CommandSourceStack> buildNode(Predicate<CommandSourceStack> hasPermissions)
    {
        LiteralArgumentBuilder<CommandSourceStack> world = Commands.literal("world")
            .requires(hasPermissions);

        world.then(buildModelBlockNode());
        world.then(buildStructuresNode());
        world.then(buildBoomNode());

        return world;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildModelBlockNode()
    {
        LiteralArgumentBuilder<CommandSourceStack> modelBlock = Commands.literal("model_block");
        RequiredArgumentBuilder<CommandSourceStack, Coordinates> coords = Commands.argument("coords", BlockPosArgument.blockPos());
        RequiredArgumentBuilder<CommandSourceStack, String> state = Commands.argument("state", StringArgument.string())
            .suggests(SuggestionProviders.serverOnly((server, ctx, builder) ->
            {
                if (ctx.getSource() instanceof CommandSourceStack source)
                {
                    @SuppressWarnings("unchecked")
                    CommandContext<CommandSourceStack> stackCtx = (CommandContext<CommandSourceStack>) (CommandContext<?>) ctx;
                    BlockPos pos = BlockPosArgument.getBlockPos(stackCtx, "coords");
                    BlockEntity blockEntity = source.getLevel().getBlockEntity(pos);

                    if (blockEntity instanceof ModelBlockEntity block)
                    {
                        Form form = block.getProperties().getForm();

                        if (form != null)
                        {
                            for (AnimationState animationState : form.states.getAllTyped())
                            {
                                String customId = animationState.customId.get();

                                builder.suggest(customId.trim().isEmpty() ? animationState.id.get() : customId);
                            }
                        }
                    }
                }

                return builder.buildFuture();
            }));

        modelBlock.then(Commands.literal("play_state")
            .then(coords.then(state.executes(WorldCommands::playModelBlockState))));

        modelBlock.then(Commands.literal("refresh")
            .then(Commands.argument("random_range", IntegerArgument.integer())
                .executes(WorldCommands::refreshModelBlocks)));

        return modelBlock;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildStructuresNode()
    {
        return Commands.literal("structures")
            .then(Commands.literal("save")
                .then(Commands.argument("name", StringArgument.word())
                    .then(Commands.argument("from", BlockPosArgument.blockPos())
                        .then(Commands.argument("to", BlockPosArgument.blockPos())
                            .executes(WorldCommands::saveStructure)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> buildBoomNode()
    {
        return Commands.literal("boom")
            .then(Commands.argument("pos", Vec3Argument.vec3())
                .then(Commands.argument("radius", FloatArgument.floatArg(1F))
                    .then(Commands.argument("fire", BooleanArgument.bool())
                        .executes(WorldCommands::createExplosion))));
    }

    private static int playModelBlockState(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException
    {
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "coords");
        String animationState = StringArgument.getString(ctx, "state");
        BlockEntity blockEntity = ctx.getSource().getLevel().getBlockEntity(pos);

        if (blockEntity instanceof ModelBlockEntity)
        {
            for (ServerPlayer player : ctx.getSource().getLevel().players())
            {
                if (player.blockPosition().distSqr(pos) <= Math.pow(BBSSettings.modelBlockAnimationStateDistance.get(), 2))
                {
                    ServerNetwork.sendModelBlockState(player, pos, animationState);
                }
            }

            return 1;
        }

        return 0;
    }

    private static int refreshModelBlocks(CommandContext<CommandSourceStack> ctx)
    {
        int range = IntegerArgument.getInteger(ctx, "random_range");

        for (ServerPlayer player : ctx.getSource().getServer().getPlayerList().getPlayers())
        {
            ServerNetwork.sendReloadModelBlocks(player, range);
        }

        return 1;
    }

    private static int saveStructure(CommandContext<CommandSourceStack> source) throws CommandSyntaxException
    {
        String name = StringArgument.getString(source, "name");
        BlockPos from = BlockPosArgument.getBlockPos(source, "from");
        BlockPos to = BlockPosArgument.getBlockPos(source, "to");

        ServerLevel world = source.getSource().getLevel();
        StructureTemplateManager structureTemplateManager = world.getStructureTemplateManager();
        Identifier id;

        try
        {
            id = Identifier.parse(name);
        }
        catch (IdentifierException e)
        {
            return 0;
        }

        BlockPos min = new BlockPos(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()));
        BlockPos max = new BlockPos(Math.max(from.getX(), to.getX()), Math.max(from.getY(), to.getY()), Math.max(from.getZ(), to.getZ()));
        BlockPos size = max.subtract(min).offset(1, 1, 1);
        StructureTemplate structureTemplate = StructureTemplate.createFromWorld(world, min, size, "", true, List.of(Blocks.STRUCTURE_VOID));

        structureTemplateManager.store(id, structureTemplate);

        return structureTemplateManager.save(id) ? 1 : 0;
    }

    private static int createExplosion(CommandContext<CommandSourceStack> ctx)
    {
        CommandSourceStack source = ctx.getSource();
        Vec3 pos = Vec3Argument.getVec3(ctx, "pos");
        float radius = FloatArgument.getFloat(ctx, "radius");
        boolean fire = BooleanArgument.getBool(ctx, "fire");

        source.getLevel().explode(null, pos.x, pos.y, pos.z, radius, fire, Level.ExplosionInteraction.BLOCK);

        return 1;
    }

    private WorldCommands()
    {}
}
