import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFaceSelection;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineFlatShell;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineShellBuilder;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks the geometry of the shell of a cube without a graphics context: where its vertices stand compared with the ones the
 * body draws, which way its triangles face, how far it stands from the cube, and which side each face belongs to.
 */
public class OutlineShellCheck
{
    private static int failures;

    private static void check(boolean condition, String name)
    {
        if (!condition)
        {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    private static String key(Vector3f v)
    {
        return String.format("%.4f,%.4f,%.4f", v.x + 0F, v.y + 0F, v.z + 0F).replace("-0.0000", "0.0000");
    }

    private static Matrix4f bodyMatrix(ModelCube cube)
    {
        /* What CubicCubeRenderer does with a cube */
        return new Matrix4f()
            .translate(cube.pivot.x / 16F, cube.pivot.y / 16F, cube.pivot.z / 16F)
            .rotateZ((float) Math.toRadians(cube.rotate.z))
            .rotateY((float) Math.toRadians(cube.rotate.y))
            .rotateX((float) Math.toRadians(cube.rotate.x))
            .translate(-cube.pivot.x / 16F, -cube.pivot.y / 16F, -cube.pivot.z / 16F);
    }

    private static float[][] emit(Method emit, ModelCube cube, float inflate) throws Exception
    {
        return emit(emit, cube, inflate, false);
    }

    private static float[][] emit(Method emit, ModelCube cube, float inflate, boolean plainUv) throws Exception
    {
        float[] vertices = new float[108];
        float[] normals = new float[108];
        float[] texCoords = new float[72];
        Object next = emit.invoke(null, cube, inflate, new boolean[] {true, true, true, true, true, true}, plainUv, false, vertices, normals, texCoords, 0);

        check(((Integer) next) == 36, "a cube makes 36 vertices (6 faces, 2 triangles each)");

        return new float[][] {vertices, normals, texCoords};
    }

    private static void checkCube(Method emit, ModelCube cube, String label) throws Exception
    {
        cube.setupBoxUV(new Vector2f(0F, 0F), false);
        cube.generateQuads(64, 64);

        Matrix4f matrix = bodyMatrix(cube);

        /* The corners of the body, as the body draws them */
        Set<String> body = new HashSet<>();

        for (ModelQuad quad : cube.quads)
        {
            for (ModelVertex vertex : quad.vertices)
            {
                body.add(key(matrix.transformPosition(new Vector3f(vertex.vertex))));
            }
        }

        float[][] shell = emit(emit, cube, 0F);
        Set<String> corners = new HashSet<>();

        for (int i = 0; i < 36; i++)
        {
            corners.add(key(new Vector3f(shell[0][i * 3], shell[0][i * 3 + 1], shell[0][i * 3 + 2])));
        }

        check(body.size() == 8 && corners.equals(body), label + ": with no inflate the shell has the corners of the body, with the same transform");

        /* Every triangle faces into the box: its normal points to the center, and it is the normal that is stored */
        Vector3f center = matrix.transformPosition(new Vector3f(
            (cube.origin.x + cube.size.x / 2F) / 16F, (cube.origin.y + cube.size.y / 2F) / 16F, (cube.origin.z + cube.size.z / 2F) / 16F
        ));
        boolean inward = true;
        boolean stored = true;

        for (int t = 0; t < 12; t++)
        {
            Vector3f p0 = new Vector3f(shell[0][t * 9], shell[0][t * 9 + 1], shell[0][t * 9 + 2]);
            Vector3f p1 = new Vector3f(shell[0][t * 9 + 3], shell[0][t * 9 + 4], shell[0][t * 9 + 5]);
            Vector3f p2 = new Vector3f(shell[0][t * 9 + 6], shell[0][t * 9 + 7], shell[0][t * 9 + 8]);
            Vector3f normal = new Vector3f(p1).sub(p0).cross(new Vector3f(p2).sub(p0)).normalize();

            inward &= normal.dot(new Vector3f(center).sub(p0)) > 0F;
            stored &= normal.distance(new Vector3f(shell[1][t * 9], shell[1][t * 9 + 1], shell[1][t * 9 + 2])) < 0.001F;
        }

        check(inward, label + ": every triangle of the shell faces into the box, so culling the back faces keeps the far side");
        check(stored, label + ": the stored normal is the one of the triangle");

        /* Inflate: in the space of the cube the box stands that far from the cube on every side */
        float width = 2F;
        float[][] wide = emit(emit, cube, width);
        Matrix4f inverse = new Matrix4f(matrix).invert();
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);

        for (int i = 0; i < 36; i++)
        {
            Vector3f local = inverse.transformPosition(new Vector3f(wide[0][i * 3], wide[0][i * 3 + 1], wide[0][i * 3 + 2]));

            min.min(local);
            max.max(local);
        }

        float grow = (cube.inflate + width) / 16F;
        boolean exact = Math.abs(min.x - (cube.origin.x / 16F - grow)) < 0.0001F
            && Math.abs(min.y - (cube.origin.y / 16F - grow)) < 0.0001F
            && Math.abs(min.z - (cube.origin.z / 16F - grow)) < 0.0001F
            && Math.abs(max.x - ((cube.origin.x + cube.size.x) / 16F + grow)) < 0.0001F
            && Math.abs(max.y - ((cube.origin.y + cube.size.y) / 16F + grow)) < 0.0001F
            && Math.abs(max.z - ((cube.origin.z + cube.size.z) / 16F + grow)) < 0.0001F;

        check(exact, label + ": the shell stands the width plus the inflate of the cube away from it on every side");

        /* Each face of the cube has its own index, in the order of the sides */
        boolean sides = true;

        for (int face = 0; face < 6; face++)
        {
            for (int v = 0; v < 6; v++)
            {
                /* The own program decodes it: the u carries twice the side, and the rest is the u of the texture */
                float u = shell[2][(face * 6 + v) * 2];

                sides &= (int) Math.floor((u + 0.5F) * 0.5F) == face;
            }
        }

        check(sides, label + ": the six vertices of each face carry the index of that side");

        /* The UV of a face are the ones of the opposite face of the cube, corner by corner (the same place seen along the normal) */
        float[][] plainShell = emit(emit, cube, 0F, true);
        boolean opposite = true;
        int[] opposites = {2, 3, 0, 1, 5, 4};
        float[][] normals = {{0F, 0F, -1F}, {1F, 0F, 0F}, {0F, 0F, 1F}, {-1F, 0F, 0F}, {0F, 1F, 0F}, {0F, -1F, 0F}};
        Matrix4f back = new Matrix4f(matrix).invert();

        for (int face = 0; face < 6; face++)
        {
            ModelQuad quad = null;

            for (ModelQuad candidate : cube.quads)
            {
                if (candidate.normal.x == normals[opposites[face]][0] && candidate.normal.y == normals[opposites[face]][1] && candidate.normal.z == normals[opposites[face]][2])
                {
                    quad = candidate;
                }
            }

            int axis = normals[face][0] != 0F ? 0 : normals[face][1] != 0F ? 1 : 2;

            for (int v = 0; v < 6; v++)
            {
                int at = face * 6 + v;
                Vector3f local = back.transformPosition(new Vector3f(plainShell[0][at * 3], plainShell[0][at * 3 + 1], plainShell[0][at * 3 + 2]));
                boolean found = false;

                for (ModelVertex vertex : quad.vertices)
                {
                    boolean same = true;

                    for (int a = 0; a < 3; a++)
                    {
                        same &= a == axis || Math.abs(local.get(a) - vertex.vertex.get(a)) < 0.00001F;
                    }

                    if (same)
                    {
                        found = true;
                        opposite &= Math.abs(plainShell[2][at * 2] - vertex.uv.x) < 0.00001F && Math.abs(plainShell[2][at * 2 + 1] - vertex.uv.y) < 0.00001F;
                    }
                }

                opposite &= found;
            }
        }

        check(opposite, label + ": every vertex of the shell has the UV of the opposite face of the cube at the same place");
    }

    /** A texture held in an array, so the check needs no native library. */
    /** A quad whose four vertices carry these UV (0 to 1 over the texture). */
    private static ModelQuad quad(float[][] uv)
    {
        ModelQuad quad = new ModelQuad();

        for (float[] corner : uv)
        {
            quad.vertex(0F, 0F, 0F, corner[0], corner[1]);
        }

        return quad;
    }

    private static final class Texels implements OutlineFaceSelection.Alpha
    {
        private final int width;
        private final int height;
        private final float[] alpha;

        private Texels(int width, int height)
        {
            this.width = width;
            this.height = height;
            this.alpha = new float[width * height];
        }

        private void fill(int x0, int y0, int x1, int y1)
        {
            for (int y = y0; y < y1; y++)
            {
                for (int x = x0; x < x1; x++)
                {
                    this.alpha[x + y * this.width] = 1F;
                }
            }
        }

        @Override
        public int width()
        {
            return this.width;
        }

        @Override
        public int height()
        {
            return this.height;
        }

        @Override
        public float at(int x, int y)
        {
            return this.alpha[x + y * this.width];
        }
    }

    private static ModelCube cube(float x, float y, float z, float w, float h, float d)
    {
        ModelCube cube = new ModelCube();

        cube.origin.set(x, y, z);
        cube.size.set(w, h, d);

        return cube;
    }

    private static int kept(boolean[] faces)
    {
        int count = 0;

        for (boolean face : faces)
        {
            count += face ? 1 : 0;
        }

        return count;
    }

    private static void checkFilters()
    {
        /* Minimum block size: a small cube buried in a larger one of the group has no shell, one that is not buried keeps it */
        ModelCube big = cube(-4F, 0F, -4F, 8F, 8F, 8F);
        ModelCube inside = cube(-1F, 2F, -1F, 2F, 2F, 2F);
        ModelCube outside = cube(6F, 0F, 6F, 2F, 2F, 2F);
        ModelCube twin = cube(-4F, 0F, -4F, 8F, 8F, 8F);

        boolean[][] buried = OutlineFaceSelection.select(List.of(big, inside, outside), 0.5F, 4F, false, null, 0, 0);

        check(kept(buried[0]) == 6 && kept(buried[1]) == 0 && kept(buried[2]) == 6, "a small cube enclosed by a larger one gets no shell, the larger one and a small one that is not enclosed keep it");
        check(kept(OutlineFaceSelection.select(List.of(big, inside), 0.5F, 0F, false, null, 0, 0)[1]) == 6 && kept(OutlineFaceSelection.select(List.of(big, inside), 0.5F, 2F, false, null, 0, 0)[1]) == 6, "with the filter off, or with a size that the cube reaches, the small cube keeps its shell");
        check(kept(OutlineFaceSelection.select(List.of(big, twin), 0.5F, 100F, false, null, 0, 0)[1]) == 6, "a cube is never enclosed by one that is not larger");

        /* The second layer of a skin: the same size as the first and a larger inflate, which counts as the larger one */
        ModelCube skinBase = cube(0F, 0F, 0F, 8F, 8F, 8F);
        ModelCube skinLayer = cube(0F, 0F, 0F, 8F, 8F, 8F);

        skinLayer.inflate = 0.5F;

        boolean[][] layered = OutlineFaceSelection.select(List.of(skinBase, skinLayer), 0.5F, 9F, false, null, 0, 0);

        check(kept(layered[0]) == 0 && kept(layered[1]) == 6, "the first layer of a skin, enclosed by a second one of the same size and a larger inflate, gets no shell, and the second one keeps its own");

        /* Omit inner faces: the faces of the shell that lie inside a neighbor are the joints */
        ModelCube left = cube(0F, 0F, 0F, 4F, 4F, 4F);
        ModelCube right = cube(4F, 0F, 0F, 4F, 4F, 4F);
        boolean[][] joined = OutlineFaceSelection.select(List.of(left, right), 0.5F, 0F, true, null, 0, 0);

        check(kept(joined[0]) == 5 && !joined[0][1] && kept(joined[1]) == 5 && !joined[1][3], "the faces that meet at the joint of two cubes are left out, every other face is kept");
        check(kept(OutlineFaceSelection.select(List.of(left, right), 0.5F, 0F, false, null, 0, 0)[0]) == 6, "with the option off every face is kept");
        check(kept(OutlineFaceSelection.select(List.of(left), 0.5F, 0F, true, null, 0, 0)[0]) == 6, "a lone cube keeps every face");

        /* Transparency: a face of the shell follows its own face of the cube */
        ModelCube textured = cube(0F, 0F, 0F, 4F, 4F, 4F);

        textured.setupBoxUV(new Vector2f(0F, 0F), false);

        for (int scale = 1; scale <= 2; scale++)
        {
            Texels pixels = new Texels(16 * scale, 16 * scale);

            /* Opaque only where the front of the cube is: x 4 to 8, y 4 to 8 of a 16 by 16 pattern */
            pixels.fill(4 * scale, 4 * scale, 8 * scale, 8 * scale);

            boolean[] faces = OutlineFaceSelection.select(List.of(textured), 0.5F, 0F, false, pixels, 16, 16)[0];

            check(kept(faces) == 1 && faces[0], "scale " + scale + ": only the front face of the shell is kept, the one whose own face is opaque");
        }

        /* A player-like limb: the base cube, and a second layer around it that is empty in the texture */
        ModelCube base = cube(0F, 0F, 0F, 4F, 4F, 4F);
        ModelCube layer = cube(-0.25F, -0.25F, -0.25F, 4.5F, 4.5F, 4.5F);

        base.setupBoxUV(new Vector2f(0F, 0F), false);
        layer.setupBoxUV(new Vector2f(16F, 0F), false);

        Texels skin = new Texels(32, 16);

        skin.fill(0, 0, 16, 16);

        boolean[][] wrapped = OutlineFaceSelection.select(List.of(base, layer), 0.2F, 1F, true, skin, 32, 16);

        check(kept(wrapped[0]) == 6 && kept(wrapped[1]) == 0, "an empty second layer does not bury the base cube, whether by the joints or by the small-block filter, and has no shell itself");
        check(kept(OutlineFaceSelection.select(List.of(base, layer), 0.2F, 0F, true, null, 32, 16)[0]) < 6, "with no texture to look at a layer around a cube still buries it");

        ModelCube bare = cube(0F, 0F, 0F, 4F, 4F, 4F);
        Texels opaque = new Texels(16, 16);

        opaque.fill(0, 0, 16, 16);

        check(kept(OutlineFaceSelection.select(List.of(textured), 0.5F, 0F, false, opaque, 16, 16)[0]) == 6 && kept(OutlineFaceSelection.select(List.of(bare), 0.5F, 0F, false, opaque, 16, 16)[0]) == 0, "an opaque texture keeps every face of a cube that has UV, and a cube without UV (nothing drawn) has none");
        check(kept(OutlineFaceSelection.select(List.of(bare), 0.5F, 0F, false, null, 16, 16)[0]) == 6, "without a texture the transparency is not looked at");
    }

    /** The shell of a rectangle (a billboard, a video, a framebuffer): the box of a plane, grown on every side, turned inside out. */
    private static void checkFlat()
    {
        /* A rectangle of 1 by 0.5 blocks, centered, with its image upside down in v so the corners are told apart (top left, top right, bottom left, bottom right) */
        float[] quad = {-0.5F, 0.25F, 0.5F, 0.25F, -0.5F, -0.25F, 0.5F, -0.25F};
        float[] uv = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};
        float grow = 2F / 16F;

        OutlineFlatShell.Mesh shell = OutlineFlatShell.build(quad, uv, grow, false, true);

        check(shell.count() == 36, "flat shell: a rectangle makes 36 vertices (6 faces, 2 triangles each)");

        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);
        Vector3f center = new Vector3f();

