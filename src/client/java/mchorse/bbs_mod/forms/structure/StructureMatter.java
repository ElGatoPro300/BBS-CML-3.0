package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.modifiers.geometry.PieceMatter;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntSupplier;

/** The blocks of a structure that are seen, each one with its own box and its own color: what is between them is air. */
public final class StructureMatter implements PieceMatter
{
    /** A point on a side of a block is in it. */
    private static final float EDGE = 1.0E-3F;

    private final StructureRenderData data;
    private final StructureRenderWorld world;
    private final StructureFilter filter;
    private final StructureFilter.DiscreteKey key;
    private final boolean fluids;
    private final IntSupplier tint;
    private final Map<BlockState, Integer> colors = new HashMap<>();
    /** Once somebody asks: most of the time a structure is only measured. */
    private Map<BlockPos, BlockState> states;
    /** The blocks that can be seen from outside, by where they are along the longest side of all of them; each one is there once for each of its sides that is seen. */
    private List<List<BlockPos>> slices;

    /**
     * @param filter which blocks are shown
     * @param fluids whether the fluids are
     * @param tint   the color of the form now, packed RGB
     */
    public StructureMatter(StructureRenderData data, StructureRenderWorld world, StructureFilter filter, boolean fluids, IntSupplier tint)
    {
        this.data = data;
        this.world = world;
        this.filter = filter;
        this.key = filter.discreteKey(data.getBlockCount());
        this.fluids = fluids;
        this.tint = tint;
    }

    /** Whether it goes for another draw too. */
    public boolean isOf(StructureRenderData data, StructureRenderWorld world, StructureFilter filter, boolean fluids)
    {
        StructureFilter.DiscreteKey key = filter.discreteKey(data.getBlockCount());

        return this.data == data && this.world == world && this.fluids == fluids && (key == null ? this.key == null : key.equals(this.key));
    }

    private boolean isSeen(BlockState state)
    {
        return state.getRenderType() != BlockRenderType.INVISIBLE || this.fluids && !state.getFluidState().isEmpty();
    }

    private void gather()
    {
        if (this.states == null)
        {
            this.states = this.data.filtered(this.filter).getBlocks();
        }
    }

    /** A few blocks can be a big part of what is seen, as the trunk of a tree under all its leaves: a place along the structure is chosen first, and then one of the blocks that are there. */
    private List<List<BlockPos>> getSlices()
    {
        if (this.slices != null)
        {
            return this.slices;
        }

        this.gather();

        List<BlockPos> sides = new ArrayList<>();
        BlockPos.Mutable next = new BlockPos.Mutable();
        BlockPos.Mutable min = new BlockPos.Mutable(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        BlockPos.Mutable max = new BlockPos.Mutable(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);

        this.states.forEach((pos, state) ->
        {
            for (Direction side : this.isSeen(state) ? Direction.values() : new Direction[0])
            {
                if (!this.isCovered(next.set(pos, side)))
                {
                    sides.add(pos);
                    min.set(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()), Math.min(min.getZ(), pos.getZ()));
                    max.set(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()), Math.max(max.getZ(), pos.getZ()));
                }
            }
        });

        Direction.Axis longest = Direction.Axis.Y;

        for (Direction.Axis axis : Direction.Axis.values())
        {
            if (max.getComponentAlongAxis(axis) - min.getComponentAlongAxis(axis) > max.getComponentAlongAxis(longest) - min.getComponentAlongAxis(longest))
            {
                longest = axis;
            }
        }

        Map<Integer, List<BlockPos>> slices = new TreeMap<>();

        for (BlockPos pos : sides)
        {
            slices.computeIfAbsent(pos.getComponentAlongAxis(longest), (key) -> new ArrayList<>()).add(pos);
        }

        this.slices = new ArrayList<>(slices.values());

        return this.slices;
    }

    /** Whether a block hides the side of the one next to it. */
    private boolean isCovered(BlockPos pos)
    {
        BlockState state = this.states.get(pos);

        return state != null && this.isSeen(state) && state.isFullCube(this.world, pos);
    }

    /** @return the box around a block, in its own space; the whole block for one that has none (water) */
    private AABB boxOf(BlockPos pos, BlockState state)
    {
        VoxelShape shape = state.getOutlineShape(this.world, pos);

        if (shape.isEmpty())
        {
            return new AABB(0D, 0D, 0D, 1D, 1D, 1D);
        }

        Box box = shape.getBoundingBox();

        return AABB.fromTwoPoints(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    @Override
    public boolean isAt(Vector3f point)
    {
        this.gather();

        /* A point on a side of a block can be of either of two of them on each axis */
        for (int corner = 0; corner < 8; corner++)
        {
            BlockPos pos = BlockPos.ofFloored(
                point.x + ((corner & 1) == 0 ? -EDGE : EDGE), point.y + ((corner & 2) == 0 ? -EDGE : EDGE), point.z + ((corner & 4) == 0 ? -EDGE : EDGE)
            );
            BlockState state = this.states.get(pos);

            if (state == null || !this.isSeen(state))
            {
                continue;
            }

            AABB box = this.boxOf(pos, state);
            double x = point.x - pos.getX();
            double y = point.y - pos.getY();
            double z = point.z - pos.getZ();

            if (x >= box.x - EDGE && x <= box.maxX() + EDGE && y >= box.y - EDGE && y <= box.maxY() + EDGE && z >= box.z - EDGE && z <= box.maxZ() + EDGE)
            {
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean place(AABB box, double pick, float x, float y, float z, Vector3f dest)
    {
        List<List<BlockPos>> slices = this.getSlices();

        if (slices.isEmpty())
        {
            return false;
        }

        double place = pick * slices.size();
        int slice = Math.min(slices.size() - 1, (int) place);
        List<BlockPos> blocks = slices.get(slice);
        BlockPos pos = blocks.get(Math.min(blocks.size() - 1, (int) ((place - slice) * blocks.size())));
        AABB block = this.boxOf(pos, this.states.get(pos));

        dest.set((float) (pos.getX() + block.x + block.w * x), (float) (pos.getY() + block.y + block.h * y), (float) (pos.getZ() + block.z + block.d * z));

        return true;
    }

    /** Of the block the point was chosen in, or the closest one to it on a side. */
    @Override
    public int color(Vector3f point)
    {
        this.gather();

        for (int corner = -1; corner < 8; corner++)
        {
            float edge = corner < 0 ? 0F : EDGE;
            BlockPos pos = BlockPos.ofFloored(point.x + ((corner & 1) == 0 ? -edge : edge), point.y + ((corner & 2) == 0 ? -edge : edge), point.z + ((corner & 4) == 0 ? -edge : edge));
            BlockState state = this.states.get(pos);

            if (state != null && this.isSeen(state))
            {
                return AverageColors.tinted(this.colors.computeIfAbsent(state, (key) -> AverageColors.block(key, this.world, pos)), this.tint.getAsInt());
            }
        }

        return -1;
    }
}
