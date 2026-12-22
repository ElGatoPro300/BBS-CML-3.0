package mchorse.bbs_mod.client.rendering.armor;

import mchorse.bbs_mod.rendering.armor.GlintTexelRects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

/**
 * The glint of an armor cube restricted to where its texture has something. The faces of the cube are cut into the
 * rectangles of opaque texels of the armor texture (read once, cached per cube and texture) and only those are
 * drawn with the glint, with the UV of the armor texture, so the animation of the glint stays continuous. Used
 * where the vanilla glint cannot be masked by depth (a soft armor writes none) and the BBS glint program cannot be
 * used (a shader pack).
 */
public final class ArmorGlintMesh
{
    private static final int OPAQUE = 26;

    private static final Map<ModelPart.Cube, Map<Identifier, float[]>> CACHE = new WeakHashMap<>();

    private ArmorGlintMesh()
    {}

    /** Drops what was cached (the textures may have changed). */
    public static void clear()
    {
        CACHE.clear();
    }

    /**
     * @return whether the mesh was written; {@code false} when the texture cannot be read, and the caller draws the whole cube
     */
    public static boolean emit(ModelPart.Cube cuboid, PoseStack.Pose entry, Identifier texture, VertexConsumer out)
    {
        BentCuboid bent = cuboid instanceof BentCuboid found ? found : null;
        ModelPart.Cube source = bent == null ? cuboid : bent.getSource();
        float[] mesh = CACHE.computeIfAbsent(source, (key) -> new HashMap<>()).computeIfAbsent(texture, (id) -> build(source, id));

        if (mesh.length == 0)
        {
            return false;
        }

        if (bent != null)
        {
            mesh = bent.bend(mesh);
        }

        Matrix4f matrix = entry.pose();
        Vector3f position = new Vector3f();

        for (int i = 0; i < mesh.length; i += 5)
        {
            matrix.transformPosition(mesh[i], mesh[i + 1], mesh[i + 2], position);

            out.addVertex(position.x, position.y, position.z);
            out.setUv(mesh[i + 3], mesh[i + 4]);
        }

        return true;
    }

    /** Five floats per vertex (x, y, z, u, v), four vertices per quad; empty when the texture cannot be read. */
    private static float[] build(ModelPart.Cube cuboid, Identifier texture)
    {
        NativeImage image = read(texture);

        if (image == null)
        {
            return new float[0];
        }

        int width = image.getWidth();
        int height = image.getHeight();
        boolean[] opaque = new boolean[width * height];

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                opaque[y * width + x] = (image.getPixel(x, y) >>> 24) >= OPAQUE;
            }
        }

        image.close();

        List<float[]> quads = record(cuboid).quads;
        List<Float> out = new ArrayList<>();

        for (float[] quad : quads)
        {
            cut(quad, opaque, width, height, out);
        }

        float[] mesh = new float[out.size()];

        for (int i = 0; i < mesh.length; i++)
        {
            mesh[i] = out.get(i);
        }

        return mesh;
    }

    private static NativeImage read(Identifier texture)
    {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(texture);

        if (resource.isEmpty())
        {
            return null;
        }

        try (InputStream stream = resource.get().open())
        {
            return NativeImage.read(stream);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /** The quads of the cube in its own space: four vertices of five floats each. */
    static Recorder record(ModelPart.Cube cuboid)
    {
        Recorder recorder = new Recorder();

        cuboid.compile(new PoseStack().last(), recorder, 0, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        return recorder;
    }

    /** Cuts one quad (axis-aligned in UV) into rectangles of opaque texels, keeping the vertex order of the quad. */
    private static void cut(float[] quad, boolean[] opaque, int width, int height, List<Float> out)
    {
        float uMin = Float.MAX_VALUE;
        float uMax = -Float.MAX_VALUE;
        float vMin = Float.MAX_VALUE;
        float vMax = -Float.MAX_VALUE;

        for (int i = 0; i < 4; i++)
        {
            uMin = Math.min(uMin, quad[i * 5 + 3]);
            uMax = Math.max(uMax, quad[i * 5 + 3]);
            vMin = Math.min(vMin, quad[i * 5 + 4]);
            vMax = Math.max(vMax, quad[i * 5 + 4]);
        }

        if (uMax - uMin < 0.00001F || vMax - vMin < 0.00001F)
        {
            return;
        }

        int x0 = Math.round(uMin * width);
        int x1 = Math.round(uMax * width);
        int y0 = Math.round(vMin * height);
        int y1 = Math.round(vMax * height);

        for (int[] rect : GlintTexelRects.merge(opaque, width, height, x0, y0, x1, y1))
        {
            for (int i = 0; i < 4; i++)
            {
                boolean right = Math.abs(quad[i * 5 + 3] - uMax) < Math.abs(quad[i * 5 + 3] - uMin);
                boolean bottom = Math.abs(quad[i * 5 + 4] - vMax) < Math.abs(quad[i * 5 + 4] - vMin);
                float u = (right ? rect[2] : rect[0]) / (float) width;
                float v = (bottom ? rect[3] : rect[1]) / (float) height;
                float s = (u - uMin) / (uMax - uMin);
                float t = (v - vMin) / (vMax - vMin);
                float[] p = position(quad, uMin, uMax, vMin, vMax, s, t);

                out.add(p[0]);
                out.add(p[1]);
                out.add(p[2]);
                out.add(u);
                out.add(v);
            }
        }
    }

    /** The position on the quad at the fractions s (along U) and t (along V) of its UV rectangle. */
    private static float[] position(float[] quad, float uMin, float uMax, float vMin, float vMax, float s, float t)
    {
        float[][] corner = new float[4][];

        for (int i = 0; i < 4; i++)
        {
            boolean right = Math.abs(quad[i * 5 + 3] - uMax) < Math.abs(quad[i * 5 + 3] - uMin);
            boolean bottom = Math.abs(quad[i * 5 + 4] - vMax) < Math.abs(quad[i * 5 + 4] - vMin);

            corner[(bottom ? 2 : 0) + (right ? 1 : 0)] = new float[] {quad[i * 5], quad[i * 5 + 1], quad[i * 5 + 2]};
        }

        float[] result = new float[3];

        for (int k = 0; k < 3; k++)
        {
            float top = corner[0][k] + (corner[1][k] - corner[0][k]) * s;
            float low = corner[2][k] + (corner[3][k] - corner[2][k]) * s;

            result[k] = top + (low - top) * t;
        }

        return result;
    }

    /** Collects the vertices a model part cuboid writes. */
    static final class Recorder implements VertexConsumer
    {
        final List<float[]> quads = new ArrayList<>();
        final List<Vector3f> normals = new ArrayList<>();
        private final float[] quad = new float[20];
        private int count;

        @Override
        public VertexConsumer setUv3(float u, float v)
        {
            /* Glint extraction records only positions and the base texture coordinates. */
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width)
        {
            return this;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z)
        {
            this.quad[this.count * 5] = x;
            this.quad[this.count * 5 + 1] = y;
            this.quad[this.count * 5 + 2] = z;

            return this;
        }

        @Override
        public VertexConsumer setColor(int color)
        {
            return this.setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v)
        {
            this.quad[this.count * 5 + 3] = u;
            this.quad[this.count * 5 + 4] = v;

            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v)
        {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z)
        {
            this.count += 1;

            if (this.count == 4)
            {
                this.quads.add(this.quad.clone());
                this.normals.add(new Vector3f(x, y, z));
                this.count = 0;
            }

            return this;
        }
    }
}