        for (int i = 0; i < 36; i++)
        {
            Vector3f p = new Vector3f(shell.vertices()[i * 3], shell.vertices()[i * 3 + 1], shell.vertices()[i * 3 + 2]);

            min.min(p);
            max.max(p);
        }

        check(Math.abs(min.x - (-0.5F - grow)) < 1.0E-5F && Math.abs(max.x - (0.5F + grow)) < 1.0E-5F
            && Math.abs(min.y - (-0.25F - grow)) < 1.0E-5F && Math.abs(max.y - (0.25F + grow)) < 1.0E-5F,
            "flat shell: it stands the width past every edge of the rectangle");
        check(Math.abs(min.z + grow) < 1.0E-5F && Math.abs(max.z - grow) < 1.0E-5F, "flat shell: seen from the edge it has a thickness of twice the width (the relief of a flat cube)");

        center.set(0F, 0F, 0F);

        boolean inward = true;
        boolean stored = true;

        for (int t = 0; t < 12; t++)
        {
            Vector3f p0 = new Vector3f(shell.vertices()[t * 9], shell.vertices()[t * 9 + 1], shell.vertices()[t * 9 + 2]);
            Vector3f p1 = new Vector3f(shell.vertices()[t * 9 + 3], shell.vertices()[t * 9 + 4], shell.vertices()[t * 9 + 5]);
            Vector3f p2 = new Vector3f(shell.vertices()[t * 9 + 6], shell.vertices()[t * 9 + 7], shell.vertices()[t * 9 + 8]);
            Vector3f normal = new Vector3f(p1).sub(p0).cross(new Vector3f(p2).sub(p0)).normalize();

            inward &= normal.dot(new Vector3f(center).sub(p0)) > 0F;
            stored &= normal.distance(new Vector3f(shell.normals()[t * 9], shell.normals()[t * 9 + 1], shell.normals()[t * 9 + 2])) < 0.001F;
        }

