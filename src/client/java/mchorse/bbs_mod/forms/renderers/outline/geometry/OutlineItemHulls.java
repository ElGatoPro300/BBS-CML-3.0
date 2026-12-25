package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * The Outline (Geometry) of an item form (see {@link OutlineRecordedHulls}). The item is drawn once through {@code ItemRenderer#renderItem} into a consumer that keeps its triangles, with an
 * identity stack, in the space the form draws it in (the transformation of how it is held is in the triangles), and it is kept by the model the stack resolves to (what its overrides
 * pick: a bow at each pull is another model) and how it is held. A generated item (a flat sprite) is outlined by the flat pass from the silhouette of its sprite, a model with volume by the hull of
 * its triangles. The glint layers of the game are left out of the recording. An item with a built-in model (a shield, a trident, a banner, a chest, a head: the game draws it with a block
 * entity renderer that depends on the stack) is outlined by the cuboids that renderer draws ({@link OutlineMobShells}), not by this.
 */
public final class OutlineItemHulls
{
    private OutlineItemHulls()
    {}

    /** What an item mesh is kept by: the model and how it is held. */
    private record Key(BakedModel model, ModelTransformationMode mode)
    {}

    /** @return whether the game draws this item with a built-in model (a shield, a trident, a banner, a chest, a head), whose cuboids the outline of a mob collects as it draws */
    public static boolean usesCuboids(ItemStack item, World world)
    {
        if (item.isEmpty())
        {
            return false;
        }

        BakedModel model = MinecraftClient.getInstance().getItemRenderer().getModel(item, world, null, 0);

        return model != null && model.isBuiltin();
    }

    /**
     * Draws the outline of an item form, after the item.
     *
     * @param stack      the stack the item is drawn with
     * @param writeDepth whether the outline writes depth (a draw replayed from a queue leaves it to the queue)
     * @param picking    whether the draw is a picking pass: nothing is drawn
     */
    public static void draw(Form form, ItemStack item, ModelTransformationMode mode, World world, MatrixStack stack, float opacity, float formOpacity, int light, boolean writeDepth, boolean picking)
    {
        if (picking || item.isEmpty())
        {
            return;
        }

        BakedModel model = MinecraftClient.getInstance().getItemRenderer().getModel(item, world, null, 0);

        if (model == null || model.isBuiltin())
        {
            return;
        }

        OutlineRecordedHulls.draw(form, new Key(model, mode), () -> record(item, mode, world), true, VanillaFormColorPass.ITEM, stack, opacity, formOpacity, light, writeDepth, false);
    }

    /** The hull (or the sprite) of the item drawn flat into the silhouette of a group of forms that is being made (see {@link OutlineRecordedHulls#drawIntoMask}). */
    public static void drawIntoMask(ItemStack item, ModelTransformationMode mode, World world, MatrixStack stack)
    {
        if (item.isEmpty())
        {
            return;
        }

        BakedModel model = MinecraftClient.getInstance().getItemRenderer().getModel(item, world, null, 0);

        if (model != null && !model.isBuiltin())
        {
            OutlineRecordedHulls.drawIntoMask(new Key(model, mode), () -> record(item, mode, world), true, stack);
        }
    }

    /** The hull of the item in the silhouette of the Visual outlines, when the form submits its draw (see {@link OutlineRecordedHulls#capture}). */
    public static void capture(Form form, ItemStack item, ModelTransformationMode mode, World world, MatrixStack stack)
    {
        if (item.isEmpty())
        {
            return;
        }

        BakedModel model = MinecraftClient.getInstance().getItemRenderer().getModel(item, world, null, 0);

        if (model != null && !model.isBuiltin())
        {
            OutlineRecordedHulls.capture(form, new Key(model, mode), () -> record(item, mode, world), true, stack, false);
        }
    }

    /** @return what the game draws for the item, or {@code null} when its renderer fails */
    private static OutlineRecordedMesh record(ItemStack item, ModelTransformationMode mode, World world)
    {
        OutlineRecordedMesh mesh = new OutlineRecordedMesh();
        OutlineTriangleRecorder recorder = new OutlineTriangleRecorder(mesh, true);

        /* The glint writes the item again into its own layers: those are not the item */
        VertexConsumerProvider provider = (layer) -> layer.toString().contains("glint") ? DiscardingVertexConsumer.create() : recorder;

        try
        {
            MinecraftClient.getInstance().getItemRenderer().renderItem(item, mode, LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, new MatrixStack(), provider, world, 0);
        }
        catch (RuntimeException e)
        {
            return null;
        }

        recorder.finish();

        return mesh;
    }
}
