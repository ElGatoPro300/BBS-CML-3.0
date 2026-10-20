package mchorse.bbs_mod.forms.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * StructureRenderData
 *
 * Parsed structure NBT holding the dimensions, non-air block states, and block entity tags.
 */
public class StructureRenderData
{
    public final String id;
    public final Vec3i size;

    private final Map<BlockPos, BlockState> blocks;
    private final Map<BlockPos, CompoundTag> blockEntities;

    private StructureLighting lighting;

    private StructureRenderData(String id, Vec3i size, Map<BlockPos, BlockState> blocks, Map<BlockPos, CompoundTag> blockEntities)
    {
        this.id = id;
        this.size = size;
        this.blocks = Collections.unmodifiableMap(blocks);
        this.blockEntities = Collections.unmodifiableMap(blockEntities);
    }

    public static StructureRenderData create(String id, Vec3i size, Map<BlockPos, BlockState> blocks, Map<BlockPos, CompoundTag> entities)
    {
        Map<BlockPos, BlockState> blockCopy = new LinkedHashMap<>();
        Map<BlockPos, CompoundTag> entityCopy = new LinkedHashMap<>();

        blocks.forEach((pos, state) -> blockCopy.put(pos.immutable(), state));
        entities.forEach((pos, nbt) -> entityCopy.put(pos.immutable(), nbt.copy()));

        return new StructureRenderData(id, new Vec3i(size.getX(), size.getY(), size.getZ()), blockCopy, entityCopy);
    }

    public Map<BlockPos, BlockState> getBlocks()
    {
        return this.blocks;
    }

    public Map<BlockPos, CompoundTag> getBlockEntities()
    {
        return this.blockEntities;
    }

    public StructureLighting getLighting()
    {
        if (this.lighting == null)
        {
            this.lighting = StructureLighting.compute(this);
        }

        return this.lighting;
    }

    public BlockState getBlockState(BlockPos pos)
    {
        BlockState state = this.blocks.get(pos);

        return state == null ? Blocks.AIR.defaultBlockState() : state;
    }

    public boolean isEmpty()
    {
        return this.blocks.isEmpty();
    }

    public static StructureRenderData parse(String id, CompoundTag nbt)
    {
        CompoundTag root = StructureNbt.upgrade(nbt);
        ListTag sizeList = root.getListOrEmpty("size");
        Vec3i size = new Vec3i(sizeList.getIntOr(0, 0), sizeList.getIntOr(1, 0), sizeList.getIntOr(2, 0));

        ListTag paletteNbt;

        if (root.contains("palette"))
        {
            paletteNbt = root.getListOrEmpty("palette");
        }
        else
        {
            ListTag palettes = root.getListOrEmpty("palettes");

            paletteNbt = !palettes.isEmpty() && palettes.get(0) instanceof ListTag list ? list : new ListTag();
        }

        BlockState[] palette = new BlockState[paletteNbt.size()];

        for (int i = 0; i < palette.length; i++)
        {
            palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, paletteNbt.getCompoundOrEmpty(i));
        }

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Map<BlockPos, CompoundTag> blockEntities = new LinkedHashMap<>();
        ListTag blocksNbt = root.getListOrEmpty("blocks");

        for (int i = 0; i < blocksNbt.size(); i++)
        {
            CompoundTag block = blocksNbt.getCompoundOrEmpty(i);
            int stateIndex = block.getIntOr("state", -1);

            if (stateIndex < 0 || stateIndex >= palette.length)
            {
                continue;
            }

            BlockState state = palette[stateIndex];

            if (state.isAir() || state.is(Blocks.STRUCTURE_VOID))
            {
                continue;
            }

            ListTag posList = block.getListOrEmpty("pos");
            BlockPos pos = new BlockPos(posList.getIntOr(0, 0), posList.getIntOr(1, 0), posList.getIntOr(2, 0));

            blocks.put(pos, state);

            if (block.contains("nbt"))
            {
                blockEntities.put(pos, block.getCompoundOrEmpty("nbt"));
            }
        }

        return new StructureRenderData(id, size, blocks, blockEntities);
    }
}
