package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.ui.items.UIStructurePickerPanel;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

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

    public StructurePickerRenderer(StructurePickerSession session, StructurePickerGizmo gizmo, StructurePickerInput input)
    {
        this.session = session;
        this.gizmo = gizmo;
        this.input = input;
    }

    public void render(WorldRenderContext context)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if ((!StructurePickerInput.isHolding(mc) && !UIStructurePickerPanel.isOpened()) || context.matrixStack() == null)
        {
            return;
        }

        if (this.session.getRegions().isEmpty() && !this.session.hasInProgress())
        {
            return;
        }

        Vec3d camera = mc.gameRenderer.getCamera().getPos();
        MatrixStack stack = context.matrixStack();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);

        stack.push();
        stack.translate(-camera.x, -camera.y, -camera.z);

        this.renderRegions(stack);
        this.renderInProgress(stack);

        RenderSystem.disableDepthTest();
        RenderSystem.depthFunc(GL11.GL_ALWAYS);
        this.renderGizmo(stack);

        stack.pop();

        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private void renderRegions(MatrixStack stack)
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

    private void renderRegion(MatrixStack stack, StructurePickerRegion region, float r, float g, float b)
    {
        BlockPos min = region.getMin();
        BlockPos max = region.getMax();

        if (!region.isBox() && region.getVolume() <= MAX_LOOSE_BLOCKS)
        {
            BufferBuilder builder = Tessellator.getInstance().getBuffer();
            builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

            for (BlockPos pos : region.getBlocks())
            {
                Draw.fillBox(builder, stack, (float) (pos.getX() - EXPAND), (float) (pos.getY() - EXPAND), (float) (pos.getZ() - EXPAND),
                    (float) (pos.getX() + 1D + EXPAND), (float) (pos.getY() + 1D + EXPAND), (float) (pos.getZ() + 1D + EXPAND), r, g, b, FILL_ALPHA);
            }

            BufferRenderer.drawWithGlobalProgram(builder.end());
        }
        else if (region.isBox())
        {
            this.fill(stack, min, max, r, g, b);
        }

        Draw.renderBox(stack, min.getX() - EXPAND, min.getY() - EXPAND, min.getZ() - EXPAND,
            max.getX() - min.getX() + 1D + EXPAND * 2D, max.getY() - min.getY() + 1D + EXPAND * 2D, max.getZ() - min.getZ() + 1D + EXPAND * 2D, r, g, b, EDGE_ALPHA);
    }

    private void fill(MatrixStack stack, BlockPos min, BlockPos max, float r, float g, float b)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        Draw.fillBox(builder, stack, (float) (min.getX() - EXPAND), (float) (min.getY() - EXPAND), (float) (min.getZ() - EXPAND),
            (float) (max.getX() + 1D + EXPAND), (float) (max.getY() + 1D + EXPAND), (float) (max.getZ() + 1D + EXPAND), r, g, b, FILL_ALPHA);
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    /** The box being drawn follows the crosshair; with subtract on it is red, as it is going to take blocks away. */
    private void renderInProgress(MatrixStack stack)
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

    private void renderGizmo(MatrixStack stack)
    {
        int index = this.session.getScalableIndex();

        if (index < 0 || this.session.hasInProgress())
        {
            return;
        }

        StructurePickerRegion region = this.session.getRegions().get(index);
        Vec3d free = this.gizmo.getFreeCorner(region);

        for (int bits = 0; bits < 8; bits++)
        {
            Vec3d corner = StructurePickerGizmo.corner(region, bits);
            boolean pivot = bits == this.gizmo.getPivot();
            double half = StructurePickerGizmo.CORNER_HALF;

            this.cube(stack, corner, half, pivot ? 0.2F : 1F, 1F, 1F);
        }

        for (int axis = 0; axis < 3; axis++)
        {
            Vec3d knob = this.gizmo.getKnobCenter(region, axis);
            Vec3d axisVector = StructurePickerGizmo.axisVector(axis);
            float[] color = AXIS_COLORS[axis];
            Vec3d middle = free.add(knob).multiply(0.5D);
            double half = StructurePickerGizmo.AXIS_LENGTH / 2D;
            Vec3d thickness = new Vec3d(1D - axisVector.x, 1D - axisVector.y, 1D - axisVector.z).multiply(AXIS_HALF);

            this.box(stack, middle.subtract(thickness).subtract(axisVector.multiply(half)), middle.add(thickness).add(axisVector.multiply(half)), color[0], color[1], color[2], 0.9F);
            this.cube(stack, knob, StructurePickerGizmo.KNOB_HALF, color[0], color[1], color[2]);
        }
    }

    private void cube(MatrixStack stack, Vec3d center, double half, float r, float g, float b)
    {
        this.box(stack, center.subtract(half, half, half), center.add(half, half, half), r, g, b, 0.95F);
    }

    private void box(MatrixStack stack, Vec3d min, Vec3d max, float r, float g, float b, float a)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        Draw.fillBox(builder, stack, (float) min.x, (float) min.y, (float) min.z, (float) max.x, (float) max.y, (float) max.z, r, g, b, a);
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }
}
