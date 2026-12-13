package mchorse.bbs_mod.commands;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.states.AnimationState;
import mchorse.bbs_mod.network.ServerNetwork;

import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.command.argument.PosArgument;
import net.minecraft.command.argument.Vec3ArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.InvalidIdentifierException;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import java.util.List;
import java.util.function.Predicate;

/**
 * Registers the {@code /bbs world} command category (model blocks, structures, and explosions).
 */
public final class WorldCommands
{
    public static LiteralArgumentBuilder<ServerCommandSource> buildNode(Predicate<ServerCommandSource> hasPermissions)
    {
        LiteralArgumentBuilder<ServerCommandSource> world = CommandManager.literal("world")
            .requires(hasPermissions);

        world.then(buildModelBlockNode());
        world.then(buildStructuresNode());
        world.then(buildBoomNode());

        return world;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildModelBlockNode()
    {
        LiteralArgumentBuilder<ServerCommandSource> modelBlock = CommandManager.literal("model_block");
        RequiredArgumentBuilder<ServerCommandSource, PosArgument> coords = CommandManager.argument("coords", BlockPosArgumentType.blockPos());
        RequiredArgumentBuilder<ServerCommandSource, String> state = CommandManager.argument("state", StringArgumentType.string())
            .suggests((ctx, builder) ->
            {
                BlockPos pos = BlockPosArgumentType.getBlockPos(ctx, "coords");
                BlockEntity blockEntity = ctx.getSource().getWorld().getBlockEntity(pos);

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

                return builder.buildFuture();
            });

        modelBlock.then(CommandManager.literal("play_state")
            .then(coords.then(state.executes(WorldCommands::playModelBlockState))));

        modelBlock.then(CommandManager.literal("refresh")
            .then(CommandManager.argument("random_range", IntegerArgumentType.integer())
                .executes(WorldCommands::refreshModelBlocks)));

        return modelBlock;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildStructuresNode()
    {
        return CommandManager.literal("structures")
            .then(CommandManager.literal("save")
                .then(CommandManager.argument("name", StringArgumentType.word())
                    .then(CommandManager.argument("from", BlockPosArgumentType.blockPos())
                        .then(CommandManager.argument("to", BlockPosArgumentType.blockPos())
                            .executes(WorldCommands::saveStructure)))));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> buildBoomNode()
    {
        return CommandManager.literal("boom")
            .then(CommandManager.argument("pos", Vec3ArgumentType.vec3())
                .then(CommandManager.argument("radius", FloatArgumentType.floatArg(1F))
                    .then(CommandManager.argument("fire", BoolArgumentType.bool())
                        .executes(WorldCommands::createExplosion))));
    }

    private static int playModelBlockState(CommandContext<ServerCommandSource> ctx)
    {
        BlockPos pos = BlockPosArgumentType.getBlockPos(ctx, "coords");
        String animationState = StringArgumentType.getString(ctx, "state");
        BlockEntity blockEntity = ctx.getSource().getWorld().getBlockEntity(pos);

        if (blockEntity instanceof ModelBlockEntity)
        {
            for (ServerPlayerEntity player : ctx.getSource().getWorld().getPlayers())
            {
                if (player.getBlockPos().getSquaredDistance(pos) <= Math.pow(BBSSettings.modelBlockAnimationStateDistance.get(), 2))
                {
                    ServerNetwork.sendModelBlockState(player, pos, animationState);
                }
            }

            return 1;
        }

        return 0;
    }

    private static int refreshModelBlocks(CommandContext<ServerCommandSource> ctx)
    {
        int range = IntegerArgumentType.getInteger(ctx, "random_range");

        for (ServerPlayerEntity player : ctx.getSource().getServer().getPlayerManager().getPlayerList())
        {
            ServerNetwork.sendReloadModelBlocks(player, range);
        }

        return 1;
    }

    private static int saveStructure(CommandContext<ServerCommandSource> source)
    {
        String name = StringArgumentType.getString(source, "name");
        BlockPos from = BlockPosArgumentType.getBlockPos(source, "from");
        BlockPos to = BlockPosArgumentType.getBlockPos(source, "to");

        ServerWorld world = source.getSource().getWorld();
        StructureTemplateManager structureTemplateManager = world.getStructureTemplateManager();
        StructureTemplate structureTemplate;

        try
        {
            structureTemplate = structureTemplateManager.getTemplateOrBlank(Identifier.of(name));
        }
        catch (InvalidIdentifierException e)
        {
            return 0;
        }

        BlockPos min = new BlockPos(Math.min(from.getX(), to.getX()), Math.min(from.getY(), to.getY()), Math.min(from.getZ(), to.getZ()));
        BlockPos max = new BlockPos(Math.max(from.getX(), to.getX()), Math.max(from.getY(), to.getY()), Math.max(from.getZ(), to.getZ()));
        BlockPos size = max.subtract(min).add(1, 1, 1);

        structureTemplate.saveFromWorld(world, min, size, true, List.of(Blocks.STRUCTURE_VOID));

        try
        {
            if (structureTemplateManager.saveTemplate(Identifier.of(name)))
            {
                return 1;
            }
        }
        catch (InvalidIdentifierException e)
        {}

        return 0;
    }

    private static int createExplosion(CommandContext<ServerCommandSource> ctx)
    {
        ServerCommandSource source = ctx.getSource();
        Vec3d pos = Vec3ArgumentType.getVec3(ctx, "pos");
        float radius = FloatArgumentType.getFloat(ctx, "radius");
        boolean fire = BoolArgumentType.getBool(ctx, "fire");

        source.getWorld().createExplosion(null, pos.x, pos.y, pos.z, radius, fire, World.ExplosionSourceType.BLOCK);

        return 1;
    }

    private WorldCommands()
    {}
}
