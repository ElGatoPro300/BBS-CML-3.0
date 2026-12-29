package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StructureSaver;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * StructureCollisionData
 *
 * Cached structure-local collision boxes (centered around structure base pivot).
 * Full cubes are greedy-meshed and queried through a spatial grid so large structures stay fast.
 */
public final class StructureCollisionData
{
    private static final Map<String, StructureCollisionData> CACHE = new ConcurrentHashMap<>();
    private static final int CELL = 4;
    private static final ThreadLocal<BitSet> QUERY_SEEN = ThreadLocal.withInitial(BitSet::new);

    public final List<AABB> localBoxes;
    public final AABB localBounds;
    private final Vec3i size;
    private final Map<Long, int[]> spatialGrid;

    private StructureCollisionData(Vec3i size, List<AABB> localBoxes, AABB localBounds, Map<Long, int[]> spatialGrid)
    {
        this.size = size;
        this.localBoxes = List.copyOf(localBoxes);
        this.localBounds = localBounds;
        this.spatialGrid = spatialGrid;
    }

    public static StructureCollisionData get(String structurePath)
    {
        if (structurePath == null || structurePath.isEmpty())
        {
            return null;
        }

        return CACHE.computeIfAbsent(structurePath, StructureCollisionData::build);
    }

    public static void invalidate(String structurePath)
    {
        if (structurePath != null)
        {
            CACHE.remove(structurePath);
        }
    }

    public static void clearCache()
    {
        CACHE.clear();
    }

    /** Where the boxes of all the copies of a layout are. */
    public AABB getBounds(BlockGridLayout layout)
    {
        double x = (layout.repeatX - 1) * this.size.getX() / 2D;
        double z = (layout.repeatZ - 1) * this.size.getZ() / 2D;
        AABB bounds = this.localBounds;

        return new AABB(bounds.minX - x, bounds.minY, bounds.minZ - z, bounds.maxX + x, bounds.maxY + (layout.repeatY - 1) * this.size.getY(), bounds.maxZ + z);
    }

    /** The same as {@link #forEachOverlapping(AABB, Consumer)} for the boxes of all the copies of a layout. */
    public void forEachOverlapping(AABB localQuery, BlockGridLayout layout, Consumer<AABB> consumer)
    {
        for (int y = 0; y < layout.repeatY; y++)
        {
            for (int z = 0; z < layout.repeatZ; z++)
            {
                for (int x = 0; x < layout.repeatX; x++)
                {
                    double offsetX = (x - (layout.repeatX - 1) / 2D) * this.size.getX();
                    double offsetY = y * this.size.getY();
                    double offsetZ = (z - (layout.repeatZ - 1) / 2D) * this.size.getZ();

                    this.forEachOverlapping(localQuery.move(-offsetX, -offsetY, -offsetZ), (box) -> consumer.accept(box.move(offsetX, offsetY, offsetZ)));
                }
            }
        }
    }

    /**
     * Invoke {@code consumer} for every local box whose AABB intersects {@code localQuery}.
     * Uses a coarse spatial grid so large structures only touch nearby cells.
     */
    public void forEachOverlapping(AABB localQuery, Consumer<AABB> consumer)
    {
        if (this.localBoxes.isEmpty() || !this.localBounds.intersects(localQuery))
        {
            return;
        }

        if (this.spatialGrid.isEmpty() || this.localBoxes.size() <= 24)
        {
            for (AABB local : this.localBoxes)
            {
                if (local.intersects(localQuery))
                {
                    consumer.accept(local);
                }
            }

            return;
        }

        int minCX = floorDiv(localQuery.minX, CELL);
        int minCY = floorDiv(localQuery.minY, CELL);
        int minCZ = floorDiv(localQuery.minZ, CELL);
        int maxCX = floorDiv(localQuery.maxX, CELL);
        int maxCY = floorDiv(localQuery.maxY, CELL);
        int maxCZ = floorDiv(localQuery.maxZ, CELL);
        BitSet seen = QUERY_SEEN.get();

        seen.clear();

        for (int cy = minCY; cy <= maxCY; cy++)
        {
            for (int cz = minCZ; cz <= maxCZ; cz++)
            {
                for (int cx = minCX; cx <= maxCX; cx++)
                {
                    int[] indices = this.spatialGrid.get(packCell(cx, cy, cz));

                    if (indices == null)
                    {
                        continue;
                    }

                    for (int index : indices)
                    {
                        if (seen.get(index))
                        {
                            continue;
                        }

                        seen.set(index);
                        AABB local = this.localBoxes.get(index);

                        if (local.intersects(localQuery))
                        {
                            consumer.accept(local);
                        }
                    }
                }
            }
        }
    }

