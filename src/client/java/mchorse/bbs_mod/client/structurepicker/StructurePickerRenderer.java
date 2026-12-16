package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.client.render.LevelRenderContexts;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.ui.items.UIStructurePickerPanel;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.util.List;
import java.util.Set;

/** Draws the regions in the world: they hide behind the blocks in front of them, and the handles of the gizmo are always on top. */
public class StructurePickerRenderer
{
    private static final float FILL_ALPHA = 0.28F;
    private static final float EDGE_ALPHA = 0.95F;
    private static final double EXPAND = 0.005D;
    private static final double AXIS_HALF = 0.03D;
    private static final int MAX_LOOSE_BLOCKS = 4000;
    private static final float[][] AXIS_COLORS = {{1F, 0.25F, 0.25F}, {0.3F, 1F, 0.3F}, {0.3F, 0.5F, 1F}};

    private final StructurePickerSession session;
    private final StructurePickerGizmo gizmo;
    private final StructurePickerInput input;

    /** Whether what is being drawn goes over the blocks, without testing the depth. */
    private boolean onTop;

    public StructurePickerRenderer(StructurePickerSession session, StructurePickerGizmo gizmo, StructurePickerInput input)
    {
        this.session = session;
        this.gizmo = gizmo;
        this.input = input;
    }

    public void render(AbstractLevelRenderContext context)
    {
        Minecraft mc = Minecraft.getInstance();

        if ((!StructurePickerInput.isHolding(mc) && !UIStructurePickerPanel.isOpened()) || LevelRenderContexts.poseStack(context) == null)
        {
            return;
        }

        if (this.session.getRegions().isEmpty() && !this.session.hasInProgress())
        {
            return;
        }

        Vec3 camera = mc.gameRenderer.mainCamera().position();
        PoseStack stack = LevelRenderContexts.poseStack(context);

        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);

        this.renderRegions(stack);
        this.renderInProgress(stack);

        /* The handles of the gizmo are always on top */
        this.onTop = true;

        try
        {
            this.renderGizmo(stack);
        }
        finally
        {
            this.onTop = false;
        }

        stack.popPose();
    }

    private void renderRegions(PoseStack stack)
    {
        List<StructurePickerRegion> regions = this.session.getRegions();

        for (int i = 0; i < regions.size(); i++)
        {
            boolean selected = this.session.isSelected(i);
            boolean hovered = this.session.getHovered() == i;
            float blue = selected ? 0F : hovered ? 0.45F : 1F;

            this.renderRegion(stack, regions.get(i), 1F, 1F, blue);
        }
    }

    private void renderRegion(PoseStack stack, StructurePickerRegion region, float r, float g, float b)
    {
        BlockPos min = region.getMin();
        BlockPos max = region.getMax();

        if (!region.isBox() && region.getVolume() <= MAX_LOOSE_BLOCKS)
        {
            BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            for (BlockPos pos : region.getBlocks())
            {
                Draw.fillBox(builder, stack, (float) (pos.getX() - EXPAND), (float) (pos.getY() - EXPAND), (float) (pos.getZ() - EXPAND),
                    (float) (pos.getX() + 1D + EXPAND), (float) (pos.getY() + 1D + EXPAND), (float) (pos.getZ() + 1D + EXPAND), r, g, b, FILL_ALPHA);
            }

            this.flush(builder);
        }
        else if (region.isBox())
        {
            this.fill(stack, min, max, r, g, b);
        }

        Draw.renderBox(stack, min.getX() - EXPAND, min.getY() - EXPAND, min.getZ() - EXPAND,
            max.getX() - min.getX() + 1D + EXPAND * 2D, max.getY() - min.getY() + 1D + EXPAND * 2D, max.getZ() - min.getZ() + 1D + EXPAND * 2D, r, g, b, EDGE_ALPHA);
    }

    private void fill(PoseStack stack, BlockPos min, BlockPos max, float r, float g, float b)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.fillBox(builder, stack, (float) (min.getX() - EXPAND), (float) (min.getY() - EXPAND), (float) (min.getZ() - EXPAND),
            (float) (max.getX() + 1D + EXPAND), (float) (max.getY() + 1D + EXPAND), (float) (max.getZ() + 1D + EXPAND), r, g, b, FILL_ALPHA);
        this.flush(builder);
    }

    /** The box being drawn follows the crosshair; with subtract on it is red, as it is going to take blocks away. */
    private void renderInProgress(PoseStack stack)
    {
        float r = this.session.isSubtract() ? 1F : 0.3F;
        float g = this.session.isSubtract() ? 0.25F : 1F;
        float b = this.session.isSubtract() ? 0.25F : 0.3F;
        BlockPos first = this.session.getFirstCorner();
        BlockPos target = this.input.getTarget();

        if (first != null && target != null)
        {
            this.renderRegion(stack, StructurePickerRegion.box(first, target), r, g, b);
        }

        Set<BlockPos> stroke = this.session.getStroke();

        if (!stroke.isEmpty() && stroke.size() <= MAX_LOOSE_BLOCKS)
        {
            this.renderRegion(stack, StructurePickerRegion.blocks(stroke), r, g, b);
        }
        else if (first == null && target != null)
        {
            this.renderRegion(stack, StructurePickerRegion.box(target, target), r, g, b);
        }
    }

    private void renderGizmo(PoseStack stack)
    {
        int index = this.session.getScalableIndex();

        if (index < 0 || this.session.hasInProgress())
        {
            return;
        }

        StructurePickerRegion region = this.session.getRegions().get(index);
        Vec3 free = this.gizmo.getFreeCorner(region);

        for (int bits = 0; bits < 8; bits++)
        {
            Vec3 corner = StructurePickerGizmo.corner(region, bits);
            boolean pivot = bits == this.gizmo.getPivot();
            double half = StructurePickerGizmo.CORNER_HALF;

            this.cube(stack, corner, half, pivot ? 0.2F : 1F, 1F, 1F);
        }

        for (int axis = 0; axis < 3; axis++)
        {
            Vec3 knob = this.gizmo.getKnobCenter(region, axis);
            Vec3 axisVector = StructurePickerGizmo.axisVector(axis);
            float[] color = AXIS_COLORS[axis];
            Vec3 middle = free.add(knob).scale(0.5D);
            double half = StructurePickerGizmo.AXIS_LENGTH / 2D;
            Vec3 thickness = new Vec3(1D - axisVector.x, 1D - axisVector.y, 1D - axisVector.z).scale(AXIS_HALF);

            this.box(stack, middle.subtract(thickness).subtract(axisVector.scale(half)), middle.add(thickness).add(axisVector.scale(half)), color[0], color[1], color[2], 0.9F);
            this.cube(stack, knob, StructurePickerGizmo.KNOB_HALF, color[0], color[1], color[2]);
        }
    }

    private void cube(PoseStack stack, Vec3 center, double half, float r, float g, float b)
    {
        this.box(stack, center.subtract(half, half, half), center.add(half, half, half), r, g, b, 0.95F);
    }

    private void box(PoseStack stack, Vec3 min, Vec3 max, float r, float g, float b, float a)
    {
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        Draw.fillBox(builder, stack, (float) min.x, (float) min.y, (float) min.z, (float) max.x, (float) max.y, (float) max.z, r, g, b, a);
        this.flush(builder);
    }

    private void flush(BufferBuilder builder)
    {
        Draw.flush(builder, this.onTop ? Draw.getPositionColorNoDepthLayer() : Draw.getPositionColorLayer());
    }
}
