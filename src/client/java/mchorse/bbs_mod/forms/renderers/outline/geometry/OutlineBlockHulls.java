package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;

/**
 * The Outline (Geometry) of a block form (see {@link OutlineRecordedHulls}). The block is drawn once through {@code renderBlockAsEntity} into a consumer that keeps its triangles, with an
 * identity stack (the space of the block before the form centers it), and the hull is kept by block state. A block that the game draws with a block entity renderer (a chest, a bed, a banner) is
 * recorded as it is drawn at rest through the same call, so its cuboids give a hull too; the ones that move are the next phases. A block that draws nothing has no outline.
 */
public final class OutlineBlockHulls
{
    /**
     * The box of a block in the space the outline is drawn in: the stack of the block is already moved to the corner of the block (the form centers it), so the block spans 0 to 1 there. The
     * box the body is measured in ({@link VanillaFormColorPass#BLOCK}, centered) is for the stack before that move; with it the gradient, the rainbow and the masks of the effects were half
     * a block off in x and z on the outline.
     */
    public static final ColorBounds CORNER = new ColorBounds(0D, 0D, 0D, 1D, 1D, 1D);

    private OutlineBlockHulls()
    {}

    /** @return whether the game draws this block with a block entity renderer (a chest, a bed, a sign...), whose cuboids the outline of a mob collects as it draws */
    public static boolean usesCuboids(BlockState state)
    {
        return state.getRenderType() == BlockRenderType.INVISIBLE && state.hasBlockEntity();
    }

    /**
     * Draws the outline of a block form, after the block.
     *
     * @param stack      the stack the block is drawn with (already moved to the corner of the block)
     * @param writeDepth whether the hull writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public static void draw(Form form, BlockState state, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        OutlineRecordedHulls.draw(form, state, () -> record(state), false, CORNER, stack, opacity, formOpacity, light, writeDepth, picking);
    }

    /** The hull of the block drawn flat into the silhouette of a group of forms that is being made (a block that draws cuboids is the mob family: see {@code OutlineMobShells#beginMask}). */
    public static void drawIntoMask(BlockState state, MatrixStack stack)
    {
        if (!usesCuboids(state))
        {
            OutlineRecordedHulls.drawIntoMask(state, () -> record(state), false, stack);
        }
    }

    /** The hull of the block in the silhouette of the Visual outlines, when the form submits its draw (see {@link OutlineRecordedHulls#capture}); a block that draws cuboids is the mob family. */
    public static void capture(Form form, BlockState state, MatrixStack stack)
    {
        if (!usesCuboids(state))
        {
            OutlineRecordedHulls.capture(form, state, () -> record(state), false, stack, false);
        }
    }

    /** @return what the game draws for a block, or {@code null} when its renderer needs a world the block does not have */
    private static OutlineRecordedMesh record(BlockState state)
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineTriangleRecorder recorder = new OutlineTriangleRecorder(mesh, true);
        VertexConsumerProvider provider = (layer) -> recorder;

        try
        {
            MinecraftClient.getInstance().getBlockRenderManager().renderBlockAsEntity(state, new MatrixStack(), provider, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV);
        }
        catch (RuntimeException e)
        {
            return null;
        }

        recorder.finish();
        mesh.seeThrough(!state.isOpaque());

        return mesh;
    }
}
