package mchorse.bbs_mod.items;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.blocks.entities.ModelBlockEntity;
import mchorse.bbs_mod.forms.forms.StructureForm;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;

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
    public record BlockSnapshot(BlockPos pos, BlockState state, NbtCompound nbt)
    {}

    private StructurePickerExporter()
    {}

    public static BlockSnapshot capture(ServerWorld world, BlockPos pos)
    {
        BlockPos fixed = pos.toImmutable();
        BlockEntity entity = world.getBlockEntity(fixed);

        return new BlockSnapshot(fixed, world.getBlockState(fixed), entity == null ? null : entity.createNbtWithId(world.getRegistryManager()));
    }

    /** The blocks as they are, but not the model blocks, which breaking leaves alone. */
    public static List<BlockSnapshot> capture(ServerWorld world, Collection<BlockPos> blocks)
    {
        List<BlockSnapshot> snapshots = new ArrayList<>();

        for (BlockPos pos : blocks)
        {
            if (!world.getBlockState(pos).isOf(BBSMod.MODEL_BLOCK))
            {
                snapshots.add(capture(world, pos));
            }
        }

        return snapshots;
    }

    public static void restore(ServerWorld world, Collection<BlockSnapshot> snapshots)
    {
        for (BlockSnapshot snapshot : snapshots)
        {
            world.setBlockState(snapshot.pos(), snapshot.state(), 3);

            if (snapshot.nbt() != null)
            {
                BlockEntity entity = BlockEntity.createFromNbt(snapshot.pos(), snapshot.state(), snapshot.nbt(), world.getRegistryManager());

                if (entity != null)
                {
                    world.addBlockEntity(entity);
                }
            }
        }
    }

    /** Saves only the blocks given as a structure of the world and returns its id, or null when it could not be saved. */
    public static String export(ServerWorld world, Collection<BlockPos> blocks)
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
        NbtCompound nbt = new NbtCompound();

        template.saveFromWorld(world, min, max.subtract(min).add(1, 1, 1), false, Blocks.STRUCTURE_VOID);
        template.writeNbt(nbt);
        keepBlocks(nbt, min, new HashSet<>(blocks));

        File folder = new File(new File(world.getServer().getSavePath(WorldSavePath.GENERATED).toFile(), NAMESPACE), "structures");
        String name = "pick_" + System.currentTimeMillis();

        folder.mkdirs();

        try
        {
            NbtIo.writeCompressed(nbt, new File(folder, name + ".nbt").toPath());
        }
        catch (IOException e)
        {
            e.printStackTrace();

            return null;
        }

        return NAMESPACE + ":" + name;
    }

    /** The template writes every block of the volume: the ones that were not selected are taken out of its list. */
    private static void keepBlocks(NbtCompound nbt, BlockPos origin, Set<BlockPos> selected)
    {
        NbtList list = nbt.getList("blocks", NbtElement.COMPOUND_TYPE);
        Iterator<NbtElement> iterator = list.iterator();

        while (iterator.hasNext())
        {
            NbtList pos = ((NbtCompound) iterator.next()).getList("pos", NbtElement.INT_TYPE);

            if (!selected.contains(origin.add(pos.getInt(0), pos.getInt(1), pos.getInt(2))))
            {
                iterator.remove();
            }
        }
    }

    /** Puts a model block that shows the structure at the position, over whatever block is there. */
    public static boolean placeModelBlock(ServerWorld world, BlockPos pos, String structure)
    {
        StructureForm form = new StructureForm();

        form.structure.set(structure);
        form.solidHitbox.set(true);

        BlockState state = world.getBlockState(pos);

        if (!state.isOf(BBSMod.MODEL_BLOCK))
        {
            state = BBSMod.MODEL_BLOCK.getDefaultState().with(Properties.WATERLOGGED, world.getFluidState(pos).isOf(Fluids.WATER));

            if (!world.setBlockState(pos, state, 3))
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
        modelBlock.markDirty();
        world.updateListeners(pos, state, state, 3);

        return true;
    }

    /** Breaks the blocks without drops; model blocks stay, so the one just placed over the selection is not lost. */
    public static void removeBlocks(ServerWorld world, Collection<BlockPos> blocks)
    {
        for (BlockPos pos : blocks)
        {
            if (!world.getBlockState(pos).isOf(BBSMod.MODEL_BLOCK))
            {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
            }
        }
    }

    /** The block whose centre is where a structure shows, so it lines up with the blocks it was taken from. */
    public static BlockPos getPlacementPos(BlockPos min, BlockPos max)
    {
        Vec3i size = max.subtract(min).add(1, 1, 1);

        return new BlockPos(min.getX() + (size.getX() - 1) / 2, min.getY(), min.getZ() + (size.getZ() - 1) / 2);
    }
}
