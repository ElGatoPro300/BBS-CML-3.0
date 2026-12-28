package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * StructureRenderData
 *
 * Parsed structure template holding dimensions, palettes, non-air block states,
 * block entity tags, decorative entity entries, and cached block/sky lighting.
 */
public class StructureRenderData
{
    public final String id;
    public final Vec3i size;

    private final Map<BlockPos, BlockState> blocks;
    private final Map<BlockPos, NbtCompound> blockEntities;
    private final List<EntityEntry> entities;
    private final List<BlockState[]> palettes;
    private final Map<BlockPos, Integer> stateIndices;

    private StructureLighting lighting;
    private StructureLighting occludedLighting;

    public record EntityEntry(Vec3d pos, NbtCompound nbt)
    {}

    private StructureRenderData(
        String id,
        Vec3i size,
        Map<BlockPos, BlockState> blocks,
        Map<BlockPos, NbtCompound> blockEntities,
        List<EntityEntry> entities,
        List<BlockState[]> palettes,
        Map<BlockPos, Integer> stateIndices
    )
    {
        this.id = id;
        this.size = size;
        this.blocks = Collections.unmodifiableMap(blocks);
        this.blockEntities = Collections.unmodifiableMap(blockEntities);
        this.entities = Collections.unmodifiableList(entities);
        this.palettes = Collections.unmodifiableList(palettes);
        this.stateIndices = stateIndices == null ? Map.of() : Collections.unmodifiableMap(stateIndices);
    }

    public static StructureRenderData create(String id, Vec3i size, Map<BlockPos, BlockState> blocks, Map<BlockPos, NbtCompound> entities)
    {
        return createWithEntities(id, size, blocks, entities, List.of());
    }

    public static StructureRenderData createWithEntities(
        String id,
        Vec3i size,
        Map<BlockPos, BlockState> blocks,
        Map<BlockPos, NbtCompound> blockEntities,
        List<EntityEntry> decorEntities
    )
    {
        Map<BlockPos, BlockState> blockCopy = new LinkedHashMap<>();
        Map<BlockPos, NbtCompound> entityCopy = new LinkedHashMap<>();

        blocks.forEach((pos, state) -> blockCopy.put(pos.toImmutable(), state));
        blockEntities.forEach((pos, nbt) -> entityCopy.put(pos.toImmutable(), nbt.copy()));

        return new StructureRenderData(
            id,
            new Vec3i(size.getX(), size.getY(), size.getZ()),
            blockCopy,
            entityCopy,
            new ArrayList<>(decorEntities),
            List.of(),
            null
        );
    }

    public Map<BlockPos, BlockState> getBlocks()
    {
        return this.blocks;
    }

    public Map<BlockPos, NbtCompound> getBlockEntities()
    {
        return this.blockEntities;
    }

    public List<EntityEntry> getEntities()
    {
        return this.entities;
    }

    public int getPaletteCount()
    {
        return Math.max(1, this.palettes.size());
    }

    public int getBlockCount()
    {
        return this.blocks.size();
    }

    public StructureLighting getLighting()
    {
        return this.getLighting(false);
    }

    public StructureLighting getLighting(boolean skyOcclusion)
    {
        if (skyOcclusion)
        {
            if (this.occludedLighting == null)
            {
                this.occludedLighting = StructureLighting.compute(this, true);
            }

            return this.occludedLighting;
        }

        if (this.lighting == null)
        {
            this.lighting = StructureLighting.compute(this, false);
        }

        return this.lighting;
    }

    public BlockState getBlockState(BlockPos pos)
    {
        BlockState state = this.blocks.get(pos);

        return state == null ? Blocks.AIR.getDefaultState() : state;
    }

    public boolean isEmpty()
    {
        return this.blocks.isEmpty();
    }

