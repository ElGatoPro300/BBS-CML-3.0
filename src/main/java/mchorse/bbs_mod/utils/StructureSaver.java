package mchorse.bbs_mod.utils;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.utils.resources.StructureIds;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.File;
import java.util.List;

/**
 * StructureSaver
 *
 * Saves regions of the Minecraft world out as structure NBT templates into
 * BBS's `structures` assets folder, or clears regions in the world.
 */
public class StructureSaver
{
    public static final String ASSETS_FOLDER = StructureIds.FOLDER;

    public static boolean save(ServerLevel world, String path, BlockPos from, BlockPos to)
    {
        File folder = BBSMod.getAssetsPath(ASSETS_FOLDER);
        File file = new File(folder, path + ".nbt");

        if (!file.toPath().normalize().startsWith(folder.toPath().normalize()))
        {
            return false;
        }

        try
        {
            StructureTemplate template = new StructureTemplate();
            CompoundTag nbt = new CompoundTag();

            template.fillFromWorld(world, min(from, to), size(from, to), true, List.of(Blocks.STRUCTURE_VOID));
            template.save(nbt);

            NbtUtils.addCurrentDataVersion(nbt);

            file.getParentFile().mkdirs();
            NbtIo.writeCompressed(nbt, file.toPath());

            return true;
        }
        catch (Exception e)
        {
            e.printStackTrace();

            return false;
        }
    }

    private static BlockPos min(BlockPos from, BlockPos to)
    {
        return new BlockPos(
            Math.min(from.getX(), to.getX()),
            Math.min(from.getY(), to.getY()),
            Math.min(from.getZ(), to.getZ())
        );
    }

    private static BlockPos size(BlockPos from, BlockPos to)
    {
        BlockPos min = min(from, to);
        BlockPos max = new BlockPos(
            Math.max(from.getX(), to.getX()),
            Math.max(from.getY(), to.getY()),
            Math.max(from.getZ(), to.getZ())
        );

        return max.subtract(min).offset(1, 1, 1);
    }

    public static int clear(ServerLevel world, BlockPos from, BlockPos to)
    {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        int cleared = 0;

        int minX = Math.min(from.getX(), to.getX());
        int minY = Math.min(from.getY(), to.getY());
        int minZ = Math.min(from.getZ(), to.getZ());
        int maxX = Math.max(from.getX(), to.getX());
        int maxY = Math.max(from.getY(), to.getY());
        int maxZ = Math.max(from.getZ(), to.getZ());

        for (int y = maxY; y >= minY; y--)
        {
            for (int x = minX; x <= maxX; x++)
            {
                for (int z = minZ; z <= maxZ; z++)
                {
                    pos.set(x, y, z);

                    if (world.getBlockState(pos).isAir())
                    {
                        continue;
                    }

                    BlockEntity blockEntity = world.getBlockEntity(pos);

                    if (blockEntity instanceof Container inventory)
                    {
                        inventory.clearContent();
                    }

                    world.setBlock(pos, air, flags);
                    cleared += 1;
                }
            }
        }

        return cleared;
    }
}
