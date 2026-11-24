package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * The Outline (Geometry) of a block form (see {@link OutlineRecordedHulls}). The block is drawn once through
 * its baked model into a consumer that keeps its triangles, with an identity stack (the space of the block
 * before the form centers it), and the hull is kept by block state.
 */
public final class OutlineBlockHulls
{
    public static final ColorBounds CORNER = new ColorBounds(0D, 0D, 0D, 1D, 1D, 1D);

    private OutlineBlockHulls()
    {}

    /** @return whether the game draws this block with a block entity renderer (a chest, a bed, a sign...), whose cuboids the outline of a mob collects as it draws */
    public static boolean usesCuboids(BlockState state)
    {
        return state.getRenderShape() == RenderShape.INVISIBLE && state.hasBlockEntity();
    }

    public static void draw(Form form, BlockState state, PoseStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        OutlineRecordedHulls.draw(form, state, () -> record(state), false, CORNER, stack, opacity, formOpacity, light, writeDepth, picking);
    }

    public static void drawIntoMask(BlockState state, PoseStack stack)
    {
        if (!usesCuboids(state))
        {
            OutlineRecordedHulls.drawIntoMask(state, () -> record(state), false, stack);
        }
    }

    public static void capture(Form form, BlockState state, PoseStack stack)
    {
        if (!usesCuboids(state))
        {
            OutlineRecordedHulls.capture(form, state, () -> record(state), false, stack, false);
        }
    }

    /** @return what the game draws for a block, or {@code null} when its renderer needs a world the block does not have */
    private static OutlineRecordedMesh record(BlockState state)
    {
        BlockStateModel model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);

        if (model == null)
        {
            return null;
        }

        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineTriangleRecorder recorder = new OutlineTriangleRecorder(mesh, true);
        PoseStack stack = new PoseStack();
        QuadInstance instance = new QuadInstance();

        instance.setLightCoords(LightTexture.FULL_BRIGHT);
        instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
        instance.setColor(0xFFFFFFFF);

        try
        {
            List<BlockStateModelPart> parts = new ArrayList<>();

            model.collectParts(RandomSource.create(42L), parts);

            for (BlockStateModelPart part : parts)
            {
                for (Direction direction : Direction.values())
                {
                    for (BakedQuad quad : part.getQuads(direction))
                    {
                        recorder.putBakedQuad(stack.last(), quad, instance);
                    }
                }

                for (BakedQuad quad : part.getQuads(null))
                {
                    recorder.putBakedQuad(stack.last(), quad, instance);
                }
            }
        }
        catch (RuntimeException e)
        {
            return null;
        }

        recorder.finish();
        mesh.seeThrough(!state.canOcclude());

        return mesh;
    }
}