    /**
     * Derives a view with the requested palette index and/or non-destructive block overrides.
     * Returns {@code this} when no changes are required.
     */
    public StructureRenderData withVariant(int paletteIndex, String overrideSpec)
    {
        int clampedPalette = this.palettes.isEmpty() ? 0 : Math.max(0, Math.min(paletteIndex, this.palettes.size() - 1));
        StructurePaletteOverrides overrides = StructurePaletteOverrides.parse(overrideSpec);

        if (clampedPalette == 0 && overrides.isEmpty())
        {
            return this;
        }

        Map<BlockPos, BlockState> remapped = new LinkedHashMap<>(this.blocks.size());

        if (clampedPalette > 0 && !this.palettes.isEmpty() && !this.stateIndices.isEmpty())
        {
            BlockState[] palette = this.palettes.get(clampedPalette);

            for (Map.Entry<BlockPos, BlockState> entry : this.blocks.entrySet())
            {
                BlockPos pos = entry.getKey();
                Integer idx = this.stateIndices.get(pos);
                BlockState source = idx != null && idx >= 0 && idx < palette.length
                    ? palette[idx]
                    : entry.getValue();
                BlockState state = overrides.apply(source);

                if (!isHiddenTechnicalBlock(state))
                {
                    remapped.put(pos, state);
                }
            }
        }
        else
        {
            for (Map.Entry<BlockPos, BlockState> entry : this.blocks.entrySet())
            {
                BlockState state = overrides.apply(entry.getValue());

                if (!isHiddenTechnicalBlock(state))
                {
                    remapped.put(entry.getKey(), state);
                }
            }
        }

        return new StructureRenderData(this.id, this.size, remapped, this.blockEntities, this.entities, this.palettes, this.stateIndices);
    }

    /** The copies of a layout as one structure, so the faces between them are not drawn. */
    public StructureRenderData repeated(BlockGridLayout layout)
    {
        if (!layout.isRepeated())
        {
            return this;
        }

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Map<BlockPos, NbtCompound> blockEntities = new LinkedHashMap<>();
        List<EntityEntry> entities = new ArrayList<>();

        for (int y = 0; y < layout.repeatY; y++)
        {
            for (int z = 0; z < layout.repeatZ; z++)
            {
                for (int x = 0; x < layout.repeatX; x++)
                {
                    BlockPos offset = new BlockPos(x * this.size.getX(), y * this.size.getY(), z * this.size.getZ());

                    this.blocks.forEach((pos, state) -> blocks.put(pos.add(offset), state));
                    this.blockEntities.forEach((pos, nbt) -> blockEntities.put(pos.add(offset), nbt));
                    this.entities.forEach((entry) -> entities.add(new EntityEntry(entry.pos().add(offset.getX(), offset.getY(), offset.getZ()), entry.nbt())));
                }
            }
        }

        Vec3i size = new Vec3i(this.size.getX() * layout.repeatX, this.size.getY() * layout.repeatY, this.size.getZ() * layout.repeatZ);

        return new StructureRenderData(this.id, size, blocks, blockEntities, entities, List.of(), null);
    }

    /** The same without the blocks of some places. */
    public StructureRenderData without(Set<StructureHidden.Cell> hidden)
    {
        if (hidden.isEmpty())
        {
            return this;
        }

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>(this.blocks);
        Map<BlockPos, NbtCompound> blockEntities = new LinkedHashMap<>(this.blockEntities);

        for (StructureHidden.Cell cell : hidden)
        {
            BlockPos pos = new BlockPos(cell.x(), cell.y(), cell.z());

            blocks.remove(pos);
            blockEntities.remove(pos);
        }

        return new StructureRenderData(this.id, this.size, blocks, blockEntities, this.entities, this.palettes, this.stateIndices);
    }

    /**
     * Derives a sliced view keeping only blocks accepted by {@code filter}, so re-baking
     * exposes properly shaded faces along the cut boundary while still culling interior faces.
     */
    public StructureRenderData filtered(StructureFilter filter)
    {
        if (filter == null || !filter.isActive())
        {
            return this;
        }

        if (filter.isEmpty())
        {
            return new StructureRenderData(this.id, this.size, Map.of(), this.blockEntities, this.entities, this.palettes, this.stateIndices);
        }

        Map<BlockPos, BlockState> visible = new LinkedHashMap<>();
        int total = this.blocks.size();
        int index = 0;

        for (Map.Entry<BlockPos, BlockState> entry : this.blocks.entrySet())
        {
            BlockPos pos = entry.getKey();

            if (filter.testBlock(pos.getX(), pos.getY(), pos.getZ(), index, total))
            {
                visible.put(pos, entry.getValue());
            }

            index += 1;
        }

        StructureRenderData sliced = new StructureRenderData(this.id, this.size, visible, this.blockEntities, this.entities, this.palettes, this.stateIndices);

        /* Reuse full-structure lighting when already computed so slice steps stay fast. */
        sliced.lighting = this.lighting;
        sliced.occludedLighting = this.occludedLighting;

        return sliced;
    }

