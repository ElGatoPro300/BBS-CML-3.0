package mchorse.bbs_mod.items;

import net.minecraft.util.math.BlockPos;

import java.util.HashSet;
import java.util.Set;

/**
 * One area the structure picker has selected: a box between two corners, or a loose set of blocks (what painting blocks makes, and
 * what is left of a box after part of it was subtracted). It does not change; every edit gives a new one.
 */
public final class StructurePickerRegion
{
    /** Boxes bigger than this many blocks are not turned into sets of blocks. */
    public static final int MAX_EXPANDED_BLOCKS = 1_000_000;

    private final BlockPos min;
    private final BlockPos max;
    private final BlockPos pos1;
    private final BlockPos pos2;
    private final Set<BlockPos> blocks;

    private StructurePickerRegion(BlockPos min, BlockPos max, BlockPos pos1, BlockPos pos2, Set<BlockPos> blocks)
    {
        this.min = min;
        this.max = max;
        this.pos1 = pos1;
        this.pos2 = pos2;
        this.blocks = blocks;
    }

    public static StructurePickerRegion box(BlockPos a, BlockPos b)
    {
        BlockPos p1 = a.toImmutable();
        BlockPos p2 = b.toImmutable();

        return new StructurePickerRegion(
            new BlockPos(Math.min(p1.getX(), p2.getX()), Math.min(p1.getY(), p2.getY()), Math.min(p1.getZ(), p2.getZ())),
            new BlockPos(Math.max(p1.getX(), p2.getX()), Math.max(p1.getY(), p2.getY()), Math.max(p1.getZ(), p2.getZ())),
            p1,
            p2,
            null
        );
    }

    /** A region of loose blocks, or null when there are none. */
    public static StructurePickerRegion blocks(Set<BlockPos> blocks)
    {
        if (blocks.isEmpty())
        {
            return null;
        }

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (BlockPos pos : blocks)
        {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        Set<BlockPos> copy = new HashSet<>();

        for (BlockPos pos : blocks)
        {
            copy.add(pos.toImmutable());
        }

        BlockPos min = new BlockPos(minX, minY, minZ);
        BlockPos max = new BlockPos(maxX, maxY, maxZ);

        return new StructurePickerRegion(min, max, min, max, copy);
    }

    public boolean isBox()
    {
        return this.blocks == null;
    }

    public BlockPos getMin()
    {
        return this.min;
    }

    public BlockPos getMax()
    {
        return this.max;
    }

    public BlockPos getPos1()
    {
        return this.pos1;
    }

    public BlockPos getPos2()
    {
        return this.pos2;
    }

    public StructurePickerRegion withPos1(BlockPos pos1)
    {
        return box(pos1, this.pos2);
    }

    public StructurePickerRegion withPos2(BlockPos pos2)
    {
        return box(this.pos1, pos2);
    }

    public StructurePickerRegion offset(int dx, int dy, int dz)
    {
        if (dx == 0 && dy == 0 && dz == 0)
        {
            return this;
        }

        if (this.blocks == null)
        {
            return box(this.pos1.add(dx, dy, dz), this.pos2.add(dx, dy, dz));
        }

        Set<BlockPos> shifted = new HashSet<>();

        for (BlockPos pos : this.blocks)
        {
            shifted.add(pos.add(dx, dy, dz));
        }

        return blocks(shifted);
    }

    public long getVolume()
    {
        if (this.blocks != null)
        {
            return this.blocks.size();
        }

        return (long) (this.max.getX() - this.min.getX() + 1) * (this.max.getY() - this.min.getY() + 1) * (this.max.getZ() - this.min.getZ() + 1);
    }

    public boolean contains(BlockPos pos)
    {
        if (this.blocks != null)
        {
            return this.blocks.contains(pos);
        }

        return pos.getX() >= this.min.getX() && pos.getX() <= this.max.getX()
            && pos.getY() >= this.min.getY() && pos.getY() <= this.max.getY()
            && pos.getZ() >= this.min.getZ() && pos.getZ() <= this.max.getZ();
    }

    public boolean intersectsBounds(StructurePickerRegion other)
    {
        return this.min.getX() <= other.max.getX() && this.max.getX() >= other.min.getX()
            && this.min.getY() <= other.max.getY() && this.max.getY() >= other.min.getY()
            && this.min.getZ() <= other.max.getZ() && this.max.getZ() >= other.min.getZ();
    }

    /** Every block of the region; empty when it is a box too big to list. */
    public Set<BlockPos> getBlocks()
    {
        if (this.blocks != null)
        {
            return this.blocks;
        }

        Set<BlockPos> result = new HashSet<>();

        if (this.getVolume() > MAX_EXPANDED_BLOCKS)
        {
            return result;
        }

        for (int x = this.min.getX(); x <= this.max.getX(); x++)
        {
            for (int y = this.min.getY(); y <= this.max.getY(); y++)
            {
                for (int z = this.min.getZ(); z <= this.max.getZ(); z++)
                {
                    result.add(new BlockPos(x, y, z));
                }
            }
        }

        return result;
    }

    /** What is left of this region without the blocks of the other: this region itself when they do not touch, or null when nothing is left. */
    public StructurePickerRegion subtract(StructurePickerRegion other)
    {
        if (!this.intersectsBounds(other) || this.blocks == null && this.getVolume() > MAX_EXPANDED_BLOCKS)
        {
            return this;
        }

        Set<BlockPos> left = new HashSet<>(this.getBlocks());

        left.removeIf(other::contains);

        return left.size() == this.getVolume() ? this : blocks(left);
    }

    /** The box with other corners; only for boxes. */
    public StructurePickerRegion withCorners(BlockPos a, BlockPos b)
    {
        return box(a, b);
    }
}
