package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.modifiers.geometry.PieceMatter;
import mchorse.bbs_mod.utils.AABB;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private List<BlockPos> blocks;
    private Map<BlockPos, BlockState> states;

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
        return state.getRenderShape() != RenderShape.INVISIBLE || this.fluids && !state.getFluidState().isEmpty();
    }

    private void gather()
    {
        if (this.blocks != null)
        {
            return;
        }

        this.blocks = new ArrayList<>();
        this.states = this.data.filtered(this.filter).getBlocks();
        this.states.forEach((pos, state) ->
        {
            if (this.isSeen(state))
            {
                this.blocks.add(pos);
            }
        });
    }

    /** @return the box around a block, in its own space; the whole block for one that has none (water) */
    private AABB boxOf(BlockPos pos, BlockState state)
    {
        VoxelShape shape = state.getShape(this.world, pos);

        if (shape.isEmpty())
        {
            return new AABB(0D, 0D, 0D, 1D, 1D, 1D);
        }

        net.minecraft.world.phys.AABB box = shape.bounds();

        return AABB.fromTwoPoints(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    @Override
    public boolean isAt(Vector3f point)
    {
        this.gather();

        /* A point on a side of a block can be of either of two of them on each axis */
        for (int corner = 0; corner < 8; corner++)
        {
            BlockPos pos = BlockPos.containing(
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
        this.gather();

        if (this.blocks.isEmpty())
        {
            return false;
        }

        BlockPos pos = this.blocks.get(Math.min(this.blocks.size() - 1, (int) (pick * this.blocks.size())));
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
            BlockPos pos = BlockPos.containing(point.x + ((corner & 1) == 0 ? -edge : edge), point.y + ((corner & 2) == 0 ? -edge : edge), point.z + ((corner & 4) == 0 ? -edge : edge));
            BlockState state = this.states.get(pos);

            if (state != null && this.isSeen(state))
            {
                return AverageColors.tinted(this.colors.computeIfAbsent(state, (key) -> AverageColors.block(key, this.world, pos)), this.tint.getAsInt());
            }
        }

        return -1;
    }
}
