package mchorse.bbs_mod.client.structurepicker;

import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.items.StructurePickerRegion;
import mchorse.bbs_mod.ui.structurepicker.UIStructurePickerMenu;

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

/** Draws the selected regions and Point 1 / Point 2 corner markers in the world. */
public class StructurePickerRenderer
{
    private static final float FILL_ALPHA = 0.28F;
    private static final float EDGE_ALPHA = 0.95F;
    private static final double EXPAND = 0.005D;
    private static final double POINT_EXPAND = 0.015D;
    private static final int MAX_LOOSE_BLOCKS = 4000;

    private final StructurePickerSession session;
    private final StructurePickerInput input;

    public StructurePickerRenderer(StructurePickerSession session, StructurePickerInput input)
    {
        this.session = session;
        this.input = input;
    }

    public void render(WorldRenderContext context)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean menuOpen = UIStructurePickerMenu.isOpened();

        if ((!StructurePickerInput.isHolding(mc) && !menuOpen) || context.matrixStack() == null)
        {
            return;
        }

        Vec3d camera = mc.gameRenderer.getCamera().getPos();

        if (this.session.getRegions().isEmpty() && !this.session.hasInProgress() && this.input.getTarget() == null)
        {
            return;
        }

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
        this.renderActivePointMarkers(stack);

        if (!menuOpen)
        {
            this.renderInProgress(stack);
        }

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

            if (selected)
            {
                this.renderRegion(stack, regions.get(i), 1F, 1F, hovered ? 0.35F : 0F, hovered ? 0.34F : FILL_ALPHA);
            }
            else if (hovered)
            {
                this.renderRegion(stack, regions.get(i), 0.25F, 0.85F, 1F, 0.32F);
            }
            else
            {
                this.renderRegion(stack, regions.get(i), 0.92F, 0.95F, 1F, 0.16F);
            }
        }
    }

    private void renderActivePointMarkers(MatrixStack stack)
    {
        int index = this.session.getScalableIndex();

        if (index < 0)
        {
            return;
        }

        StructurePickerRegion region = this.session.getRegions().get(index);
        BlockPos p1 = region.getPos1();
        BlockPos p2 = region.getPos2();

        this.renderPointOutline(stack, p1, 0.2F, 0.85F, 1F);
        this.renderPointOutline(stack, p2, 1F, 0.45F, 0.15F);
    }

    private void renderPointOutline(MatrixStack stack, BlockPos pos, float r, float g, float b)
    {
        Draw.renderBox(
            stack,
            pos.getX() - POINT_EXPAND,
            pos.getY() - POINT_EXPAND,
            pos.getZ() - POINT_EXPAND,
            1D + POINT_EXPAND * 2D,
            1D + POINT_EXPAND * 2D,
            1D + POINT_EXPAND * 2D,
            r, g, b, EDGE_ALPHA
        );
    }

    private void renderRegion(MatrixStack stack, StructurePickerRegion region, float r, float g, float b)
    {
        this.renderRegion(stack, region, r, g, b, FILL_ALPHA);
    }

    private void renderRegion(MatrixStack stack, StructurePickerRegion region, float r, float g, float b, float fillAlpha)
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
                    (float) (pos.getX() + 1D + EXPAND), (float) (pos.getY() + 1D + EXPAND), (float) (pos.getZ() + 1D + EXPAND), r, g, b, fillAlpha);
            }

            BufferRenderer.drawWithGlobalProgram(builder.end());
        }
        else if (region.isBox())
        {
            this.fill(stack, min, max, r, g, b, fillAlpha);
        }

        Draw.renderBox(stack, min.getX() - EXPAND, min.getY() - EXPAND, min.getZ() - EXPAND,
            max.getX() - min.getX() + 1D + EXPAND * 2D, max.getY() - min.getY() + 1D + EXPAND * 2D, max.getZ() - min.getZ() + 1D + EXPAND * 2D, r, g, b, EDGE_ALPHA);
    }

    private void fill(MatrixStack stack, BlockPos min, BlockPos max, float r, float g, float b, float fillAlpha)
    {
        BufferBuilder builder = Tessellator.getInstance().getBuffer();
        builder.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);

        Draw.fillBox(builder, stack, (float) (min.getX() - EXPAND), (float) (min.getY() - EXPAND), (float) (min.getZ() - EXPAND),
            (float) (max.getX() + 1D + EXPAND), (float) (max.getY() + 1D + EXPAND), (float) (max.getZ() + 1D + EXPAND), r, g, b, fillAlpha);
        BufferRenderer.drawWithGlobalProgram(builder.end());
    }

    /** The target block or subtract box follows the crosshair; with subtract on it is red. */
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
}