    public static StructureRenderData parse(String id, NbtCompound root)
    {
        NbtList sizeList = root.getList("size", NbtElement.INT_TYPE);
        Vec3i size = sizeList.size() >= 3
            ? new Vec3i(sizeList.getInt(0), sizeList.getInt(1), sizeList.getInt(2))
            : new Vec3i(1, 1, 1);

        List<BlockState[]> palettes = parsePalettes(root);
        BlockState[] primaryPalette = palettes.isEmpty() ? new BlockState[0] : palettes.get(0);

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Map<BlockPos, Integer> stateIndices = new LinkedHashMap<>();
        Map<BlockPos, NbtCompound> blockEntities = new LinkedHashMap<>();
        NbtList blocksNbt = root.getList("blocks", NbtElement.COMPOUND_TYPE);

        for (int i = 0; i < blocksNbt.size(); i++)
        {
            NbtCompound block = blocksNbt.getCompound(i);
            int stateIndex = block.getInt("state");

            if (stateIndex < 0 || stateIndex >= primaryPalette.length)
            {
                continue;
            }

            NbtList posList = block.getList("pos", NbtElement.INT_TYPE);

            if (posList.size() < 3)
            {
                continue;
            }

            BlockPos pos = new BlockPos(posList.getInt(0), posList.getInt(1), posList.getInt(2));
            BlockState state = primaryPalette[stateIndex];
            boolean jigsaw = state.isOf(Blocks.JIGSAW);

            if (jigsaw)
            {
                state = resolveJigsawState(block);
            }
            else if (palettes.size() > 1 && !isHiddenTechnicalBlock(state))
            {
                stateIndices.put(pos, stateIndex);
            }

            if (isHiddenTechnicalBlock(state))
            {
                continue;
            }

            blocks.put(pos, state);

            if (!jigsaw && block.contains("nbt", NbtElement.COMPOUND_TYPE))
            {
                blockEntities.put(pos, block.getCompound("nbt"));
            }
        }

        List<EntityEntry> decorEntities = parseEntities(root);

        return new StructureRenderData(id, size, blocks, blockEntities, decorEntities, palettes, stateIndices);
    }

    public static boolean isHiddenTechnicalBlock(BlockState state)
    {
        return state == null
            || state.isAir()
            || state.isOf(Blocks.STRUCTURE_VOID)
            || state.isOf(Blocks.STRUCTURE_BLOCK)
            || state.isOf(Blocks.JIGSAW);
    }

    private static BlockState resolveJigsawState(NbtCompound block)
    {
        if (!block.contains("nbt", NbtElement.COMPOUND_TYPE))
        {
            return Blocks.AIR.getDefaultState();
        }

        String finalState = block.getCompound("nbt").getString("final_state");
        BlockState resolved = StructurePaletteOverrides.parseState(finalState);

        return resolved == null ? Blocks.AIR.getDefaultState() : resolved;
    }

    private static List<BlockState[]> parsePalettes(NbtCompound root)
    {
        List<BlockState[]> result = new ArrayList<>();

        if (root.contains("palette", NbtElement.LIST_TYPE))
        {
            result.add(readPalette(root.getList("palette", NbtElement.COMPOUND_TYPE)));
        }
        else if (root.contains("palettes", NbtElement.LIST_TYPE))
        {
            NbtList palettesNbt = root.getList("palettes", NbtElement.LIST_TYPE);

            for (int i = 0; i < palettesNbt.size(); i++)
            {
                result.add(readPalette(palettesNbt.getList(i)));
            }
        }

        return result;
    }

    private static BlockState[] readPalette(NbtList paletteNbt)
    {
        BlockState[] palette = new BlockState[paletteNbt.size()];

        for (int i = 0; i < palette.length; i++)
        {
            palette[i] = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), paletteNbt.getCompound(i));
        }

        return palette;
    }

    private static List<EntityEntry> parseEntities(NbtCompound root)
    {
        if (!root.contains("entities", NbtElement.LIST_TYPE))
        {
            return List.of();
        }

        NbtList list = root.getList("entities", NbtElement.COMPOUND_TYPE);
        List<EntityEntry> result = new ArrayList<>(list.size());

        for (int i = 0; i < list.size(); i++)
        {
            NbtCompound entry = list.getCompound(i);
            NbtList posList = entry.getList("pos", NbtElement.DOUBLE_TYPE);

            if (posList.size() < 3 || !entry.contains("nbt", NbtElement.COMPOUND_TYPE))
            {
                continue;
            }

            Vec3d pos = new Vec3d(posList.getDouble(0), posList.getDouble(1), posList.getDouble(2));

            result.add(new EntityEntry(pos, entry.getCompound("nbt").copy()));
        }

        return result;
    }
}
