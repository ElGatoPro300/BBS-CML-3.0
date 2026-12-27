package mchorse.bbs_mod.modifiers.geometry;

import mchorse.bbs_mod.forms.renderers.item.ItemLayers;
import mchorse.bbs_mod.forms.renderers.utils.AverageColors;
import mchorse.bbs_mod.mixin.client.ModelPartCuboidAccessor;
import mchorse.bbs_mod.modifiers.color.mask.ColorBounds;
import mchorse.bbs_mod.utils.AABB;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ModelTransformationMode;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.ToIntFunction;

/** Measures what the game draws by itself (items, the parts of its models), as the {@link GeometryPiece.Part} of a bone. Render thread only. */
public final class DrawnParts
{
    /** The ints a vertex takes in the data of a baked quad, which starts with its place. */
    private static final int VERTEX_SIZE = 8;
    /** The most one of the boxes of a model of the game measures more than it says (the outer armor), in pixels. */
    private static final float DILATION = 1F;
    /** An item with no quads of its own (a trident, a shield, a chest) is drawn around there. */
    private static final AABB WHOLE = new AABB(0D, 0D, 0D, 1D, 1D, 1D);

    private static final AABB EMPTY = new AABB(0D, 0D, 0D, 0D, 0D, 0D);

    private static final Map<BakedModel, AABB> ITEMS = new WeakHashMap<>();
    private static final Map<ModelPart.Cuboid, AABB> CUBOIDS = new WeakHashMap<>();

    private DrawnParts()
    {}

    public static void add(List<GeometryPiece.Part> out, String bone, ColorBounds box, Matrix4f matrix)
    {
        add(out, bone, AABB.fromTwoPoints(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()), matrix);
    }

    /** @param matter what there is in the box */
    public static void add(List<GeometryPiece.Part> out, String bone, ColorBounds box, Matrix4f matrix, PieceMatter matter)
    {
        add(out, bone, AABB.fromTwoPoints(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()), matrix, matter);
    }

    public static void add(List<GeometryPiece.Part> out, String bone, AABB box, Matrix4f matrix, PieceMatter matter)
    {
        out.add(new GeometryPiece.Part(bone, box, new Matrix4f(matrix), null, matter));
    }

    public static void add(List<GeometryPiece.Part> out, String bone, AABB box, Matrix4f matrix)
    {
        out.add(new GeometryPiece.Part(bone, box, new Matrix4f(matrix)));
    }

    /**
     * Every cube of a part of a model of the game, as the part is posed now.
     *
     * @param color the one of a cube, packed RGB, or -1 when it cannot be told
     */
    public static void cuboids(List<GeometryPiece.Part> out, String bone, ModelPart part, MatrixStack stack, ToIntFunction<ModelPart.Cuboid> color)
    {
        part.forEachCuboid(stack, (entry, path, index, cuboid) -> add(out, bone, AABB.fromTwoPoints(
            (cuboid.minX - DILATION) / 16F, (cuboid.minY - DILATION) / 16F, (cuboid.minZ - DILATION) / 16F,
            (cuboid.maxX + DILATION) / 16F, (cuboid.maxY + DILATION) / 16F, (cuboid.maxZ + DILATION) / 16F
        ), entry.getPositionMatrix(), new PaintedMatter(() -> color.applyAsInt(cuboid))));
    }

    /** A cube of a model of the game with the size it is drawn with, dilation and all. */
    public static void cuboid(List<GeometryPiece.Part> out, String bone, ModelPart.Cuboid cuboid, Matrix4f matrix, PieceMatter matter)
    {
        AABB box = CUBOIDS.computeIfAbsent(cuboid, DrawnParts::boxOf);

        if (box != EMPTY)
        {
            add(out, bone, box, matrix, matter);
        }
    }

    /** @param stack placed where the item is given to the game to draw it */
    public static void item(List<GeometryPiece.Part> out, String bone, ItemStack item, World world, LivingEntity holder, ModelTransformationMode mode, boolean left, MatrixStack stack)
    {
        item(out, bone, item, world, holder, mode, left, stack, new PaintedMatter(() -> AverageColors.item(item, Color.white())));
    }

    /** @param matter {@code null} for an item that is the form */
    public static void item(List<GeometryPiece.Part> out, String bone, ItemStack item, World world, LivingEntity holder, ModelTransformationMode mode, boolean left, MatrixStack stack, PieceMatter matter)
    {
        if (item.isEmpty())
        {
            return;
        }

        item(out, bone, ItemLayers.of(item, world, holder, mode, left), mode, left, stack, matter);
    }

    /** Each layer of an item has a model of its own. */
    public static void item(List<GeometryPiece.Part> out, String bone, List<ItemLayers.Layer> layers, ModelTransformationMode mode, boolean left, MatrixStack stack, PieceMatter matter)
    {
        for (ItemLayers.Layer layer : layers)
        {
            stack.push();

            try
            {
                layer.model().getTransformation().getTransformation(mode).apply(left, stack);
                stack.translate(-0.5F, -0.5F, -0.5F);
                add(out, bone, layer.special() ? WHOLE : ITEMS.computeIfAbsent(layer.model(), DrawnParts::boxOf), stack.peek().getPositionMatrix(), matter);
            }
            finally
            {
                stack.pop();
            }
        }
    }

    private static AABB boxOf(ModelPart.Cuboid cuboid)
    {
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (ModelPart.Quad quad : ((ModelPartCuboidAccessor) cuboid).bbs$sides())
        {
            for (ModelPart.Vertex vertex : quad.vertices())
            {
                min.min(vertex.pos());
                max.max(vertex.pos());
            }
        }

        return min.x > max.x ? EMPTY : AABB.fromTwoPoints(min.x / 16F, min.y / 16F, min.z / 16F, max.x / 16F, max.y / 16F, max.z / 16F);
    }

    private static AABB boxOf(BakedModel model)
    {
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, Random.create(42L)));

        for (Direction side : Direction.values())
        {
            quads.addAll(model.getQuads(null, side, Random.create(42L)));
        }

        for (BakedQuad quad : quads)
        {
            int[] data = quad.getVertexData();

            for (int i = 0; i + 2 < data.length; i += VERTEX_SIZE)
            {
                Vector3f vertex = new Vector3f(Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]), Float.intBitsToFloat(data[i + 2]));

                min.min(vertex);
                max.max(vertex);
            }
        }

        return min.x > max.x ? WHOLE : AABB.fromTwoPoints(min.x, min.y, min.z, max.x, max.y, max.z);
    }
}
