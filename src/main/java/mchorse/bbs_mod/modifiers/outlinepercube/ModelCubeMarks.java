package mchorse.bbs_mod.modifiers.outlinepercube;

import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which cubes of a model are one cube for an outline around every cube: each piece of a limb (a cube, or its meshes together) has a mark, from 1, and
 * a line is drawn where the mark changes. Three kinds of pieces have the mark of another one, since they are not a cube to the eye:
 * <ul>
 * <li>a layer: the same box, a little larger or smaller (the sleeves and the hat of a skin), in the same limb, its parent or a sibling;</li>
 * <li>a filler: a box whose surface is hidden at rest in larger ones of its limb and the limbs next to it (what closes the joints of a model that bends);</li>
 * <li>a voxel: one of many equal small cubes of a limb, which are a layer of the box they cover (a skin with its second layer in relief).</li>
 * </ul>
 * The outline can ask for the layers (each, or all the voxels of a limb, is then one cube of its own) and for the fillers.
 * Zero-UI; it keeps no reference to the model.
 */
public final class ModelCubeMarks
{
    /** How far apart, in pixels of the model, the centers of two layers can be. */
    private static final float CENTER = 0.1F;
    /** How much larger than the other a layer can be on each side, and how much that can change from one axis to another. */
    private static final float INFLATE = 1.5F;
    private static final float UNEVEN = 0.3F;
    /** The part of the surface of a filler that is hidden, how far out of a box a point is still in it, and how many points a side of a face is looked at in. */
    private static final float HIDDEN = 0.9F;
    private static final float OUT = 0.05F;
    private static final int SAMPLES = 4;
    /** The largest side of a voxel, how many of them make a layer, and the part of them that has to be on the box they cover. */
    private static final float VOXEL = 1.5F;
    private static final int VOXELS = 16;
    private static final float COVERING = 0.75F;

    private final Map<String, int[]> marks = new HashMap<>();
    private int count;

    /** A box of a limb in the space of the model at rest, or the meshes of a limb (no cube). */
    private static final class Piece
    {
        private final ModelGroup group;
        private final ModelCube cube;
        private final Vector3f center = new Vector3f();
        private final Vector3f half = new Vector3f();
        private final Quaternionf turn = new Quaternionf();
        private final Quaternionf back = new Quaternionf();
        private Piece same;
        private boolean voxel;
        private int mark;

        private Piece(ModelGroup group, ModelCube cube)
        {
            this.group = group;
            this.cube = cube;

            if (cube != null)
            {
                /* As the cube is drawn: turned around its pivot, by Z, Y and X */
                this.turn.rotationZYX((float) Math.toRadians(cube.rotate.z), (float) Math.toRadians(cube.rotate.y), (float) Math.toRadians(cube.rotate.x));
                this.turn.conjugate(this.back);
                this.half.set(cube.size).absolute().mul(0.5F).add(cube.inflate, cube.inflate, cube.inflate).max(new Vector3f());
                this.center.set(cube.size).mul(0.5F).add(cube.origin).sub(cube.pivot);
                this.turn.transform(this.center).add(cube.pivot);
            }
        }

        /** @return whether a point is in the box, or out of it by no more than {@code margin} */
        private boolean contains(Vector3f point, float margin)
        {
            Vector3f local = this.back.transform(new Vector3f(point).sub(this.center));

            return Math.abs(local.x) <= this.half.x + margin && Math.abs(local.y) <= this.half.y + margin && Math.abs(local.z) <= this.half.z + margin;
        }

        private boolean isSmall()
        {
            return this.volume() > 0F && Math.max(this.half.x, Math.max(this.half.y, this.half.z)) * 2F <= VOXEL;
        }

        private Piece root()
        {
            return this.same == null ? this : this.same.root();
        }

        private void join(Piece other)
        {
            Piece mine = this.root();
            Piece theirs = other.root();

            if (mine != theirs)
            {
                mine.same = theirs;
            }
        }

        private float volume()
        {
            return 8F * this.half.x * this.half.y * this.half.z;
        }
    }

