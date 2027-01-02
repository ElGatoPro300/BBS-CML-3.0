package mchorse.bbs_mod.cubic.render.vanilla;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.RenderStateGuard;
import mchorse.bbs_mod.client.rendering.armor.ArmorGlintMesh;
import mchorse.bbs_mod.client.rendering.armor.ArmorPiece;
import mchorse.bbs_mod.client.rendering.soft.SoftFlatDraw;
import mchorse.bbs_mod.forms.CustomVertexConsumerProvider;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.platform.ModelDraws;
import mchorse.bbs_mod.platform.WornTrim;
import mchorse.bbs_mod.rendering.armor.SoftArmorPolicy;
import mchorse.bbs_mod.rendering.soft.SoftSortKey;
import mchorse.bbs_mod.utils.iris.IrisArmorHooks;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.world.item.ItemStack;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Armor of a soft form in the soft queue, sorted per cube. Every cube of the
 * parts becomes one queue entry per layer of {@link SoftArmorPolicy.Layer}.
 * The far faces (armor and inner trim) sort behind the center of the cube and
 * the near faces (armor, outer trim, glint) in front of it, so the limb the
 * armor encloses, which has the same center, is drawn between them.
 */
final class SoftArmorDeferred
{
    /** How far outside the cube a piece of limb still counts as enclosed, in blocks (two pixels). */
    private static final float ENCLOSE_MARGIN = 2F / 16F;

    private SoftArmorDeferred()
    {}

    /** What the draws share: the wearer, the stack the pack ids come from, and how the piece is drawn. */
    record Piece(IEntity entity, ItemStack stack, int light, float alpha, boolean ui, List<SoftArmorPolicy.LimbPoint> limbs, List<SoftArmorPass.Surface> surfaces, PalettedTextureManager.Handle trim, WornTrim trimData, boolean glint)
    {}

    /** One cube of one part with the matrices it is drawn with in one layer. */
    private record Cube(String id, ModelPart.Cube cuboid, Matrix4f position, Matrix3f normal)
    {}

    /** The eye distance of the center of a cube and the half of its largest side, in eye units. */
    private record Extent(double distance, double halfSize, double halfFull, double enclosedMinSq, double enclosedMaxSq, double[] othersSq)
    {}

    /** @return whether the piece was queued and must not be drawn live */
    static boolean tryDefer(List<ArmorPiece> parts, PoseStack matrices, Piece piece)
    {
        boolean depthWrite = SoftArmorPolicy.writesDepth(piece.alpha());
        GeometryStream stream = FormUtilsClient.getProvider().getStream();
        Map<String, Extent> extents = new HashMap<>();
        Map<SoftArmorPolicy.Layer, List<Cube>> layers = new HashMap<>();

        for (SoftArmorPolicy.Layer layer : SoftArmorPolicy.Layer.values())
        {
            if (hasLayer(layer, piece))
            {
                layers.put(layer, collect(parts, matrices, layer, layer == SoftArmorPolicy.Layer.BASE_FRONT ? extents : null, piece.limbs(), stream));
            }
        }

        /* The near base is always there, and it holds the extents. */
        if (extents.isEmpty())
        {
            return false;
        }

        boolean queued = false;

        if (SoftArmorDebug.ON)
        {
            StringBuilder units = new StringBuilder();

            for (SoftArmorPolicy.LimbPoint limb : piece.limbs())
            {
                units.append(limb.bone()).append(limb.own() ? "*" : "").append('=').append(String.format("%.3f", limb.distanceSq())).append(' ');
            }

            SoftArmorDebug.log("limb pieces (squared eye distance, * = the bone of this armor): {}", units);
        }

        if (SoftArmorDebug.ON)
        {
            SoftArmorDebug.log("queue piece wearer={} item={} alpha={} ui={} cubes={} layers={}", System.identityHashCode(piece.entity()), piece.stack().getItem(), piece.alpha(), piece.ui(), extents.size(), layers.keySet());
        }

        for (Map.Entry<SoftArmorPolicy.Layer, List<Cube>> entry : layers.entrySet())
        {
            SoftArmorPolicy.Layer layer = entry.getKey();

            for (Cube cube : entry.getValue())
            {
                Extent extent = extents.get(cube.id());
                boolean enclosing = !Double.isNaN(extent.enclosedMinSq());
                double distanceSq = SoftArmorPolicy.layerKeySq(layer, extent.distance(), extent.halfSize(), extent.halfFull(), extent.enclosedMinSq(), extent.enclosedMaxSq(), extent.othersSq());
                SoftSortKey key = SoftSortKey.of(0D, distanceSq).withTieBreak(SoftArmorPolicy.layerTieBreak(layer, enclosing));
                boolean writes = depthWrite && layer != SoftArmorPolicy.Layer.GLINT;

                if (SoftArmorDebug.ON && layer == SoftArmorPolicy.Layer.BASE_FRONT)
                {
                    SoftArmorDebug.log("cube {} center={} halfFull={} enclosed=[{}, {}] others={} -> far={} near={}", cube.id(), String.format("%.3f", extent.distance()), String.format("%.3f", extent.halfFull()),
                        extent.enclosedMinSq(), extent.enclosedMaxSq(), extent.othersSq().length,
                        SoftArmorPolicy.layerKeySq(SoftArmorPolicy.Layer.BASE_BACK, extent.distance(), extent.halfSize(), extent.halfFull(), extent.enclosedMinSq(), extent.enclosedMaxSq(), extent.othersSq()), distanceSq);
                }

                queued |= SoftFlatDraw.tryDefer(piece.alpha(), piece.ui(), false, writes, key, () -> replay(layer, cube, piece, depthWrite, stream));
            }
        }

        return queued;
    }