    private static StructureCollisionData build(String path)
    {
        CompoundTag root = readStructureNbt(path);

        if (root == null || !root.contains("blocks"))
        {
            return empty();
        }

        root = StructureNbt.upgrade(root);

        ListTag sizeList = root.getListOrEmpty("size");
        Vec3i size = sizeList.size() >= 3
            ? new Vec3i(sizeList.getInt(0).orElse(0), sizeList.getInt(1).orElse(0), sizeList.getInt(2).orElse(0))
            : new Vec3i(1, 1, 1);

        ListTag paletteNbt;

        if (root.contains("palette"))
        {
            paletteNbt = root.getListOrEmpty("palette");
        }
        else if (root.contains("palettes"))
        {
            ListTag palettes = root.getListOrEmpty("palettes");

            paletteNbt = palettes.isEmpty() ? new ListTag() : palettes.getList(0).orElseGet(ListTag::new);
        }
        else
        {
            return empty();
        }

        BlockState[] palette = new BlockState[paletteNbt.size()];

        for (int i = 0; i < palette.length; i++)
        {
            palette[i] = NbtUtils.readBlockState(BuiltInRegistries.BLOCK, paletteNbt.getCompound(i).orElseGet(CompoundTag::new));
        }

        Set<Long> fullCubes = new HashSet<>();
        List<BlockPos> partialPos = new ArrayList<>();
        List<BlockState> partialStates = new ArrayList<>();
        ListTag blocks = root.getListOrEmpty("blocks");
        boolean hasAny = false;

        for (int i = 0; i < blocks.size(); i++)
        {
            CompoundTag entry = blocks.getCompound(i).orElseGet(CompoundTag::new);
            int stateIndex = entry.getInt("state").orElse(0);

            if (stateIndex < 0 || stateIndex >= palette.length)
            {
                continue;
            }

            BlockState state = palette[stateIndex];

            if (state == null || state.isAir() || state.is(Blocks.STRUCTURE_VOID))
            {
                continue;
            }

            ListTag posList = entry.getListOrEmpty("pos");

            if (posList.size() < 3)
            {
                continue;
            }

            BlockPos pos = new BlockPos(posList.getInt(0).orElse(0), posList.getInt(1).orElse(0), posList.getInt(2).orElse(0));

            hasAny = true;

            VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);

            if (shape.isEmpty())
            {
                continue;
            }

            if (isFullBlockCube(shape))
            {
                fullCubes.add(packBlock(pos.getX(), pos.getY(), pos.getZ()));
            }
            else
            {
                partialPos.add(pos);
                partialStates.add(state);
            }
        }

        if (!hasAny || (fullCubes.isEmpty() && partialPos.isEmpty()))
        {
            return empty();
        }

        /* Pivot matches StructureFormRenderer.getOffset (-size.getX() / 2F, 0F, -size.getZ() / 2F) */
        float pivotX = size.getX() / 2F;
        float pivotY = 0F;
        float pivotZ = size.getZ() / 2F;

        List<AABB> boxes = new ArrayList<>();
        double boundsMinX = Double.POSITIVE_INFINITY;
        double boundsMinY = Double.POSITIVE_INFINITY;
        double boundsMinZ = Double.POSITIVE_INFINITY;
        double boundsMaxX = Double.NEGATIVE_INFINITY;
        double boundsMaxY = Double.NEGATIVE_INFINITY;
        double boundsMaxZ = Double.NEGATIVE_INFINITY;