    /**
     * @param layers  whether a layer has a mark of its own
     * @param fillers whether a filler has a mark of its own
     */
    public ModelCubeMarks(Model model, boolean layers, boolean fillers)
    {
        Map<ModelGroup, List<Piece>> pieces = new HashMap<>();

        for (ModelGroup group : model.getAllGroups())
        {
            pieces.put(group, piecesOf(group));
        }

        for (ModelGroup group : model.getAllGroups())
        {
            List<Piece> own = pieces.get(group);

            if (own.isEmpty())
            {
                continue;
            }

            /* The limbs next to it whose boxes can be compared with its own as they are written */
            List<Piece> parent = group.parent != null && isStill(group) ? pieces.get(group.parent) : List.of();
            List<Piece> around = new ArrayList<>(own);

            around.addAll(parent);

            for (ModelGroup child : group.children)
            {
                if (isStill(child))
                {
                    around.addAll(pieces.get(child));
                }
            }

            joinVoxels(own, parent, !layers);

            if (!layers)
            {
                joinLayers(own, own);
                joinLayers(own, parent);
            }

            if (!fillers)
            {
                joinFillers(own, around);
            }

            if (group.parent != null)
            {

                for (ModelGroup sibling : group.parent.children)
                {
                    if (!layers && sibling != group && sameRest(group, sibling))
                    {
                        joinLayers(own, pieces.get(sibling));
                    }
                }
            }

            /* What an importer split from a limb by its material is still that limb */
            if (group.limbPart)
            {
                joinMeshes(own, pieces.get(group.getLimb()));
            }
        }

        for (ModelGroup group : model.getAllGroups())
        {
            List<Piece> own = pieces.get(group);
            int[] numbers = new int[own.size()];

            for (int i = 0; i < numbers.length; i++)
            {
                Piece root = own.get(i).root();

                if (root.mark == 0)
                {
                    this.count += 1;
                    root.mark = this.count;
                }

                numbers[i] = root.mark;
            }

            this.marks.put(group.id, numbers);
        }
    }

    /** The pieces of a limb as its buffer has them: a cube each, but the ones with no face, then the meshes together. */
    private static List<Piece> piecesOf(ModelGroup group)
    {
        List<Piece> pieces = new ArrayList<>();

        for (ModelCube cube : group.cubes)
        {
            if (!cube.quads.isEmpty())
            {
                pieces.add(new Piece(group, cube));
            }
        }

        if (!group.meshes.isEmpty())
        {
            pieces.add(new Piece(group, null));
        }

        return pieces;
    }

    /** @return whether a limb is not turned at rest */
    private static boolean isStill(ModelGroup group)
    {
        return group.initial.rotate.lengthSquared() < 1.0E-6F && group.initial.rotate2.lengthSquared() < 1.0E-6F;
    }

    /** @return whether two limbs with the same parent are turned the same way at rest, so their boxes can be compared as they are written */
    private static boolean sameRest(ModelGroup a, ModelGroup b)
    {
        if (!a.initial.rotate.equals(b.initial.rotate, 0.001F) || !a.initial.rotate2.equals(b.initial.rotate2, 0.001F))
        {
            return false;
        }

        return isStill(a) || a.initial.translate.equals(b.initial.translate, 0.001F);
    }

    /** Joins each filler to the box of its limb it is most in. What hides it can be a limb next to its own too: the two halves of one that bends. */
    private static void joinFillers(List<Piece> own, List<Piece> around)
    {
        for (Piece piece : own)
        {
            float volume = piece.volume();

            /* A voxel is of its layer, however hidden it is */
            if (volume <= 0F || piece.voxel)
            {
                continue;
            }

            List<Piece> larger = new ArrayList<>();

            for (Piece other : around)
            {
                /* A cube is hidden in its own layer: that does not make it a filler */
                if (other != piece && other.volume() > volume && !isLayer(piece, other) && piece.center.distance(other.center) < piece.half.length() + other.half.length())
                {
                    larger.add(other);
                }
            }

            if (larger.isEmpty())
            {
                continue;
            }

            float[] inside = new float[larger.size()];

            /* Only the one it is most in: a filler between two cubes must not make them one */
            if (hiddenIn(piece, larger, inside) >= HIDDEN)
            {
                Piece best = null;
                float most = 0F;

                for (int i = 0; i < inside.length; i++)
                {
                    if (larger.get(i).group == piece.group && inside[i] > most)
                    {
                        most = inside[i];
                        best = larger.get(i);
                    }
                }

                if (best != null)
                {
                    piece.join(innermost(best, own));
                }
            }
        }
    }

    /** @return the cube under the layers of a limb that a box is one of, or the box itself */
    private static Piece innermost(Piece piece, List<Piece> own)
    {
        Piece inner = piece;

        for (Piece other : own)
        {
            if (other.volume() < inner.volume() && isLayer(piece, other))
            {
                inner = other;
            }
        }

        return inner;
    }

