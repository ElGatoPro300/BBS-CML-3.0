package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelUV;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;

/**
 * Chooses which faces of the shell of each cube of a group are made. Pure geometry plus a look at the pixels of a texture: no
 * graphics context. The faces are the six sides of a cube in the order of {@code OutlineFace} (front, right, back, left, top,
 * bottom). Three filters, each an approximation of what the eye would remove:
 * <ul>
 *   <li><b>Minimum block size:</b> a cube whose largest side is below the size, and that lies inside a larger cube of the same
 *   group, has no shell: the small block buried in a larger one (the inner layer of a cube with a second layer around it).</li>
 *   <li><b>Omit inner faces:</b> a shell face whose center lies inside another cube of the same group is a joint between
 *   cubes and is left out. Joints between cubes of different groups are not found (the groups move apart when animated). A cube
 *   with nothing opaque on any face hides nothing, so it never buries another one.</li>
 *   <li><b>Transparency:</b> a shell face has the UV of its own face of the cube. When the part of the texture of that face has nothing
 *   opaque, the shell face would show through a hole of the model and is left out. Only a face that is entirely transparent is found: a
 *   face that is partly transparent keeps its whole shell face, and the texels are discarded by the program.</li>
 * </ul>
 */
public final class OutlineFaceSelection
{
    /** A texel with less alpha than this is not drawn by the body (its shader discards it). */
    private static final float ALPHA_THRESHOLD = 0.1F;
    private static final float EPSILON = 1.0e-5F;

    /** The face on the other side of each face. */
    private static final int[] OPPOSITE = {2, 3, 0, 1, 5, 4};

    /** The axis of each face and whether it is the maximum side of the box on that axis. */
    private static final int[] FACE_AXIS = {2, 0, 2, 0, 1, 1};
    private static final boolean[] FACE_MAX = {false, true, true, false, true, false};

    private OutlineFaceSelection()
    {}

    /** The alpha of the texels of a texture; the selection does not depend on how they are stored. */
    public interface Alpha
    {
        int width();

        int height();

        /** @return the alpha, 0 to 1, of the texel at {@code x}, {@code y} */
        float at(int x, int y);
    }

    /**
     * @param cubes    the cubes of one group
     * @param inflate  the distance of the shell from the cubes, in model pixels
     * @param alpha    the alpha of the texture, or {@code null} for no transparency filter
     * @param textureWidth  the width of the texture the UV of the cubes is written for, in texels
     * @param textureHeight its height
     * @return for each cube, for each of its six faces, whether the face is made; all {@code false} for a cube left out
     */
    public static boolean[][] select(List<ModelCube> cubes, float inflate, float minBlock, boolean omitInner, Alpha alpha, int textureWidth, int textureHeight)
    {
        int count = cubes.size();
        boolean[][] keep = new boolean[count][6];
        Matrix4f[] matrices = new Matrix4f[count];
        Matrix4f[] inverses = new Matrix4f[count];
        float[] largest = new float[count];

        for (int i = 0; i < count; i++)
        {
            ModelCube cube = cubes.get(i);

            matrices[i] = OutlineShellBuilder.cubeMatrix(cube);
            inverses[i] = new Matrix4f(matrices[i]).invert();
            /* With its inflate: the second layer of a skin has the size of the first and a larger inflate, and has to count as the larger one */
            largest[i] = Math.max(cube.size.x, Math.max(cube.size.y, cube.size.z)) + 2F * cube.inflate;
            Arrays.fill(keep[i], true);
        }

        boolean useMask = alpha != null && textureWidth > 0 && textureHeight > 0;
        boolean[] empty = new boolean[count];

        /* A cube with nothing opaque on any face is not drawn by the body (the second layer of a skin that has no sleeves, say), so it
         * hides nothing: it must not bury the faces of the cubes it encloses */
        for (int i = 0; useMask && i < count; i++)
        {
            empty[i] = true;

            for (int face = 0; face < 6 && empty[i]; face++)
            {
                empty[i] = !hasOpaque(cubes.get(i), face, alpha, textureWidth, textureHeight);
            }
        }

        for (int i = 0; i < count; i++)
        {
            ModelCube cube = cubes.get(i);

            if (minBlock > 0F && largest[i] < minBlock && enclosedByLarger(cubes, matrices, inverses, largest, empty, i))
            {
                Arrays.fill(keep[i], false);

                continue;
            }

            int flatAxis = flatAxis(cube);

            for (int face = 0; face < 6; face++)
            {
                /* A flat bone has no sides: the faces around its edge would stand as lines along it, so only the two faces of its plane are made */
                if (flatAxis >= 0 && axisOf(face) != flatAxis)
                {
                    keep[i][face] = false;
                }
                else if (omitInner && buried(cubes, matrices, inverses, empty, i, face, inflate))
                {
                    keep[i][face] = false;
                }
                else if (useMask && !hasOpaque(cube, shownFace(cube, face), alpha, textureWidth, textureHeight))
                {
                    keep[i][face] = false;
                }
            }
        }

        return keep;
    }

