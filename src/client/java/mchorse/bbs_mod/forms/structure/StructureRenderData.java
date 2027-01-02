package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.platform.GameRegistries;
import mchorse.bbs_mod.platform.Tags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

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
    private final Map<BlockPos, CompoundTag> blockEntities;
    private final List<EntityEntry> entities;
    private final List<BlockState[]> palettes;
    private final Map<BlockPos, Integer> stateIndices;

    private StructureLighting lighting;
    private StructureLighting occludedLighting;

    public record EntityEntry(Vec3 pos, CompoundTag nbt)
    {}

    private StructureRenderData(
        String id,
        Vec3i size,
        Map<BlockPos, BlockState> blocks,
        Map<BlockPos, CompoundTag> blockEntities,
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

    public static StructureRenderData create(String id, Vec3i size, Map<BlockPos, BlockState> blocks, Map<BlockPos, CompoundTag> entities)
    {
        return createWithEntities(id, size, blocks, entities, List.of());
    }

    public static StructureRenderData createWithEntities(
        String id,
        Vec3i size,
        Map<BlockPos, BlockState> blocks,
        Map<BlockPos, CompoundTag> blockEntities,
        List<EntityEntry> decorEntities
    )
    {
        Map<BlockPos, BlockState> blockCopy = new LinkedHashMap<>();
        Map<BlockPos, CompoundTag> entityCopy = new LinkedHashMap<>();

        blocks.forEach((pos, state) -> blockCopy.put(pos.immutable(), state));
        blockEntities.forEach((pos, nbt) -> entityCopy.put(pos.immutable(), nbt.copy()));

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

    public Map<BlockPos, CompoundTag> getBlockEntities()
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

        return state == null ? Blocks.AIR.defaultBlockState() : state;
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
        Map<BlockPos, CompoundTag> blockEntities = new LinkedHashMap<>();
        List<EntityEntry> entities = new ArrayList<>();

        for (int y = 0; y < layout.repeatY; y++)
        {
            for (int z = 0; z < layout.repeatZ; z++)
            {
                for (int x = 0; x < layout.repeatX; x++)
                {
                    BlockPos offset = new BlockPos(x * this.size.getX(), y * this.size.getY(), z * this.size.getZ());

                    this.blocks.forEach((pos, state) -> blocks.put(pos.offset(offset), state));
                    this.blockEntities.forEach((pos, nbt) -> blockEntities.put(pos.offset(offset), nbt));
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
        Map<BlockPos, CompoundTag> blockEntities = new LinkedHashMap<>(this.blockEntities);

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

    public static StructureRenderData parse(String id, CompoundTag nbt)
    {
        CompoundTag root = StructureNbt.upgrade(nbt);
        ListTag sizeList = Tags.getList(root, "size", Tag.TAG_INT);
        Vec3i size = sizeList.size() >= 3
            ? new Vec3i(Tags.getInt(sizeList, 0), Tags.getInt(sizeList, 1), Tags.getInt(sizeList, 2))
            : new Vec3i(1, 1, 1);

        List<BlockState[]> palettes = parsePalettes(root);
        BlockState[] primaryPalette = palettes.isEmpty() ? new BlockState[0] : palettes.get(0);

        Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        Map<BlockPos, Integer> stateIndices = new LinkedHashMap<>();
        Map<BlockPos, CompoundTag> blockEntities = new LinkedHashMap<>();
        ListTag blocksNbt = Tags.getList(root, "blocks", Tag.TAG_COMPOUND);

        for (int i = 0; i < blocksNbt.size(); i++)
        {
            CompoundTag block = Tags.getCompound(blocksNbt, i);
            int stateIndex = Tags.getInt(block, "state");

            if (stateIndex < 0 || stateIndex >= primaryPalette.length)
            {
                continue;
            }

            ListTag posList = Tags.getList(block, "pos", Tag.TAG_INT);

            if (posList.size() < 3)
            {
                continue;
            }

            BlockPos pos = new BlockPos(Tags.getInt(posList, 0), Tags.getInt(posList, 1), Tags.getInt(posList, 2));
            BlockState state = primaryPalette[stateIndex];
            boolean jigsaw = state.is(Blocks.JIGSAW);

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

            if (!jigsaw && Tags.has(block, "nbt", Tag.TAG_COMPOUND))
            {
                blockEntities.put(pos, Tags.getCompound(block, "nbt"));
            }
        }

        List<EntityEntry> decorEntities = parseEntities(root);

        return new StructureRenderData(id, size, blocks, blockEntities, decorEntities, palettes, stateIndices);
    }

    public static boolean isHiddenTechnicalBlock(BlockState state)
    {
        return state == null
            || state.isAir()
            || state.is(Blocks.STRUCTURE_VOID)
            || state.is(Blocks.STRUCTURE_BLOCK)
            || state.is(Blocks.JIGSAW);
    }

    private static BlockState resolveJigsawState(CompoundTag block)
    {
        if (!Tags.has(block, "nbt", Tag.TAG_COMPOUND))
        {
            return Blocks.AIR.defaultBlockState();
        }

        String finalState = Tags.getString(Tags.getCompound(block, "nbt"), "final_state");
        BlockState resolved = StructurePaletteOverrides.parseState(finalState);

        return resolved == null ? Blocks.AIR.defaultBlockState() : resolved;
    }

    private static List<BlockState[]> parsePalettes(CompoundTag root)
    {
        List<BlockState[]> result = new ArrayList<>();

        if (Tags.has(root, "palette", Tag.TAG_LIST))
        {
            result.add(readPalette(Tags.getList(root, "palette", Tag.TAG_COMPOUND)));
        }
        else if (Tags.has(root, "palettes", Tag.TAG_LIST))
        {
            ListTag palettesNbt = Tags.getList(root, "palettes", Tag.TAG_LIST);

            for (int i = 0; i < palettesNbt.size(); i++)
            {
                result.add(readPalette(Tags.getList(palettesNbt, i)));
            }
        }

        return result;
    }

    private static BlockState[] readPalette(ListTag paletteNbt)
    {
        BlockState[] palette = new BlockState[paletteNbt.size()];

        for (int i = 0; i < palette.length; i++)
        {
            palette[i] = NbtUtils.readBlockState(GameRegistries.blocks(), Tags.getCompound(paletteNbt, i));
        }

        return palette;
    }

    private static List<EntityEntry> parseEntities(CompoundTag root)
    {
        if (!Tags.has(root, "entities", Tag.TAG_LIST))
        {
            return List.of();
        }

        ListTag list = Tags.getList(root, "entities", Tag.TAG_COMPOUND);
        List<EntityEntry> result = new ArrayList<>(list.size());

        for (int i = 0; i < list.size(); i++)
        {
            CompoundTag entry = Tags.getCompound(list, i);
            ListTag posList = Tags.getList(entry, "pos", Tag.TAG_DOUBLE);

            if (posList.size() < 3 || !Tags.has(entry, "nbt", Tag.TAG_COMPOUND))
            {
                continue;
            }

            Vec3 pos = new Vec3(Tags.getDouble(posList, 0), Tags.getDouble(posList, 1), Tags.getDouble(posList, 2));

            result.add(new EntityEntry(pos, Tags.getCompound(entry, "nbt").copy()));
        }

        return result;
    }
}
