package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;

import org.joml.Vector3f;

import java.util.Arrays;

/**
 * The shell of a form that is a rectangle (a billboard, an image, a video, a framebuffer): the rectangle is the degenerate cube of
 * {@code size = (w, h, 0)}, so its shell is the same inverted box the cubes have, grown by the width on every side. Seen from the front only the rim
 * past the edges shows; seen from the edge the box has a thickness of twice the width, so the outline of a plane is there from any angle, as the
 * one of a flat cube in a model form is.
 *
 * <p>The faces are written by {@link OutlineShellBuilder#writeFace}, the code the cubes use, so the winding, the stored normals and the side of
 * each vertex are the same. This class is the geometry (arrays, no graphics); the VAO is made by {@link #vao}.</p>
 */
public final class OutlineFlatShell
{
    /** The six faces of the box, of a rectangle in XY: two flat ones (the front and the back) and four of the rim. */
    public static final int FACES = 6;
    public static final int VERTICES = FACES * 6;

    /** What a shell is made of: positions, the normals that point into the box, the UV, and the side (the face) of each vertex. */
    public record Mesh(float[] vertices, float[] normals, float[] texCoords, byte[] sides)
    {
        public int count()
        {
            return this.sides.length;
        }
    }

    private OutlineFlatShell()
    {}

    /**
     * @param quadXY      the corners of the rectangle as the billboard draws them: top left, top right, bottom left, bottom right, each x then y
     * @param uvXY        the UV of the same four corners
     * @param grow        how far the shell stands from the rectangle, in the units of the rectangle (the width in pixels over 16 for a quad of blocks)
     * @param extrapolate whether the UV go on past the edge of the image (so a shader can read the texels around the rim) or stay the ones of the nearest
     *                    corner (the rim is a stretch of the edge, as the shell of a cube is)
     * @param plainUv     whether the UV are written as they are; otherwise twice the side is added to the u, for the program that colors by side
     */
    public static Mesh build(float[] quadXY, float[] uvXY, float grow, boolean extrapolate, boolean plainUv)
    {
        return build(quadXY, uvXY, grow, grow, extrapolate, plainUv);
    }

    /**
     * @param depth how far the box stands on each side of the plane (the width for the shell of a cube-like box). A shell whose faces are cut by the silhouette
     *              of the image keeps it small: the alpha is on the far face, and a far face deep behind the image would seem to slide away from it
     *              when the form is seen at an angle
     */
    public static Mesh build(float[] quadXY, float[] uvXY, float grow, float depth, boolean extrapolate, boolean plainUv)
    {
        return build(quadXY, uvXY, grow, depth, extrapolate, plainUv, 1);
    }

    /**
     * @param divisions how many cells each face is cut into along each side: a face of two triangles can only carry the colors of its corners, so a gradient
     *                  given to a program that reads the colors of the vertices needs the faces cut into cells (1 for the faces whole)
     */
    public static Mesh build(float[] quadXY, float[] uvXY, float grow, float depth, boolean extrapolate, boolean plainUv, int divisions)
    {
        return build(quadXY, uvXY, grow, depth, extrapolate, plainUv, divisions, true);
    }

    /** @param rim whether the faces around the edge of the box are made (the walls of the shell); off, only the two big faces are */
    public static Mesh build(float[] quadXY, float[] uvXY, float grow, float depth, boolean extrapolate, boolean plainUv, int divisions, boolean rim)
    {
        float minX = Math.min(Math.min(quadXY[0], quadXY[2]), Math.min(quadXY[4], quadXY[6]));
        float maxX = Math.max(Math.max(quadXY[0], quadXY[2]), Math.max(quadXY[4], quadXY[6]));
        float minY = Math.min(Math.min(quadXY[1], quadXY[3]), Math.min(quadXY[5], quadXY[7]));
        float maxY = Math.max(Math.max(quadXY[1], quadXY[3]), Math.max(quadXY[5], quadXY[7]));
        float g = Math.max(0F, grow);

        float d = Math.max(0F, depth);
        float[][] bounds = {{minX - g, minY - g, -d}, {maxX + g, maxY + g, d}};
        float width = maxX - minX;
        float height = maxY - minY;

        int cut = Math.max(1, divisions);
        float[][] parts = null;

        if (cut > 1)
        {
            parts = new float[cut * cut][];

            for (int i = 0; i < cut; i++)
            {
                for (int j = 0; j < cut; j++)
                {
                    parts[i * cut + j] = new float[] {(float) i / cut, (float) (i + 1) / cut, (float) j / cut, (float) (j + 1) / cut};
                }
            }
        }

        int total = VERTICES * cut * cut;
        float[] vertices = new float[total * 3];
        float[] normals = new float[total * 3];
        float[] texCoords = new float[total * 2];
        byte[] sides = new byte[total];
        Vector3f normal = new Vector3f();
        int at = 0;

        for (int face = 0; face < FACES; face++)
        {
            /* The faces along the plane of the rectangle are the big ones (the normal along Z); the rest are its walls */
            if (!rim && OutlineShellBuilder.NORMALS[face][2] == 0F)
            {
                continue;
            }

            /* The side that is seen is the inside of the box: its normal points inwards */
            normal.set(-OutlineShellBuilder.NORMALS[face][0], -OutlineShellBuilder.NORMALS[face][1], -OutlineShellBuilder.NORMALS[face][2]);

            float[][] corners = new float[4][5];

            for (int corner = 0; corner < 4; corner++)
            {
                int[] pick = OutlineShellBuilder.CORNERS[face][corner];
                float x = bounds[pick[0]][0];
                float y = bounds[pick[1]][1];
                float z = bounds[pick[2]][2];

                /* Where the corner stands over the rectangle (0 to 1 inside it), kept inside it unless the UV go on */
                float sx = width <= 0F ? 0F : (x - minX) / width;
                float sy = height <= 0F ? 0F : (y - minY) / height;

                if (!extrapolate)
                {
                    sx = Math.max(0F, Math.min(1F, sx));
                    sy = Math.max(0F, Math.min(1F, sy));
                }

                corners[corner][0] = x;
                corners[corner][1] = y;
                corners[corner][2] = z;
                corners[corner][3] = uv(uvXY, sx, sy, 0);
                corners[corner][4] = uv(uvXY, sx, sy, 1);
            }

            at = OutlineShellBuilder.writeFace(corners, normal, parts, plainUv, face, vertices, normals, texCoords, sides, at);
        }

        return new Mesh(Arrays.copyOf(vertices, at * 3), Arrays.copyOf(normals, at * 3), Arrays.copyOf(texCoords, at * 2), Arrays.copyOf(sides, at));
    }

    /** The u (channel 0) or the v (channel 1) at {@code sx} along the rectangle from the left and {@code sy} up from the bottom. */
    private static float uv(float[] uvXY, float sx, float sy, int channel)
    {
        /* uvXY is top left, top right, bottom left, bottom right */
        float top = uvXY[channel] + (uvXY[2 + channel] - uvXY[channel]) * sx;
        float bottom = uvXY[4 + channel] + (uvXY[6 + channel] - uvXY[4 + channel]) * sx;

        return bottom + (top - bottom) * sy;
    }

    /** The shell as a VAO of the same layout as the shells of the cubes; must run on the render thread. */
    public static ModelVAO vao(Mesh mesh)
    {
        /* The tangents are only read by a shader pack, which this geometry does not feed yet */
        return new ModelVAO(new ModelVAOData(mesh.vertices(), mesh.normals(), new float[mesh.count() * 4], mesh.texCoords())).setSides(mesh.sides()).setPositions(mesh.vertices());
    }
}