    /** The side of every vertex: the axis its normal points along most, with the sign choosing between the two faces of the axis. */
    public static byte[] sidesOf(float[] normals)
    {
        byte[] sides = new byte[normals.length / 3];

        for (int i = 0; i < sides.length; i++)
        {
            float x = normals[i * 3];
            float y = normals[i * 3 + 1];
            float z = normals[i * 3 + 2];

            if (Math.abs(x) >= Math.abs(y) && Math.abs(x) >= Math.abs(z))
            {
                sides[i] = (byte) (x > 0F ? 1 : 3);
            }
            else if (Math.abs(y) >= Math.abs(z))
            {
                sides[i] = (byte) (y > 0F ? 4 : 5);
            }
            else
            {
                sides[i] = (byte) (z > 0F ? 2 : 0);
            }
        }

        return sides;
    }

    /** The body box of a cube in the space of the cube: from the origin to the origin plus the size, with its own inflate. */
    private static float[][] body(ModelCube cube)
    {
        return new float[][] {
            {(cube.origin.x - cube.inflate) / 16F, (cube.origin.y - cube.inflate) / 16F, (cube.origin.z - cube.inflate) / 16F},
            {(cube.origin.x + cube.size.x + cube.inflate) / 16F, (cube.origin.y + cube.size.y + cube.inflate) / 16F, (cube.origin.z + cube.size.z + cube.inflate) / 16F}
        };
    }

    /** Whether all the corners of a cube are inside (or on the boundary of) one larger cube of the group. */
    private static boolean enclosedByLarger(List<ModelCube> cubes, Matrix4f[] matrices, Matrix4f[] inverses, float[] largest, boolean[] empty, int index)
    {
        float[][] box = body(cubes.get(index));
        Vector3f corner = new Vector3f();

        for (int other = 0; other < cubes.size(); other++)
        {
            if (other == index || empty[other] || largest[other] <= largest[index])
            {
                continue;
            }

            float[][] outer = body(cubes.get(other));
            boolean inside = true;

            for (int bits = 0; bits < 8 && inside; bits++)
            {
                corner.set(box[bits & 1][0], box[bits >> 1 & 1][1], box[bits >> 2 & 1][2]);
                matrices[index].transformPosition(corner);
                inverses[other].transformPosition(corner);

                inside = within(corner, outer, -EPSILON);
            }

            if (inside)
            {
                return true;
            }
        }

        return false;
    }