    /** Joins the voxels of a limb, and them to the box they cover ({@code cover}): the largest of the limb, or of its parent when the limb is only the voxels. */
    private static void joinVoxels(List<Piece> own, List<Piece> parent, boolean cover)
    {
        List<Piece> voxels = new ArrayList<>();

        for (Piece piece : own)
        {
            if (piece.isSmall() && (voxels.isEmpty() || piece.half.equals(voxels.get(0).half, 0.01F)))
            {
                voxels.add(piece);
            }
        }

        if (voxels.size() < VOXELS)
        {
            return;
        }

        for (Piece voxel : voxels)
        {
            voxel.voxel = true;
            voxel.join(voxels.get(0));
        }

        if (!cover)
        {
            return;
        }

        Piece box = largest(own);

        box = box == null ? largest(parent) : box;

        if (box == null)
        {
            return;
        }

        int covering = 0;

        for (Piece voxel : voxels)
        {
            covering += box.contains(voxel.center, voxel.half.x) ? 1 : 0;
        }

        if (covering >= voxels.size() * COVERING)
        {
            voxels.get(0).join(box);
        }
    }

    private static Piece largest(List<Piece> pieces)
    {
        Piece largest = null;

        for (Piece piece : pieces)
        {
            if (piece.cube != null && !piece.isSmall() && (largest == null || piece.volume() > largest.volume()))
            {
                largest = piece;
            }
        }

        return largest;
    }

    /**
     * @param inside receives the part of the surface of the piece that is in each of the boxes
     * @return the part of its surface that is in any of them
     */
    private static float hiddenIn(Piece piece, List<Piece> boxes, float[] inside)
    {
        Vector3f point = new Vector3f();
        float hidden = 0F;
        float surface = 0F;

        for (int face = 0; face < 6; face++)
        {
            int axis = face / 2;
            int u = (axis + 1) % 3;
            int v = (axis + 2) % 3;
            float area = piece.half.get(u) * piece.half.get(v) / (SAMPLES * SAMPLES);

            for (int sample = 0; sample < SAMPLES * SAMPLES; sample++)
            {
                point.setComponent(axis, face % 2 == 0 ? piece.half.get(axis) : -piece.half.get(axis));
                point.setComponent(u, piece.half.get(u) * ((sample % SAMPLES + 0.5F) * 2F / SAMPLES - 1F));
                point.setComponent(v, piece.half.get(v) * ((sample / SAMPLES + 0.5F) * 2F / SAMPLES - 1F));
                piece.turn.transform(point).add(piece.center);
                surface += area;

                boolean any = false;

                for (int i = 0; i < inside.length; i++)
                {
                    if (boxes.get(i).contains(point, OUT))
                    {
                        inside[i] += area;
                        any = true;
                    }
                }

                hidden += any ? area : 0F;
            }
        }

        return surface <= 0F ? 0F : hidden / surface;
    }

    private static void joinLayers(List<Piece> pieces, List<Piece> others)
    {
        for (Piece piece : pieces)
        {
            for (Piece other : others)
            {
                if (piece != other && isLayer(piece, other))
                {
                    piece.join(other);
                }
            }
        }
    }

    private static void joinMeshes(List<Piece> pieces, List<Piece> others)
    {
        for (Piece piece : pieces)
        {
            for (Piece other : others)
            {
                if (piece != other && piece.cube == null && other.cube == null)
                {
                    piece.join(other);
                }
            }
        }
    }

    private static boolean isLayer(Piece a, Piece b)
    {
        if (a.cube == null || b.cube == null || !a.cube.rotate.equals(b.cube.rotate, 0.001F))
        {
            return false;
        }

        float least = Float.MAX_VALUE;
        float most = -Float.MAX_VALUE;

        for (int axis = 0; axis < 3; axis++)
        {
            float difference = a.half.get(axis) - b.half.get(axis);

            if (Math.abs(a.center.get(axis) - b.center.get(axis)) > CENTER || Math.abs(difference) > INFLATE)
            {
                return false;
            }

            least = Math.min(least, difference);
            most = Math.max(most, difference);
        }

        return most - least <= UNEVEN;
    }

    /** @return the marks of the pieces of a limb, in the order of its buffer, or {@code null} for a limb the model did not have */
    public int[] of(String group)
    {
        return this.marks.get(group);
    }

    /** @return how many marks the model has: the last one */
    public int count()
    {
        return this.count;
    }
}
