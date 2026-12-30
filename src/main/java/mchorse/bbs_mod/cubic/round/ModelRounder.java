package mchorse.bbs_mod.cubic.round;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Rounds the cubes of a model, which has to be a copy nothing else draws. The sides where a limb is split in two (the same side of two cubes of a limb, or the elbow between two bones) stay
 * sharp, so the limb goes on being one piece. Zero-UI.
 */
public final class ModelRounder
{
    /** Two points closer than this are the same one, in blocks: a fiftieth of a pixel. */
    private static final float SAME = 0.02F / 16F;

    /** A cube that is a whole box. */
    private static final class Box
    {
        private final ModelCube cube;
        private final Vector3f min;
        private final Vector3f max;
        /** The quad of each side, in the order of {@link CubeRounding}, or {@code null}. */
        private final ModelQuad[] sides = new ModelQuad[6];
        private final boolean[] sharp = new boolean[6];
        /** The corners of each side in the model at rest. */
        private final Vector3f[][] corners = new Vector3f[6][4];
        /** The ones it is one piece with. */
        private final List<Box> joined = new ArrayList<>();
        /** How far from the edge it starts, in pixels. */
        private float size;

        private Box(ModelCube cube, float size)
        {
            this.cube = cube;
            this.size = size;
            this.min = new Vector3f(cube.origin).sub(cube.inflate, cube.inflate, cube.inflate).div(16F);
            this.max = new Vector3f(cube.origin).add(cube.size).add(cube.inflate, cube.inflate, cube.inflate).div(16F);
        }

        private void place(Matrix4f toModel)
        {
            for (int side = 0; side < 6; side++)
            {
                for (int corner = 0; corner < 4; corner++)
                {
                    Vector3f point = new Vector3f().setComponent(side % 3, (side < 3 ? this.min : this.max).get(side % 3));

                    point.setComponent((side + 1) % 3, ((corner & 1) == 0 ? this.min : this.max).get((side + 1) % 3));
                    point.setComponent((side + 2) % 3, ((corner & 2) == 0 ? this.min : this.max).get((side + 2) % 3));
                    this.corners[side][corner] = toModel.transformPosition(point);
                }
            }
        }

        private boolean isSame(int side, Box other, int otherSide)
        {
            for (Vector3f corner : this.corners[side])
            {
                if (Arrays.stream(other.corners[otherSide]).noneMatch((there) -> there.distance(corner) < SAME))
                {
                    return false;
                }
            }

            return true;
        }

        /** Whether a point is on a side: in its plane, and not further from its middle than its corners. */
        private boolean isOn(int side, Vector3f point)
        {
            Vector3f[] corners = this.corners[side];
            Vector3f middle = new Vector3f(corners[0]).add(corners[3]).mul(0.5F);
            Vector3f normal = new Vector3f(corners[1]).sub(corners[0]).cross(new Vector3f(corners[2]).sub(corners[0]));
            Vector3f way = new Vector3f(point).sub(middle);

            return normal.lengthSquared() > 0F && Math.abs(way.dot(normal.normalize())) < SAME && way.length() <= middle.distance(corners[0]) + SAME;
        }
    }

    private ModelRounder()
    {}

    /**
     * @param sizes    how far from the edge it starts in each bone, in pixels
     * @param segments how many faces there are from each side of an edge to its middle
     * @return whether there was something to round
     */
    public static boolean round(Model model, ToDoubleFunction<String> sizes, int segments)
    {
        List<Box> all = new ArrayList<>();
        List<ModelGroup> groups = model.getOrderedGroups();
        List<List<Box>> boxes = new ArrayList<>();

        for (ModelGroup group : groups)
        {
            boxes.add(boxesOf(group, (float) sizes.applyAsDouble(group.id)));
            all.addAll(boxes.get(boxes.size() - 1));
        }

        for (int i = 0; i < groups.size(); i++)
        {
            ModelGroup group = groups.get(i);

            join(boxes.get(i), boxes.get(i), null);

            if (group.parent != null)
            {
                join(boxes.get(i), boxes.get(group.parent.index), group.limbPart ? null : group.createRestMatrix().getTranslation(new Vector3f()));
            }
        }

        boolean rounded = false;

        for (Box box : all)
        {
            spread(box);
        }

        for (Box box : all)
        {
            rounded |= round(box, segments);
        }

        return rounded;
    }

    private static List<Box> boxesOf(ModelGroup group, float size)
    {
        List<Box> boxes = new ArrayList<>();
        Matrix4f rest = group.cubes.isEmpty() ? null : group.createRestSpace();

        for (ModelCube cube : group.cubes)
        {
            Box box = boxOf(cube, size);

            if (box != null)
            {
                box.place(new Matrix4f(rest)
                    .translate(cube.pivot.x / 16F, cube.pivot.y / 16F, cube.pivot.z / 16F)
                    .rotateZ(MathUtils.toRad(cube.rotate.z))
                    .rotateY(MathUtils.toRad(cube.rotate.y))
                    .rotateX(MathUtils.toRad(cube.rotate.x))
                    .translate(-cube.pivot.x / 16F, -cube.pivot.y / 16F, -cube.pivot.z / 16F));
                boxes.add(box);
            }
        }

        return boxes;
    }

