package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.forms.utils.BlockGridLayout;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.StructureSaver;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.EmptyBlockView;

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

    public final List<Box> localBoxes;
    public final Box localBounds;
    private final Vec3i size;
    private final Map<Long, int[]> spatialGrid;

    private StructureCollisionData(Vec3i size, List<Box> localBoxes, Box localBounds, Map<Long, int[]> spatialGrid)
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
    public Box getBounds(BlockGridLayout layout)
    {
        double x = (layout.repeatX - 1) * this.size.getX() / 2D;
        double z = (layout.repeatZ - 1) * this.size.getZ() / 2D;
        Box bounds = this.localBounds;

        return new Box(bounds.minX - x, bounds.minY, bounds.minZ - z, bounds.maxX + x, bounds.maxY + (layout.repeatY - 1) * this.size.getY(), bounds.maxZ + z);
    }

    /** The same as {@link #forEachOverlapping(Box, Consumer)} for the boxes of all the copies of a layout. */
    public void forEachOverlapping(Box localQuery, BlockGridLayout layout, Consumer<Box> consumer)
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

                    this.forEachOverlapping(localQuery.offset(-offsetX, -offsetY, -offsetZ), (box) -> consumer.accept(box.offset(offsetX, offsetY, offsetZ)));
                }
            }
        }
    }

    /**
     * Invoke {@code consumer} for every local box whose AABB intersects {@code localQuery}.
     * Uses a coarse spatial grid so large structures only touch nearby cells.
     */
    public void forEachOverlapping(Box localQuery, Consumer<Box> consumer)
    {
        if (this.localBoxes.isEmpty() || !this.localBounds.intersects(localQuery))
        {
            return;
        }

        if (this.spatialGrid.isEmpty() || this.localBoxes.size() <= 24)
        {
            for (Box local : this.localBoxes)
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
                        Box local = this.localBoxes.get(index);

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
        NbtCompound root = readStructureNbt(path);

        if (root == null || !root.contains("blocks", NbtElement.LIST_TYPE))
        {
            return empty();
        }

        NbtList sizeList = root.getList("size", NbtElement.INT_TYPE);
        Vec3i size = sizeList.size() >= 3
            ? new Vec3i(sizeList.getInt(0), sizeList.getInt(1), sizeList.getInt(2))
            : new Vec3i(1, 1, 1);

        NbtList paletteNbt;

        if (root.contains("palette", NbtElement.LIST_TYPE))
        {
            paletteNbt = root.getList("palette", NbtElement.COMPOUND_TYPE);
        }
        else if (root.contains("palettes", NbtElement.LIST_TYPE))
        {
            NbtList palettes = root.getList("palettes", NbtElement.LIST_TYPE);

            paletteNbt = palettes.isEmpty() ? new NbtList() : palettes.getList(0);
        }
        else
        {
            return empty();
        }

        BlockState[] palette = new BlockState[paletteNbt.size()];

        for (int i = 0; i < palette.length; i++)
        {
            palette[i] = NbtHelper.toBlockState(Registries.BLOCK.getReadOnlyWrapper(), paletteNbt.getCompound(i));
        }

        Set<Long> fullCubes = new HashSet<>();
        List<BlockPos> partialPos = new ArrayList<>();
        List<BlockState> partialStates = new ArrayList<>();
        NbtList blocks = root.getList("blocks", NbtElement.COMPOUND_TYPE);
        boolean hasAny = false;

        for (int i = 0; i < blocks.size(); i++)
        {
            NbtCompound entry = blocks.getCompound(i);
            int stateIndex = entry.getInt("state");

            if (stateIndex < 0 || stateIndex >= palette.length)
            {
                continue;
            }

            BlockState state = palette[stateIndex];

            if (state == null || state.isAir() || state.isOf(Blocks.STRUCTURE_VOID))
            {
                continue;
            }

            NbtList posList = entry.getList("pos", NbtElement.INT_TYPE);

            if (posList.size() < 3)
            {
                continue;
            }

            BlockPos pos = new BlockPos(posList.getInt(0), posList.getInt(1), posList.getInt(2));

            hasAny = true;

            VoxelShape shape = state.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);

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

        List<Box> boxes = new ArrayList<>();
        double boundsMinX = Double.POSITIVE_INFINITY;
        double boundsMinY = Double.POSITIVE_INFINITY;
        double boundsMinZ = Double.POSITIVE_INFINITY;
        double boundsMaxX = Double.NEGATIVE_INFINITY;
        double boundsMaxY = Double.NEGATIVE_INFINITY;
        double boundsMaxZ = Double.NEGATIVE_INFINITY;

        for (Box merged : greedyMergeFullCubes(fullCubes))
        {
            Box local = new Box(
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
            VoxelShape shape = state.getCollisionShape(EmptyBlockView.INSTANCE, BlockPos.ORIGIN);

            for (Box part : shape.getBoundingBoxes())
            {
                Box local = new Box(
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

        Box bounds = new Box(boundsMinX, boundsMinY, boundsMinZ, boundsMaxX, boundsMaxY, boundsMaxZ);

        return new StructureCollisionData(size, boxes, bounds, buildSpatialGrid(boxes));
    }

    public static NbtCompound readStructureNbt(String pathString)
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
                    return NbtIo.readCompressed(stream, NbtSizeTracker.ofUnlimitedBytes());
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
                return NbtIo.readCompressed(file.toPath(), NbtSizeTracker.ofUnlimitedBytes());
            }

            try (InputStream stream = BBSMod.getProvider().getAsset(link))
            {
                if (stream != null)
                {
                    return NbtIo.readCompressed(stream, NbtSizeTracker.ofUnlimitedBytes());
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
                return NbtIo.readCompressed(worldFile.toPath(), NbtSizeTracker.ofUnlimitedBytes());
            }
            catch (Exception ignored)
            {}
        }

        return null;
    }

    private static StructureCollisionData empty()
    {
        return new StructureCollisionData(Vec3i.ZERO, List.of(), new Box(0, 0, 0, 0, 0, 0), Map.of());
    }

    private static boolean isFullBlockCube(VoxelShape shape)
    {
        List<Box> parts = shape.getBoundingBoxes();

        if (parts.size() != 1)
        {
            return false;
        }

        Box part = parts.get(0);

        return part.minX <= 1.0E-4D && part.minY <= 1.0E-4D && part.minZ <= 1.0E-4D
            && part.maxX >= 1D - 1.0E-4D && part.maxY >= 1D - 1.0E-4D && part.maxZ >= 1D - 1.0E-4D;
    }

    /**
     * Merge adjacent full cubes into large AABBs (greedy meshing in X then Z then Y).
     */
    private static List<Box> greedyMergeFullCubes(Set<Long> fullCubes)
    {
        List<Box> merged = new ArrayList<>();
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

            merged.add(new Box(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1));
        }

        return merged;
    }

    private static Map<Long, int[]> buildSpatialGrid(List<Box> boxes)
    {
        Map<Long, List<Integer>> temp = new HashMap<>();

        for (int i = 0; i < boxes.size(); i++)
        {
            Box box = boxes.get(i);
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
        return BlockPos.unpackLongX(key);
    }

    private static int unpackY(long key)
    {
        return BlockPos.unpackLongY(key);
    }

    private static int unpackZ(long key)
    {
        return BlockPos.unpackLongZ(key);
    }
}