        check(inward, "flat shell: every triangle faces into the box, so culling the back faces keeps the far side");
        check(stored, "flat shell: the stored normal is the one of the triangle");

        boolean sides = true;

        for (int face = 0; face < 6; face++)
        {
            for (int v = 0; v < 6; v++)
            {
                sides &= shell.sides()[face * 6 + v] == face;
            }
        }

        check(sides, "flat shell: the six vertices of each face carry the index of that side");

        /* The rim has area: no face is degenerate while the width is above zero */
        boolean area = true;

        for (int face = 0; face < 6; face++)
        {
            float total = 0F;

            for (int t = 0; t < 2; t++)
            {
                int at = (face * 2 + t) * 3;
                Vector3f p0 = new Vector3f(shell.vertices()[at * 3], shell.vertices()[at * 3 + 1], shell.vertices()[at * 3 + 2]);
                Vector3f p1 = new Vector3f(shell.vertices()[at * 3 + 3], shell.vertices()[at * 3 + 4], shell.vertices()[at * 3 + 5]);
                Vector3f p2 = new Vector3f(shell.vertices()[at * 3 + 6], shell.vertices()[at * 3 + 7], shell.vertices()[at * 3 + 8]);

                total += new Vector3f(p1).sub(p0).cross(new Vector3f(p2).sub(p0)).length() / 2F;
            }

            area &= total > 1.0E-6F;
        }