    private static boolean hasLayer(SoftArmorPolicy.Layer layer, Piece piece)
    {
        return switch (layer)
        {
            case TRIM_INNER, TRIM_OUTER -> piece.trim() != null;
            case BASE_BACK, BASE_FRONT -> !piece.surfaces().isEmpty();
            case GLINT -> piece.glint() && SoftArmorPolicy.glintVisible(piece.alpha());
        };
    }

    /** The cubes of the parts at the scale of a layer; for the near base also their extents in the eye space. */
    private static List<Cube> collect(List<ArmorPiece> parts, PoseStack matrices, SoftArmorPolicy.Layer layer, Map<String, Extent> extents, List<SoftArmorPolicy.LimbPoint> limbs, GeometryStream stream)
    {
        List<Cube> cubes = new ArrayList<>();
        Matrix4f eye = new Matrix4f(RenderSystem.getModelViewMatrix());

        for (int i = 0; i < parts.size(); i++)
        {
            int part = i;

            parts.get(i).forEachCuboid(matrices, layer.scale(), (entry, path, index, cuboid) ->
            {
                String id = part + "/" + path + "/" + index;

                cubes.add(new Cube(id, cuboid, new Matrix4f(entry.pose()), new Matrix3f(entry.normal())));

                if (extents != null)
                {
                    Matrix4f drawn = stream == null ? entry.pose() : stream.follow(entry.pose(), centerOf(cuboid));

                    extents.put(id, extent(new Matrix4f(eye).mul(drawn), cuboid, limbs));
                }
            });
        }

        return cubes;
    }

    private static Vector3f centerOf(ModelPart.Cube cuboid)
    {
        return new Vector3f((cuboid.minX + cuboid.maxX) / 32F, (cuboid.minY + cuboid.maxY) / 32F, (cuboid.minZ + cuboid.maxZ) / 32F);
    }