        for (AABB merged : greedyMergeFullCubes(fullCubes))
        {
            AABB local = new AABB(
                merged.minX - pivotX,
                merged.minY - pivotY,
                merged.minZ - pivotZ,
                merged.maxX - pivotX,
                merged.maxY - pivotY,
                merged.maxZ - pivotZ
            );

            boxes.add(local);
            boundsMinX = Math.min(boundsMinX, local.minX);
            boundsMinY = Math.min(boundsMinY, local.minY);
            boundsMinZ = Math.min(boundsMinZ, local.minZ);
            boundsMaxX = Math.max(boundsMaxX, local.maxX);
            boundsMaxY = Math.max(boundsMaxY, local.maxY);
            boundsMaxZ = Math.max(boundsMaxZ, local.maxZ);
        }

        for (int i = 0; i < partialPos.size(); i++)
        {
            BlockPos pos = partialPos.get(i);
            BlockState state = partialStates.get(i);
            VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);

            for (AABB part : shape.toAabbs())
            {
                AABB local = new AABB(
                    pos.getX() - pivotX + part.minX,
                    pos.getY() - pivotY + part.minY,
                    pos.getZ() - pivotZ + part.minZ,
                    pos.getX() - pivotX + part.maxX,
                    pos.getY() - pivotY + part.maxY,
                    pos.getZ() - pivotZ + part.maxZ
                );

                boxes.add(local);
                boundsMinX = Math.min(boundsMinX, local.minX);
                boundsMinY = Math.min(boundsMinY, local.minY);
                boundsMinZ = Math.min(boundsMinZ, local.minZ);
                boundsMaxX = Math.max(boundsMaxX, local.maxX);
                boundsMaxY = Math.max(boundsMaxY, local.maxY);
                boundsMaxZ = Math.max(boundsMaxZ, local.maxZ);
            }
        }

        if (boxes.isEmpty())
        {
            return empty();
        }

        AABB bounds = new AABB(boundsMinX, boundsMinY, boundsMinZ, boundsMaxX, boundsMaxY, boundsMaxZ);

        return new StructureCollisionData(size, boxes, bounds, buildSpatialGrid(boxes));
    }

    public static CompoundTag readStructureNbt(String pathString)
    {
        if (pathString == null || pathString.isEmpty())
        {
            return null;
        }

        if (pathString.startsWith("assets:"))
        {
            Link link = Link.assets(StructureSaver.ASSETS_FOLDER + "/" + pathString.substring("assets:".length()) + ".nbt");

            try (InputStream stream = BBSMod.getProvider().getAsset(link))
            {
                if (stream != null)
                {
                    return NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
                }
            }
            catch (Exception ignored)
            {}
        }

        Link link = Link.create(pathString.endsWith(".nbt") ? pathString : pathString + ".nbt");
        File file = BBSMod.getProvider().getFile(link);

        try
        {
            if (file != null && file.exists())
            {
                return NbtIo.readCompressed(file.toPath(), NbtAccounter.unlimitedHeap());
            }

            try (InputStream stream = BBSMod.getProvider().getAsset(link))
            {
                if (stream != null)
                {
                    return NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
                }
            }
        }
        catch (Exception ignored)
        {}

        int colon = pathString.indexOf(':');
        String namespace = colon >= 0 ? pathString.substring(0, colon) : "minecraft";
        String name = colon >= 0 ? pathString.substring(colon + 1) : pathString;
        String ext = name.endsWith(".nbt") ? "" : ".nbt";
        Link worldLink = new Link("world", (namespace.equals("minecraft") ? "" : namespace + "/") + name + ext);
        File worldFile = BBSMod.getProvider().getFile(worldLink);

        if (worldFile != null && worldFile.exists())
        {
            try
            {
                return NbtIo.readCompressed(worldFile.toPath(), NbtAccounter.unlimitedHeap());
            }
            catch (Exception ignored)
            {}
        }

        return null;
    }

    private static StructureCollisionData empty()
    {
        return new StructureCollisionData(Vec3i.ZERO, List.of(), new AABB(0, 0, 0, 0, 0, 0), Map.of());
    }

    private static boolean isFullBlockCube(VoxelShape shape)
    {
        List<AABB> parts = shape.toAabbs();

        if (parts.size() != 1)
        {
            return false;
        }

        AABB part = parts.get(0);

        return part.minX <= 1.0E-4D && part.minY <= 1.0E-4D && part.minZ <= 1.0E-4D
            && part.maxX >= 1D - 1.0E-4D && part.maxY >= 1D - 1.0E-4D && part.maxZ >= 1D - 1.0E-4D;
    }

    /**
     * Merge adjacent full cubes into large AABBs (greedy meshing in X then Z then Y).
     */
    private static List<AABB> greedyMergeFullCubes(Set<Long> fullCubes)
    {
        List<AABB> merged = new ArrayList<>();
        Set<Long> remaining = new HashSet<>(fullCubes);

        while (!remaining.isEmpty())
        {
            long key = remaining.iterator().next();
            int x0 = unpackX(key);
            int y0 = unpackY(key);
            int z0 = unpackZ(key);
            int x1 = x0;

            while (remaining.contains(packBlock(x1 + 1, y0, z0)))
            {
                x1++;
            }

            int z1 = z0;

            expandZ:
            while (true)
            {
                for (int x = x0; x <= x1; x++)
                {
                    if (!remaining.contains(packBlock(x, y0, z1 + 1)))
                    {
                        break expandZ;
                    }
                }

                z1++;
            }

            int y1 = y0;

            expandY:
            while (true)
            {
                for (int z = z0; z <= z1; z++)
                {
                    for (int x = x0; x <= x1; x++)
                    {
                        if (!remaining.contains(packBlock(x, y1 + 1, z)))
                        {
                            break expandY;
                        }
                    }
                }

                y1++;
            }

            for (int y = y0; y <= y1; y++)
            {
                for (int z = z0; z <= z1; z++)
                {
                    for (int x = x0; x <= x1; x++)
                    {
                        remaining.remove(packBlock(x, y, z));
                    }
                }
            }

            merged.add(new AABB(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1));
        }

        return merged;
    }

    private static Map<Long, int[]> buildSpatialGrid(List<AABB> boxes)
    {
        Map<Long, List<Integer>> temp = new HashMap<>();

        for (int i = 0; i < boxes.size(); i++)
        {
            AABB box = boxes.get(i);
            int minCX = floorDiv(box.minX, CELL);
            int minCY = floorDiv(box.minY, CELL);
            int minCZ = floorDiv(box.minZ, CELL);
            int maxCX = floorDiv(box.maxX - 1.0E-6D, CELL);
            int maxCY = floorDiv(box.maxY - 1.0E-6D, CELL);
            int maxCZ = floorDiv(box.maxZ - 1.0E-6D, CELL);

            for (int cy = minCY; cy <= maxCY; cy++)
            {
                for (int cz = minCZ; cz <= maxCZ; cz++)
                {
                    for (int cx = minCX; cx <= maxCX; cx++)
                    {
                        temp.computeIfAbsent(packCell(cx, cy, cz), k -> new ArrayList<>()).add(i);
                    }
                }
            }
        }

        Map<Long, int[]> grid = new HashMap<>(temp.size());

        for (Map.Entry<Long, List<Integer>> entry : temp.entrySet())
        {
            List<Integer> list = entry.getValue();
            int[] indices = new int[list.size()];

            for (int i = 0; i < list.size(); i++)
            {
                indices[i] = list.get(i);
            }

            grid.put(entry.getKey(), indices);
        }

        return grid;
    }

    private static int floorDiv(double value, int cell)
    {
        return (int) Math.floor(value / cell);
    }

    private static long packCell(int x, int y, int z)
    {
        return BlockPos.asLong(x, y, z);
    }

    private static long packBlock(int x, int y, int z)
    {
        return BlockPos.asLong(x, y, z);
    }

    private static int unpackX(long key)
    {
        return BlockPos.getX(key);
    }

    private static int unpackY(long key)
    {
        return BlockPos.getY(key);
    }

    private static int unpackZ(long key)
    {
        return BlockPos.getZ(key);
    }
}