        check(area, "flat shell: the four rim faces and the two flat ones all have area");

        /* UV kept inside the image: the corners that stand past the edge take the nearest corner of the rectangle */
        boolean inside = true;

        for (int i = 0; i < 36; i++)
        {
            inside &= shell.texCoords()[i * 2] >= -1.0E-5F && shell.texCoords()[i * 2] <= 1.00001F
                && shell.texCoords()[i * 2 + 1] >= -1.0E-5F && shell.texCoords()[i * 2 + 1] <= 1.00001F;
        }

        check(inside, "flat shell: without extrapolation the UV stay inside the image");

        /* With extrapolation the UV go on past the edge, in step with the position (so a shader can read the texels around the rim) */
        OutlineFlatShell.Mesh open = OutlineFlatShell.build(quad, uv, grow, true, true);
        float widest = 0F;

        for (int i = 0; i < 36; i++)
        {
            widest = Math.max(widest, Math.max(Math.abs(open.texCoords()[i * 2] - 0.5F), Math.abs(open.texCoords()[i * 2 + 1] - 0.5F)));
        }

        check(widest > 0.5F, "flat shell: with extrapolation the UV go past the image over the rim");
    }

    /** The boundary of the grown silhouette of a flat part: the walls of its outline follow it. */
    private static void checkContour() throws Exception
    {
        Class<?> contour = Class.forName("mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobContour");
        Method boundary = contour.getDeclaredMethod("boundary", boolean[].class, int.class, int.class, float.class, float.class);

        boundary.setAccessible(true);

        /* One opaque texel: its own square with no width, and a square of two texels grown by half a texel */
        float[] bare = (float[]) boundary.invoke(null, new boolean[] {true}, 1, 1, 0F, 0F);
        float[] grown = (float[]) boundary.invoke(null, new boolean[] {true}, 1, 1, 0.5F, 0.5F);

        check(bare.length == 4 * 4, "contour: a texel with no width has the four sides of its square");
        check(grown.length == 8 * 4, "contour: a texel grown by half a texel is a square of two cells a side, eight segments");

        float lowest = Float.MAX_VALUE;
        float highest = -Float.MAX_VALUE;

        for (float value : grown)
        {
            lowest = Math.min(lowest, value);
            highest = Math.max(highest, value);
        }

        check(Math.abs(lowest + 0.5F) < 1.0E-4F && Math.abs(highest - 1.5F) < 1.0E-4F, "contour: the grown square reaches the width past the texel on every side");

        /* Two texels with a gap of one: grown by a whole texel they join, so the gap is no longer in the boundary */
        float[] apart = (float[]) boundary.invoke(null, new boolean[] {true, false, true}, 3, 1, 0F, 0F);
        float[] joined = (float[]) boundary.invoke(null, new boolean[] {true, false, true}, 3, 1, 1F, 1F);

        check(apart.length == 8 * 4, "contour: two texels with a gap are two squares");
        check(onlyOuter(joined), "contour: texels grown by the gap join into one rectangle, with no edge inside it");

        /* A hole inside the shape: it is an inner edge until the width closes it */
        boolean[] ring = {true, true, true, true, false, true, true, true, true};
        float[] open = (float[]) boundary.invoke(null, ring, 3, 3, 0F, 0F);
        float[] closed = (float[]) boundary.invoke(null, ring, 3, 3, 0.6F, 0.6F);

        check(!onlyOuter(open), "contour: the boundary of a ring has an edge around its hole");
        check(onlyOuter(closed), "contour: a width past the size of the hole closes it");

        /* The area of the grown shape as rectangles: the sheet of the outline */
        Method rects = contour.getDeclaredMethod("rects", boolean[].class, int.class, int.class, float.class, float.class, boolean.class);

        rects.setAccessible(true);

        check(Math.abs(area((float[]) rects.invoke(null, new boolean[] {true}, 1, 1, 0.5F, 0.5F, false)) - 4F) < 1.0E-3F, "contour: a texel grown by half a texel is a sheet of area four");
        check(Math.abs(area((float[]) rects.invoke(null, new boolean[] {true, false, true}, 3, 1, 0.5F, 0.5F, false)) - 8F) < 1.0E-3F, "contour: two texels grown by half a texel, with a gap of one, are one sheet of area eight");
        check(Math.abs(area((float[]) rects.invoke(null, new boolean[] {true}, 1, 1, 0.5F, 0.5F, true)) - 3F) < 1.0E-3F, "contour: a hollow sheet leaves out the texel itself");
        check(Math.abs(area((float[]) rects.invoke(null, ring, 3, 3, 0.6F, 0.6F, false)) - 17.64F) < 1.0E-2F, "contour: a ring grown past its hole is a full sheet, with no rectangle counted twice");
    }

    /** The total area of rectangles given as x0, y0, x1, y1. */
    private static float area(float[] rects)
    {
        float total = 0F;

        for (int i = 0; i < rects.length; i += 4)
        {
            total += (rects[i + 2] - rects[i]) * (rects[i + 3] - rects[i + 1]);
        }

        return total;
    }

    /** Whether every segment lies on the outer rectangle of all of them. */
    private static boolean onlyOuter(float[] segments)
    {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;

        for (int i = 0; i < segments.length; i += 2)
        {
            minX = Math.min(minX, segments[i]);
            maxX = Math.max(maxX, segments[i]);
            minY = Math.min(minY, segments[i + 1]);
            maxY = Math.max(maxY, segments[i + 1]);
        }

        for (int i = 0; i < segments.length; i += 4)
        {
            boolean vertical = Math.abs(segments[i] - segments[i + 2]) < 1.0E-5F;
            float at = vertical ? segments[i] : segments[i + 1];

            if (vertical ? Math.abs(at - minX) > 1.0E-5F && Math.abs(at - maxX) > 1.0E-5F : Math.abs(at - minY) > 1.0E-5F && Math.abs(at - maxY) > 1.0E-5F)
            {
                return false;
            }
        }

        return true;
    }

    /** The shifts the outline of a label draws its text at: squares around the glyph, with the corners, within the budget. */
    private static void checkTextPoints() throws Exception
    {
        Class<?> pass = Class.forName("mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineTextPass");
        Method points = pass.getDeclaredMethod("points", float.class, int.class);

        points.setAccessible(true);

        @SuppressWarnings("unchecked")
        List<float[]> one = (List<float[]>) points.invoke(null, 1F, 96);
        boolean corner = false;
        boolean middle = false;
        boolean inside = true;

        for (float[] point : one)
        {
            corner |= Math.abs(point[0] - 1F) < 1.0E-5F && Math.abs(point[1] - 1F) < 1.0E-5F;
            middle |= Math.abs(point[0]) < 1.0E-5F && Math.abs(point[1] + 1F) < 1.0E-5F;
            inside &= Math.max(Math.abs(point[0]), Math.abs(point[1])) <= 1F + 1.0E-5F;
        }

        check(one.size() == 8, "text outline: a width of one pixel is one square of eight points");
        check(corner && middle, "text outline: the corners and the middles of the sides are among the points (a square grown, not a plus)");
        check(inside, "text outline: no point is farther than the width by the larger axis");

        @SuppressWarnings("unchecked")
        List<float[]> two = (List<float[]>) points.invoke(null, 2.5F, 96);
        float farthest = 0F;

        for (float[] point : two)
        {
            farthest = Math.max(farthest, Math.max(Math.abs(point[0]), Math.abs(point[1])));
        }

        check(Math.abs(farthest - 2.5F) < 1.0E-4F, "text outline: a fractional width reaches exactly that far");

        @SuppressWarnings("unchecked")
        List<float[]> wide = (List<float[]>) points.invoke(null, 8F, 40);

        check(wide.size() <= 40 * 2 && !wide.isEmpty(), "text outline: a wide outline keeps to the budget (the spacing grows)");
    }

    /** A flat shell cut into cells carries a gradient in the vertices: the same box, with more vertices. */
    private static void checkFlatCells()
    {
        float[] quad = {-0.5F, 0.25F, 0.5F, 0.25F, -0.5F, -0.25F, 0.5F, -0.25F};
        float[] uv = {0F, 0F, 1F, 0F, 0F, 1F, 1F, 1F};
        OutlineFlatShell.Mesh whole = OutlineFlatShell.build(quad, uv, 0.1F, 0.1F, false, true, 1);
        OutlineFlatShell.Mesh cells = OutlineFlatShell.build(quad, uv, 0.1F, 0.1F, false, true, 4);

        check(whole.count() == 36 && cells.count() == 36 * 16, "flat cells: four cells a side make sixteen cells a face, with the same two triangles each");

        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;

        for (int i = 0; i < cells.count(); i++)
        {
            minY = Math.min(minY, cells.vertices()[i * 3 + 1]);
            maxY = Math.max(maxY, cells.vertices()[i * 3 + 1]);
        }

        check(Math.abs(minY + 0.35F) < 1.0E-5F && Math.abs(maxY - 0.35F) < 1.0E-5F, "flat cells: the cells cover the same box as the whole faces");
    }

    public static void main(String[] args) throws Exception
    {
        Method emit = OutlineShellBuilder.class.getDeclaredMethod("emit", ModelCube.class, float.class, boolean[].class, boolean.class, boolean.class, float[].class, float[].class, float[].class, int.class);

        emit.setAccessible(true);

        ModelCube plain = new ModelCube();

        plain.origin.set(-2F, 0F, -2F);
        plain.size.set(4F, 8F, 4F);
        checkCube(emit, plain, "a cube without rotation");

        ModelCube turned = new ModelCube();

        turned.origin.set(-1F, 2F, 3F);
        turned.size.set(3F, 5F, 2F);
        turned.pivot.set(0.5F, 4F, 4F);
        turned.rotate.set(15F, 30F, -20F);
        turned.inflate = 0.25F;
        checkCube(emit, turned, "a cube with pivot, rotation and its own inflate");

        /* The sides of a mesh: the axis its normal points along most, in the order of the sides of a cube */
        Method sides = OutlineFaceSelection.class.getDeclaredMethod("sidesOf", float[].class);

        sides.setAccessible(true);

        byte[] mesh = (byte[]) sides.invoke(null, (Object) new float[] {0F, 0F, -1F, 1F, 0F, 0F, 0F, 0F, 1F, -1F, 0F, 0F, 0F, 1F, 0F, 0F, -1F, 0F, 0.6F, 0.7F, 0.1F});

        check(mesh[0] == 0 && mesh[1] == 1 && mesh[2] == 2 && mesh[3] == 3 && mesh[4] == 4 && mesh[5] == 5 && mesh[6] == 4, "the side of a mesh vertex is the dominant axis of its normal, front, right, back, left, top, bottom");

        checkFilters();
        checkFlat();
        checkTextPoints();
        checkFlatCells();
        checkContour();

        /* The cut of a face over its opaque texels, for a face that is upright and for one quarter a quarter */
        Class<?> clip = Class.forName("mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineShellClip");
        Method rects = clip.getDeclaredMethod("rects", ModelQuad.class, OutlineFaceSelection.Alpha.class);

        rects.setAccessible(true);

        Texels half = new Texels(4, 4);

        half.fill(0, 0, 2, 4);

        Texels full = new Texels(4, 4);

        full.fill(0, 0, 4, 4);

        float[][] upright = (float[][]) rects.invoke(null, quad(new float[][] {{0F, 0F}, {1F, 0F}, {1F, 1F}, {0F, 1F}}), half);
        float[][] quarter = (float[][]) rects.invoke(null, quad(new float[][] {{0F, 0F}, {0F, 1F}, {1F, 1F}, {1F, 0F}}), half);
        float[][] tilted = (float[][]) rects.invoke(null, quad(new float[][] {{0F, 0F}, {0.5F, 0.2F}, {1F, 1F}, {0F, 1F}}), half);
        float[][] opaque = (float[][]) rects.invoke(null, quad(new float[][] {{0F, 0F}, {1F, 0F}, {1F, 1F}, {0F, 1F}}), full);

        check(upright != null && upright.length == 1 && Math.abs(upright[0][1] - 0.5F) < 1.0E-4F && upright[0][0] == 0F && upright[0][2] == 0F && upright[0][3] == 1F, "a upright face with the left half opaque is cut to its left half");
        check(quarter != null && quarter.length == 1 && Math.abs(quarter[0][3] - 0.5F) < 1.0E-4F && quarter[0][1] == 1F && quarter[0][0] == 0F && quarter[0][2] == 0F, "a face quarter a quarter with the left half of the texture opaque is cut along its other side");
        check(tilted == null && opaque == null, "a face that is neither is left whole, and so is one that is opaque");

        if (failures > 0)
        {
            System.exit(1);
        }

        System.out.println("OutlineShellCheck OK");
    }
}