    /** Whether the center of a face of the shell of a cube is strictly inside another cube of the group. */
    private static boolean buried(List<ModelCube> cubes, Matrix4f[] matrices, Matrix4f[] inverses, boolean[] empty, int index, int face, float inflate)
    {
        ModelCube cube = cubes.get(index);
        float grow = cube.inflate + inflate;
        float[][] box = body(cube);
        float[] center = {
            (box[0][0] + box[1][0]) / 2F, (box[0][1] + box[1][1]) / 2F, (box[0][2] + box[1][2]) / 2F
        };
        int axis = FACE_AXIS[face];
        float outer = FACE_MAX[face] ? (cube.origin.x + cube.size.x + grow) / 16F : (cube.origin.x - grow) / 16F;

        /* The face sits on the outside of the inflated box, on its axis */
        switch (axis)
        {
            case 1:
                outer = FACE_MAX[face] ? (cube.origin.y + cube.size.y + grow) / 16F : (cube.origin.y - grow) / 16F;
                break;
            case 2:
                outer = FACE_MAX[face] ? (cube.origin.z + cube.size.z + grow) / 16F : (cube.origin.z - grow) / 16F;
                break;
            default:
                break;
        }

        center[axis] = outer;

        Vector3f point = matrices[index].transformPosition(new Vector3f(center[0], center[1], center[2]));
        Vector3f local = new Vector3f();

        for (int other = 0; other < cubes.size(); other++)
        {
            if (other != index && !empty[other] && within(inverses[other].transformPosition(local.set(point)), body(cubes.get(other)), EPSILON))
            {
                return true;
            }
        }

        return false;
    }

    /** Whether a point is inside a box, with a margin: positive for strictly inside, negative to accept the boundary. */
    private static boolean within(Vector3f point, float[][] box, float margin)
    {
        return point.x > box[0][0] + margin && point.x < box[1][0] - margin
            && point.y > box[0][1] + margin && point.y < box[1][1] - margin
            && point.z > box[0][2] + margin && point.z < box[1][2] - margin;
    }

    /** @return the axis (0 x, 1 y, 2 z) along which the cube has no thickness, or -1 when it is not flat in exactly one axis */
    public static int flatAxis(ModelCube cube)
    {
        int axis = -1;

        for (int i = 0; i < 3; i++)
        {
            float size = i == 0 ? cube.size.x : i == 1 ? cube.size.y : cube.size.z;

            if (size == 0F)
            {
                if (axis >= 0)
                {
                    return -1;
                }

                axis = i;
            }
        }

        return axis;
    }

    /** @return the axis a face looks along (0 x, 1 y, 2 z) */
    private static int axisOf(int face)
    {
        return face == 0 || face == 2 ? 2 : face == 1 || face == 3 ? 0 : 1;
    }

    /**
     * The face of the cube whose texture a face of its shell shows. The shell is a box seen from inside, so the face that is seen is the one on the far side: in a cube with no thickness
     * (a flat bone) the two faces of the axis are in one plane, and the body that is seen from a side is the face of that side, which is the opposite of the shell face that is seen. The
     * other cubes show the texture of the face itself.
     */
    public static int shownFace(ModelCube cube, int face)
    {
        boolean flat = switch (face)
        {
            case 0, 2 -> cube.size.z == 0F;
            case 1, 3 -> cube.size.x == 0F;
            default -> cube.size.y == 0F;
        };

        return flat ? OPPOSITE[face] : face;
    }

    /** Whether the part of the texture of a face of a cube has some texel that the body draws. A face without UV is not drawn. */
    private static boolean hasOpaque(ModelCube cube, int face, Alpha alpha, int textureWidth, int textureHeight)
    {
        ModelUV uv = switch (face)
        {
            case 0 -> cube.front;
            case 1 -> cube.right;
            case 2 -> cube.back;
            case 3 -> cube.left;
            case 4 -> cube.top;
            default -> cube.bottom;
        };

        if (uv == null)
        {
            return false;
        }

        float scaleX = alpha.width() / (float) textureWidth;
        float scaleY = alpha.height() / (float) textureHeight;
        int x0 = Math.max(0, (int) Math.floor(Math.min(uv.sx(), uv.ex()) * scaleX));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(Math.max(uv.sx(), uv.ex()) * scaleX));
        int y0 = Math.max(0, (int) Math.floor(Math.min(uv.sy(), uv.ey()) * scaleY));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(Math.max(uv.sy(), uv.ey()) * scaleY));

        /* A face smaller than a texel still looks at one */
        if (x1 <= x0)
        {
            x1 = Math.min(alpha.width(), x0 + 1);
        }

        if (y1 <= y0)
        {
            y1 = Math.min(alpha.height(), y0 + 1);
        }

        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
            {
                if (alpha.at(x, y) >= ALPHA_THRESHOLD)
                {
                    return true;
                }
            }
        }

        return false;
    }
}