    /** @return the box, or {@code null} for a cube whose faces are not the sides of one (a sculpted one, or a flat one) */
    private static Box boxOf(ModelCube cube, float pixels)
    {
        Box box = new Box(cube, pixels);
        Vector3f size = new Vector3f(box.max).sub(box.min);

        if (cube.quads.isEmpty() || !(size.get(size.minComponent()) > SAME))
        {
            return null;
        }

        for (ModelQuad quad : cube.quads)
        {
            int side = sideOf(quad, box);

            if (side < 0 || box.sides[side] != null)
            {
                return null;
            }

            box.sides[side] = quad;
        }

        for (int side = 0; side < 6; side++)
        {
            /* Next to a side that is not drawn there would be a hole */
            box.sharp[side] = box.sides[side] == null;
        }

        return box;
    }

    /** @return the side of the box a quad is the whole of, or -1 */
    private static int sideOf(ModelQuad quad, Box box)
    {
        if (quad.vertices.size() != 4)
        {
            return -1;
        }

        int axis = new Vector3f(quad.normal).absolute().maxComponent();
        int side = quad.normal.get(axis) < 0F ? axis : axis + 3;
        int found = 0;

        for (ModelVertex vertex : quad.vertices)
        {
            int corner = 0;

            for (int i = 0; i < 3; i++)
            {
                boolean less = Math.abs(vertex.vertex.get(i) - box.min.get(i)) < SAME / 4F;
                boolean more = Math.abs(vertex.vertex.get(i) - box.max.get(i)) < SAME / 4F;

                if (less == more || i == axis && less != side < 3)
                {
                    return -1;
                }

                corner |= more ? 1 << i : 0;
            }

            found |= 1 << corner;
        }

        /* Four different corners, and one after the other */
        boolean around = quad.vertices.get(0).vertex.distance(quad.vertices.get(2).vertex) > quad.vertices.get(0).vertex.distance(quad.vertices.get(1).vertex);

        return Integer.bitCount(found) == 4 && around ? side : -1;
    }

    /** @param joint where the bone of the first ones turns, which has to be on the side, or {@code null} for the same limb */
    private static void join(List<Box> boxes, List<Box> others, Vector3f joint)
    {
        for (Box box : boxes)
        {
            for (Box other : others)
            {
                for (int side = 0; box != other && side < 6; side++)
                {
                    for (int otherSide = 0; otherSide < 6; otherSide++)
                    {
                        if (box.isSame(side, other, otherSide) && (joint == null || box.isOn(side, joint)))
                        {
                            box.sharp[side] = true;
                            other.sharp[otherSide] = true;
                            box.joined.add(other);
                            other.joined.add(box);
                        }
                    }
                }
            }
        }
    }

    /** What is one piece is rounded alike, as much as the one that is rounded the most, or there would be a step where they meet. */
    private static void spread(Box box)
    {
        for (Box other : box.joined)
        {
            if (other.size < box.size)
            {
                other.size = box.size;
                spread(other);
            }
        }
    }

    private static boolean round(Box box, int segments)
    {
        if (!(box.size > 0F))
        {
            return false;
        }

        /* A layer over another one is rounded around it */
        CubeRounding rounding = CubeRounding.of(box.min, box.max, (box.size + Math.max(0F, box.cube.inflate)) / 16F, segments, box.sharp);

        if (rounding == null)
        {
            return false;
        }

        List<ModelQuad> quads = new ArrayList<>();

        for (ModelQuad quad : box.cube.quads)
        {
            int side = Arrays.asList(box.sides).indexOf(quad);
            List<ModelVertex> corners = quad.vertices;

            for (CubeRounding.Point[] face : rounding.face(corners.get(0).vertex, corners.get(1).vertex, corners.get(3).vertex, side))
            {
                ModelQuad made = new ModelQuad();

                made.normal.set(quad.normal);

                for (CubeRounding.Point point : face)
                {
                    ModelVertex vertex = new ModelVertex();
                    Vector2f from = new Vector2f(corners.get(0).uv).lerp(corners.get(1).uv, point.along());
                    Vector2f to = new Vector2f(corners.get(3).uv).lerp(corners.get(2).uv, point.along());

                    vertex.vertex.set(point.position());
                    vertex.uv.set(from.lerp(to, point.across()));
                    vertex.normal = point.normal();
                    made.vertices.add(vertex);
                }

                quads.add(made);
            }
        }

        box.cube.round(rounding, quads);

        return true;
    }
}