    private static Extent extent(Matrix4f toEye, ModelPart.Cube cuboid, List<SoftArmorPolicy.LimbPoint> limbs)
    {
        Vector3f center = toEye.transformPosition(centerOf(cuboid));
        double distance = Math.sqrt(SoftSortKey.lengthSq(center.x, center.y, center.z));
        Vector3f ray = distance > 0.000001D ? new Vector3f(center).div((float) distance) : new Vector3f(0F, 0F, -1F);
        double half = 0D;

        half += Math.abs(toEye.transformDirection(new Vector3f((cuboid.maxX - cuboid.minX) / 32F, 0F, 0F)).dot(ray));
        half += Math.abs(toEye.transformDirection(new Vector3f(0F, (cuboid.maxY - cuboid.minY) / 32F, 0F)).dot(ray));
        half += Math.abs(toEye.transformDirection(new Vector3f(0F, 0F, (cuboid.maxZ - cuboid.minZ) / 32F)).dot(ray));

        /* The limb pieces, of any bone, that are inside the cube (a margin of two pixels): the armor encloses them. The armor attaches to
         * bones of its own (anchors without cubes), so the limb it dresses is found by where it is, not by the name of its bone. */
        Matrix4f toCube = new Matrix4f(toEye).invert();
        double min = Double.NaN;
        double max = Double.NaN;
        List<Double> others = new ArrayList<>();

        for (SoftArmorPolicy.LimbPoint limb : limbs)
        {
            Vector3f local = toCube.transformPosition(new Vector3f((float) limb.x(), (float) limb.y(), (float) limb.z()));

            if (local.x >= cuboid.minX / 16F - ENCLOSE_MARGIN && local.x <= cuboid.maxX / 16F + ENCLOSE_MARGIN
                && local.y >= cuboid.minY / 16F - ENCLOSE_MARGIN && local.y <= cuboid.maxY / 16F + ENCLOSE_MARGIN
                && local.z >= cuboid.minZ / 16F - ENCLOSE_MARGIN && local.z <= cuboid.maxZ / 16F + ENCLOSE_MARGIN)
            {
                double sq = limb.distanceSq();

                min = Double.isNaN(min) ? sq : Math.min(min, sq);
                max = Double.isNaN(max) ? sq : Math.max(max, sq);
            }
            else
            {
                others.add(limb.distanceSq());
            }
        }

        /* Half of the half extent: the middle of the far half and of the near half, not their outer edge. */
        return new Extent(distance, half * 0.5D, half, min, max, others.stream().mapToDouble(Double::doubleValue).toArray());
    }

    /** Draws one layer of one cube when the queue is flushed. */
    private static void replay(SoftArmorPolicy.Layer layer, Cube cube, Piece piece, boolean depthWrite, GeometryStream stream)
    {
        FormUtilsClient.getProvider().deforming(stream, () -> replay(layer, cube, piece, depthWrite));
    }

    private static void replay(SoftArmorPolicy.Layer layer, Cube cube, Piece piece, boolean depthWrite)
    {
        CustomVertexConsumerProvider consumers = FormUtilsClient.getProvider();
        PoseStack stack = new PoseStack();

        stack.last().pose().set(cube.position());
        stack.last().normal().set(cube.normal());

        try (RenderStateGuard guard = new RenderStateGuard(); IrisArmorHooks.Scope ignored = IrisArmorHooks.beginEquippedItem(piece.entity(), piece.stack()))
        {
            if (SoftArmorDebug.ON)
            {
                SoftArmorDebug.log("replay layer={} cube={} item={} alpha={} cull(before)={} depthMask={}", layer, cube.id(), piece.stack().getItem(), piece.alpha(), GL11.glIsEnabled(GL11.GL_CULL_FACE), GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK));
            }

            /* The culled layers (RenderPhase.ENABLE_CULLING) do not switch culling on, they only keep it: with the model
             * culling off the far and the near layer would each draw both faces, doubling every face. */
            GlState.enableCull();

            if (!piece.ui())
            {
                BBSRendering.setupMatchingWorldDiffuseLighting();
            }

            CustomVertexConsumerProvider.hijackVertexFormat((l) -> GlState.enableBlend());

            if (layer.isTrim())
            {
                IrisArmorHooks.beginTrim(piece.trimData());
            }

            try
            {
                for (SoftArmorPass.Surface surface : SoftArmorPass.perSurface(layer) ? piece.surfaces() : Collections.<SoftArmorPass.Surface>singletonList(null))
                {
                    VertexConsumer consumer = SoftArmorPass.consumer(layer, consumers, surface, piece.trim(), piece.alpha(), depthWrite);

                    if (layer == SoftArmorPolicy.Layer.GLINT)
                    {
                        SoftArmorPass.glintColor(piece.alpha());

                        /* Under a shader pack the glint has no mask: cut it to the opaque texels of the armor texture. */
                        if (BBSRendering.isIrisShadersEnabled() && ArmorGlintMesh.emit(cube.cuboid(), stack.last(), surface.texture(), consumer))
                        {
                            consumers.endBatch();

                            continue;
                        }
                    }

                    ModelDraws.compile(cube.cuboid(), stack.last(), consumer, piece.light(), OverlayTexture.NO_OVERLAY);
                    consumers.endBatch();
                }
            }
            finally
            {
                if (layer.isTrim())
                {
                    IrisArmorHooks.endTrim();
                }
            }
        }
        finally
        {
            /* The color of the last consumer must not reach the vertices that other draws write. */
            RecolorVertexConsumer.clearActiveColor();
            CustomVertexConsumerProvider.clearRunnables();
        }
    }
}
