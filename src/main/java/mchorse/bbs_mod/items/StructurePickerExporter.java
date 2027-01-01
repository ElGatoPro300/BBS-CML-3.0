package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.StructureForm;
import mchorse.bbs_mod.platform.BlockEntities;
import mchorse.bbs_mod.platform.NbtFiles;
import mchorse.bbs_mod.platform.Structures;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/** What the structure picker does to the world, on the server: saves blocks as a structure, puts it in a model block, and breaks them. */
public final class StructurePickerExporter
{
    private static final String NAMESPACE = "minecraft";

    /** A block of the world as it was, with the data of its block entity, to put it back. */
    public record BlockSnapshot(BlockPos pos, BlockState state, CompoundTag nbt)
    {}

    private StructurePickerExporter()
    {}

    public static BlockSnapshot capture(ServerLevel world, BlockPos pos)
    {
        BlockPos fixed = pos.immutable();
        BlockEntity entity = world.getBlockEntity(fixed);

        return new BlockSnapshot(fixed, world.getBlockState(fixed), entity == null ? null : BlockEntities.save(entity, world.registryAccess()));
    }

    /** The blocks as they are, but not the model blocks, which breaking leaves alone. */
    public static List<BlockSnapshot> capture(ServerLevel world, Collection<BlockPos> blocks)
    {
        List<BlockSnapshot> snapshots = new ArrayList<>();

        for (BlockPos pos : blocks)
        {
            if (!world.getBlockState(pos).is(BBSMod.MODEL_BLOCK))
            {
                snapshots.add(capture(world, pos));
            }
        }

        return snapshots;
    }

    public static void restore(ServerLevel world, Collection<BlockSnapshot> snapshots)
    {
        for (BlockSnapshot snapshot : snapshots)
        {
            world.setBlock(snapshot.pos(), snapshot.state(), 3);

            if (snapshot.nbt() != null)
            {
                BlockEntity entity = BlockEntities.load(snapshot.pos(), snapshot.state(), snapshot.nbt(), world.registryAccess());

                if (entity != null)
                {
                    world.setBlockEntity(entity);
                }
            }
        }
    }

    /** Saves only the blocks given as a structure of the world and returns its id, or null when it could not be saved. */
    public static String export(ServerLevel world, Collection<BlockPos> blocks)
    {
        if (blocks.isEmpty())
        {
            return null;
        }

        BlockPos min = null;
        BlockPos max = null;

        for (BlockPos pos : blocks)
        {
            min = min == null ? pos : new BlockPos(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()), Math.min(min.getZ(), pos.getZ()));
            max = max == null ? pos : new BlockPos(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()), Math.max(max.getZ(), pos.getZ()));
        }

        StructureTemplate template = new StructureTemplate();
        CompoundTag nbt = new CompoundTag();

        Structures.capture(template, world, min, max.subtract(min).offset(1, 1, 1), false);
        template.save(nbt);
        keepBlocks(nbt, min, new HashSet<>(blocks));

        File folder = new File(new File(world.getServer().getWorldPath(LevelResource.GENERATED_DIR).toFile(), NAMESPACE), "structures");
        String name = "pick_" + System.currentTimeMillis();

        folder.mkdirs();

        try
        {
            NbtFiles.write(nbt, new File(folder, name + ".nbt").toPath());
        }
        catch (IOException e)
        {
            e.printStackTrace();

            return null;
        }

        return NAMESPACE + ":" + name;
    }

    /** The template writes every block of the volume: the ones that were not selected are taken out of its list. */
    private static void keepBlocks(CompoundTag nbt, BlockPos origin, Set<BlockPos> selected)
    {
        ListTag list = Tags.getList(nbt, "blocks", Tag.TAG_COMPOUND);
        Iterator<Tag> iterator = list.iterator();

        while (iterator.hasNext())
        {
            ListTag pos = Tags.getList((CompoundTag) iterator.next(), "pos", Tag.TAG_INT);

            if (!selected.contains(origin.offset(Tags.getInt(pos, 0), Tags.getInt(pos, 1), Tags.getInt(pos, 2))))
            {
                iterator.remove();
            }
        }
    }

    /** Puts a model block that shows the structure at the position, over whatever block is there. */
    public static boolean placeModelBlock(ServerLevel world, BlockPos pos, String structure)
    {
        StructureForm form = new StructureForm();

        form.structure.set(structure);
        form.solidHitbox.set(true);

        BlockState state = world.getBlockState(pos);

        if (!state.is(BBSMod.MODEL_BLOCK))
        {
            state = BBSMod.MODEL_BLOCK.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, world.getFluidState(pos).is(Fluids.WATER));

            if (!world.setBlock(pos, state, 3))
            {
                return false;
            }
        }

        BlockEntity blockEntity = world.getBlockEntity(pos);

        if (!(blockEntity instanceof ModelBlockEntity modelBlock))
        {
            return false;
        }

        modelBlock.getProperties().setForm(form);
        modelBlock.setChanged();
        world.sendBlockUpdated(pos, state, state, 3);

        return true;
    }

    /** Breaks the blocks without drops; model blocks stay, so the one just placed over the selection is not lost. */
    public static void removeBlocks(ServerLevel world, Collection<BlockPos> blocks)
    {
        for (BlockPos pos : blocks)
        {
            if (!world.getBlockState(pos).is(BBSMod.MODEL_BLOCK))
            {
                world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** The block whose centre is where a structure shows, so it lines up with the blocks it was taken from. */
    public static BlockPos getPlacementPos(BlockPos min, BlockPos max)
    {
        Vec3i size = max.subtract(min).offset(1, 1, 1);

        return new BlockPos(min.getX() + (size.getX() - 1) / 2, min.getY(), min.getZ() + (size.getZ() - 1) / 2);
    }
}
