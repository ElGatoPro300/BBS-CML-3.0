package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.trim.ArmorTrim;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Armor of a soft form in the soft queue, sorted per cube. Every cube of the
 * parts becomes one queue entry per layer of {@link SoftArmorPolicy.Layer},
 * all at the eye distance of the center of the cube and told apart by the
 * tie-break, so a cube is drawn inner trim, armor, outer trim, glint and the
 * cubes are drawn far to near together with the limbs of the form.
 */
final class SoftArmorDeferred
{
    private SoftArmorDeferred()
    {}

    /** What the draws share: the wearer, the stack the pack ids come from, and how the piece is drawn. */
    record Piece(IEntity entity, ItemStack stack, int light, float alpha, boolean ui, List<SoftArmorPass.Surface> surfaces, Sprite trim, ArmorTrim trimData, boolean glint)
    {}

    /** One cube of one part with the matrices it is drawn with in one layer. */
    private record Cube(String id, ModelPart.Cuboid cuboid, Matrix4f position, Matrix3f normal)
    {}

    /** @return whether the piece was queued and must not be drawn live */
    static boolean tryDefer(List<ModelPart> parts, MatrixStack matrices, Piece piece)
    {
        boolean depthWrite = SoftArmorPolicy.writesDepth(piece.alpha());
        Map<String, Double> distances = new HashMap<>();
        Map<SoftArmorPolicy.Layer, List<Cube>> layers = new HashMap<>();

        for (SoftArmorPolicy.Layer layer : SoftArmorPolicy.Layer.values())
        {
            if (!hasLayer(layer, piece))
            {
                continue;
            }

            layers.put(layer, collect(parts, matrices, layer, layer == SoftArmorPolicy.Layer.BASE ? distances : null));
        }

        /* The base is always there, and it holds the distances. */
        if (distances.isEmpty())
        {
            return false;
        }

        boolean queued = false;

        for (Map.Entry<SoftArmorPolicy.Layer, List<Cube>> entry : layers.entrySet())
        {
            SoftArmorPolicy.Layer layer = entry.getKey();

            for (Cube cube : entry.getValue())
            {
                SoftSortKey key = SoftSortKey.of(0D, distances.getOrDefault(cube.id(), 0D)).withTieBreak(layer.tieBreak());
                boolean writes = depthWrite && layer != SoftArmorPolicy.Layer.GLINT;

                queued |= SoftFlatDraw.tryDefer(piece.alpha(), piece.ui(), false, writes, key, () -> replay(layer, cube, piece, depthWrite));
            }
        }

        return queued;
    }

    private static boolean hasLayer(SoftArmorPolicy.Layer layer, Piece piece)
    {
        return switch (layer)
        {
            case TRIM_INNER, TRIM_OUTER -> piece.trim() != null;
            case BASE -> !piece.surfaces().isEmpty();
            case GLINT -> piece.glint() && SoftArmorPolicy.glintVisible(piece.alpha());
        };
    }

    /** The cubes of the parts at the scale of a layer; for the base also their eye distance. */
    private static List<Cube> collect(List<ModelPart> parts, MatrixStack matrices, SoftArmorPolicy.Layer layer, Map<String, Double> distances)
    {
        List<Cube> cubes = new ArrayList<>();
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix());

        for (int i = 0; i < parts.size(); i++)
        {
            int part = i;

            matrices.push();
            matrices.scale(layer.scale(), layer.scale(), layer.scale());
            parts.get(i).forEachCuboid(matrices, (entry, path, index, cuboid) ->
            {
                String id = part + "/" + path + "/" + index;

                cubes.add(new Cube(id, cuboid, new Matrix4f(entry.getPositionMatrix()), new Matrix3f(entry.getNormalMatrix())));

                if (distances != null)
                {
                    Vector3f center = new Vector3f((cuboid.minX + cuboid.maxX) / 32F, (cuboid.minY + cuboid.maxY) / 32F, (cuboid.minZ + cuboid.maxZ) / 32F);
                    Vector3f position = new Matrix4f(eye).mul(entry.getPositionMatrix()).transformPosition(center);

                    distances.put(id, SoftSortKey.lengthSq(position.x, position.y, position.z));
                }
            });
            matrices.pop();
        }

        return cubes;
    }

    /** Draws one layer of one cube when the queue is flushed. */
    private static void replay(SoftArmorPolicy.Layer layer, Cube cube, Piece piece, boolean depthWrite)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        MatrixStack stack = new MatrixStack();

        stack.peek().getPositionMatrix().set(cube.position());
        stack.peek().getNormalMatrix().set(cube.normal());

        try (RenderStateGuard guard = new RenderStateGuard(); IrisArmorHooks.Scope ignored = IrisArmorHooks.beginEquippedItem(piece.entity(), piece.stack()))
        {
            if (!piece.ui())
            {
                BBSRendering.setupMatchingWorldDiffuseLighting();
            }

            CustomVertexConsumerProvider.hijackVertexFormat((l) -> RenderSystem.enableBlend());

            boolean trim = layer == SoftArmorPolicy.Layer.TRIM_INNER || layer == SoftArmorPolicy.Layer.TRIM_OUTER;

            if (trim)
            {
                IrisArmorHooks.beginTrim(piece.trimData());
            }

            try
            {
                for (SoftArmorPass.Surface surface : layer == SoftArmorPolicy.Layer.BASE ? piece.surfaces() : Collections.<SoftArmorPass.Surface>singletonList(null))
                {
                    VertexConsumer consumer = SoftArmorPass.consumer(layer, consumers, surface, piece.trim(), piece.alpha(), depthWrite);

                    if (layer == SoftArmorPolicy.Layer.GLINT)
                    {
                        SoftArmorPass.glintColor(piece.alpha());
                    }

                    cube.cuboid().renderCuboid(stack.peek(), consumer, piece.light(), OverlayTexture.DEFAULT_UV, 0xFFFFFFFF);
                    consumers.draw();
                }
            }
            finally
            {
                if (trim)
                {
                    IrisArmorHooks.endTrim();
                }
            }
        }
        finally
        {
            CustomVertexConsumerProvider.clearRunnables();
        }
    }
}
