package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryChain;
import mchorse.bbs_mod.modifiers.geometry.GeometryDeform;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Runs the deforms of a chain over the faces of a mesh: cuts them, moves their points in the order of the stack, turns the normals once at the end, and
 * leaves out the blocks somebody does not keep. It is the only one that does any of it, whatever the faces are of. Zero-UI.
 */
public final class GeometryDriver
{
    /** How far from a point the space around it is looked at, in blocks. */
    private static final float NEAR = 0.01F;
    /** With fewer cells than this what they share is not worth finding out. */
    private static final int FEW = 256;
    /** The same for keeping which ones are left out. */
    private static final int FEW_KEPT = 32;
    /** How many times fewer cells the coarse cut needs to be worth it. */
    private static final int COARSER = 2;
    /** How many times further a corner of a shell may be from the bone than it was: on a very sharp edge it would be a spike. */
    private static final float SPIKE = 4F;

    /** What is done to the bones of a mesh, looked through once for all the meshes of the same bones. */
    record Chains(List<String> bones, Function<String, BoneDeform> deforms, Map<String, List<MeshDeform>> asked, boolean splits, boolean moves)
    {
        static Chains of(List<String> bones, Function<String, BoneDeform> deforms)
        {
            Map<String, List<MeshDeform>> asked = new HashMap<>();
            boolean splits = false;
            boolean moves = false;

            for (String bone : bones)
            {
                BoneDeform deform = deforms.apply(bone);
                List<MeshDeform> each = meshDeforms(deform);

                asked.put(bone, each);
                splits |= each.stream().anyMatch(MeshDeform::splits);
                moves |= deform != null && deform.moves();
            }

            return new Chains(bones, deforms, asked, splits, moves);
        }
    }

    /**
     * A mesh once it was run: how it is cut, and where its points are now.
     *
     * @param left     the cells that are drawn, or {@code null} for all of them
     * @param blocks   the ones the cells are of, or {@code null} when none is left out or they are the ones of a shell
     * @param complete finds where the points of the other ones are, which are not known until then
     */
    record Moved(CutRest rest, float[] positions, float[] normals, CutKept left, CutBlocks blocks, Runnable complete)
    {
        /** @return whether each cell is drawn, or {@code null} when all of them are */
        boolean[] kept()
        {
            return this.left == null ? null : this.left.cells();
        }

        DeformedMesh write()
        {
            if (this.left == null)
            {
                return this.rest.write(this.positions, this.normals, (boolean[]) null);
            }

            return this.rest.write(this.positions, this.normals, this.left).holed(() ->
            {
                this.complete.run();

                return this.rest.writeWhole(this.positions, this.normals, this.kept(), this.blocks);
            });
        }

        /** @return the faces that can be the closest ones to something in a box, as {@link GeometrySurface.Source} wants them */
        DeformedMesh near(GeometryMesh mesh, Vector3f min, Vector3f max)
        {
            List<GeometryFace> faces = mesh.faces();
            SurfaceReach reach = new SurfaceReach(min, max, faces.size());
            Vector3f corner = new Vector3f();

            for (int i = 0; i < faces.size(); i++)
            {
                Vector3f low = new Vector3f(Float.MAX_VALUE);
                Vector3f high = new Vector3f(-Float.MAX_VALUE);

                for (int each : faces.get(i).corners())
                {
                    corner.set(mesh.positions()[each * 3], mesh.positions()[each * 3 + 1], mesh.positions()[each * 3 + 2]);
                    low.min(corner);
                    high.max(corner);
                }

                /* Flat along two axes is a line */
                Vector3f size = new Vector3f(high).sub(low);

                reach.add(i, low, high, size.x * size.y + size.y * size.z + size.z * size.x <= 0F);
            }

            this.complete.run();

            return this.rest.writeFaces(this.positions, this.kept(), this.blocks, reach::has);
        }

        void writeQuads(QuadSink sink)
        {
            this.rest.writeQuads(this.positions, this.normals, this.kept(), sink);
        }

    }

    private GeometryDriver()
    {}

    /** A mesh of only one bone. */
    public static DeformedMesh run(GeometryMesh mesh, BoneDeform deform)
    {
        return run(mesh, Chains.of(mesh.bones(), (bone) -> deform), null).write();
    }

    /** @param deforms what is done to each bone, {@code null} for nothing */
    public static DeformedMesh run(GeometryMesh mesh, Function<String, BoneDeform> deforms)
    {
        return run(mesh, Chains.of(mesh.bones(), deforms), null).write();
    }

    /** The mesh of a shell that goes around a bone, which is as far from the bone as it was before both were deformed. */
    public static DeformedMesh runShell(GeometryMesh mesh, BoneDeform deform, ShellSpace shell)
    {
        return run(mesh, Chains.of(mesh.bones(), (bone) -> deform), shell).write();
    }

    /**
     * @return the matrix that does the most alike to what is around a point, in the space of the faces: for something that is one thing and has to follow
     *         them there
     */
    public static Matrix4f near(String bone, BoneDeform deform, Vector3f point)
    {
        if (!deform.moves())
        {
            return new Matrix4f();
        }

        float[] around = new float[12];

        writeNear(around, 0, 4, 1, point.x, point.y, point.z);
        moveAll(new GeometryPoints(bone, around, null, deform), deform);

        Matrix4f near = new Matrix4f();
        Vector3f moved = new Vector3f(around[0], around[1], around[2]);

        for (int axis = 0; axis < 3; axis++)
        {
            for (int i = 0; i < 3; i++)
            {
                near.setRowColumn(i, axis, (around[axis * 3 + 3 + i] - around[i]) / NEAR);
            }
        }

        near.setTranslation(moved.sub(near.transformDirection(point, new Vector3f())));

        return near.isFinite() ? near : new Matrix4f();
    }

    /** Writes a point and three more a little away along each axis: the point itself at {@code at}, and each group {@code stride} points after the last one. */
    private static void writeNear(float[] out, int at, int groups, int stride, float x, float y, float z)
    {
        for (int group = 0; group < groups; group++)
        {
            int i = (at + group * stride) * 3;

            out[i] = x + (group == 1 ? NEAR : 0F);
            out[i + 1] = y + (group == 2 ? NEAR : 0F);
            out[i + 2] = z + (group == 3 ? NEAR : 0F);
        }
    }

    /** @param shell where the mesh is around its bones, or {@code null} when it is theirs */
    static Moved run(GeometryMesh mesh, Chains chains, ShellSpace shell)
    {
        int[] blocks = blocks(mesh, chains, shell);
        CutRest rest = mesh.cut(parts(mesh, chains, blocks), chains.splits());
        CutKept kept = blocks == null ? null : kept(mesh, rest, chains, blocks, shell);
        CutBlocks all = blocks == null || shell != null ? null : rest.blocks(blocks);

        if (!chains.moves())
        {
            return new Moved(rest, rest.positions(), rest.normals(), kept, all, () -> {});
        }

        CutRest coarse = kept == null || chains.splits() ? null : coarse(mesh, rest, chains);
        float[] positions = move(coarse == null ? rest : coarse, chains.bones(), chains.deforms(), shell);

        return coarse == null ? new Moved(rest, positions, rest.normals(positions), kept, all, () -> {}) : refined(rest, coarse, positions, kept, all);
    }

    /**
     * The cut the shape needs, without the blocks. The number of parts goes by the length of each edge, so there are only a few cuts and what is known of them serves for other poses.
     *
     * @return {@code null} when it is not much coarser than the whole one
     */
    private static CutRest coarse(GeometryMesh mesh, CutRest rest, Chains chains)
    {
        if (rest.cut().cellCount() < FEW)
        {
            return null;
        }

        List<GeometryEdge> edges = mesh.edges();
        float most = 0F;

        for (GeometryEdge edge : edges)
        {
            int cuts = Math.max(shapeCuts(edge, chains, edge.boneA()), edge.boneB().equals(edge.boneA()) ? 1 : shapeCuts(edge, chains, edge.boneB()));

            most = cuts > 1 && edge.length() > 0F ? Math.max(most, cuts / edge.length()) : most;
        }

        double each = most > 0F ? Math.pow(2D, Math.ceil(Math.log(most) / Math.log(2D) - 0.001D)) : 0D;
        int[] parts = new int[edges.size()];

        for (int i = 0; i < parts.length; i++)
        {
            parts[i] = partsOf((int) Math.ceil(Math.min(edges.get(i).length() * each, mesh.mostParts()) - 0.01D), 0, mesh.mostParts());
        }

        CutRest coarse = mesh.cut(parts, false);

        return coarse.cut().cellCount() * COARSER > rest.cut().cellCount() ? null : coarse;
    }

    private static int shapeCuts(GeometryEdge edge, Chains chains, String bone)
    {
        int most = 1;

        for (MeshDeform each : chains.asked().get(bone))
        {
            most = Math.max(most, each.shapeCuts(edge, chains.deforms().apply(bone)));
        }

        return most;
    }

    /** @param moved the places of the coarse cut */
    private static Moved refined(CutRest rest, CutRest coarse, float[] moved, CutKept kept, CutBlocks blocks)
    {
        CutRefine refine = rest.cut().over(coarse.cut());
        float[] lit = coarse.normals(moved);
        float[] positions = new float[rest.positions().length];
        float[] normals = new float[rest.normals().length];
        boolean[] complete = {false};

        refine.places(moved, positions, kept.places());
        refine.normals(lit, normals, kept.normals());

        return new Moved(rest, positions, normals, kept, blocks, () ->
        {
            if (!complete[0])
            {
                refine.places(moved, positions, null);
                refine.normals(lit, normals, null);
                complete[0] = true;
            }
        });
    }

    /** @return the blocks along each edge, 0 where nobody says, or {@code null} when no block is left out */
    private static int[] blocks(GeometryMesh mesh, Chains chains, ShellSpace shell)
    {
        if (chains.asked().values().stream().noneMatch((each) -> each.stream().anyMatch(MeshDeform::choosesBlocks)))
        {
            return null;
        }

        int[] blocks = new int[mesh.edges().size()];

        for (int i = 0; i < blocks.length; i++)
        {
            GeometryEdge edge = shell == null ? mesh.edges().get(i) : shell.inside(mesh.edges().get(i));

            for (String bone : List.of(edge.boneA(), edge.boneB()))
            {
                for (MeshDeform each : chains.asked().get(bone))
                {
                    blocks[i] = Math.max(blocks[i], each.choosesBlocks() ? Math.min(each.blocks(edge), mesh.mostParts()) : 0);
                }
            }
        }

        return blocks;
    }

    /** The parts each edge is cut into: the most that anything that reaches one of its ends asks for. */
    private static int[] parts(GeometryMesh mesh, Chains chains, int[] blocks)
    {
        int[] parts = new int[mesh.edges().size()];

        for (int i = 0; i < parts.length; i++)
        {
            GeometryEdge edge = mesh.edges().get(i);
            int most = parts(edge, chains, edge.boneA());

            if (!edge.boneA().equals(edge.boneB()))
            {
                most = Math.max(most, parts(edge, chains, edge.boneB()));
            }

            parts[i] = partsOf(most, blocks == null ? 0 : blocks[i], mesh.mostParts());
        }

        return parts;
    }

    /**
     * @param asked  the parts an edge needs
     * @param blocks how many blocks there are along it, or 0 when nobody says
     * @param most   the most parts there can be
     */
    static int partsOf(int asked, int blocks, int most)
    {
        /* Powers of 2, so the points of a coarse cut are among the ones of a fine one */
        int parts = asked <= 1 ? 1 : Math.min(Integer.highestOneBit(asked - 1) * 2, most);

        /* Whole parts in each block, and never too many */
        return blocks > 0 ? blocks * Math.min((parts + blocks - 1) / blocks, most / blocks) : parts;
    }

    private static int parts(GeometryEdge edge, Chains chains, String bone)
    {
        int most = 1;

        for (MeshDeform each : chains.asked().get(bone))
        {
            most = Math.max(most, each.cuts(edge, chains.deforms().apply(bone)));
        }

        return most;
    }

    static List<MeshDeform> meshDeforms(BoneDeform deform)
    {
        return deform == null ? List.of() : meshDeforms(deform.chain());
    }

    static List<MeshDeform> meshDeforms(GeometryChain chain)
    {
        List<MeshDeform> deforms = new ArrayList<>();

        for (GeometryDeform each : chain.deforms())
        {
            if (each instanceof MeshDeform mesh)
            {
                deforms.add(mesh);
            }
        }

        return deforms;
    }

    /** A place between two bones goes with each one and stays between them, as the skin of a model does. */
    private static float[] move(CutRest rest, List<String> bones, Function<String, BoneDeform> deforms, ShellSpace shell)
    {
        CutMesh cut = rest.cut();
        float[] moved = new float[rest.positions().length];

        for (String bone : bones)
        {
            int[] places = placesOf(cut, bone);
            float[] positions = move(rest, places, bone, deforms.apply(bone), shell);

            for (int i = 0; i < places.length; i++)
            {
                float weight = cut.weight(places[i], bone);

                for (int axis = 0; axis < 3; axis++)
                {
                    moved[places[i] * 3 + axis] += positions[i * 3 + axis] * weight;
                }
            }
        }

        return moved;
    }

    private static int[] placesOf(CutMesh cut, String bone)
    {
        int[] places = new int[cut.places().size()];
        int count = 0;

        for (int place = 0; place < places.length; place++)
        {
            if (cut.weight(place, bone) > 0F)
            {
                places[count] = place;
                count += 1;
            }
        }

        return Arrays.copyOf(places, count);
    }

    /** The places of a bone as its chain leaves them. */
    private static float[] move(CutRest rest, int[] places, String bone, BoneDeform deform, ShellSpace shell)
    {
        float[] positions = new float[places.length * 3];

        for (int i = 0; i < places.length; i++)
        {
            System.arraycopy(rest.positions(), places[i] * 3, positions, i * 3, 3);
        }

        if (deform == null || !deform.moves())
        {
            return positions;
        }

        List<GeometryCell> cells = rest.cut().isSplit() ? Arrays.stream(places).mapToObj((place) -> rest.cells().get(rest.cut().cellOfPlace(place))).toList() : null;
        float[] moved = shell == null ? positions.clone() : around(bone, positions, cells, deform, shell);

        if (shell == null)
        {
            moveAll(new GeometryPoints(bone, moved, cells, deform), deform);
        }

        return finite(positions, moved);
    }

    /** @return some points of a bone as its chain leaves them, all of them in the space of its faces */
    static float[] move(String bone, float[] positions, BoneDeform deform)
    {
        return move(bone, positions, null, deform);
    }

    /** @param rests as in {@link GeometryPoints} */
    static float[] move(String bone, float[] positions, float[] rests, BoneDeform deform)
    {
        float[] moved = positions.clone();

        moveAll(new GeometryPoints(bone, moved, null, deform, rests), deform);

        return finite(positions, moved);
    }

    private static float[] finite(float[] positions, float[] moved)
    {
        for (int i = 0; i < moved.length; i++)
        {
            /* A point that is not anywhere would take its faces and the box of the limb with it */
            if (!Float.isFinite(moved[i]))
            {
                System.arraycopy(positions, i / 3 * 3, moved, i / 3 * 3, 3);
            }
        }

        return moved;
    }

    /** Each point follows the one of the bone it is in front of, and stays as far from the faces there as it was. */
    private static float[] around(String bone, float[] positions, List<GeometryCell> cells, BoneDeform deform, ShellSpace shell)
    {
        int count = positions.length / 3;
        float[] points = new float[count * 12];
        Vector3f inside = new Vector3f();

        for (int i = 0; i < count; i++)
        {
            shell.inside(inside.set(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]));
            writeNear(points, i, 4, count, inside.x, inside.y, inside.z);
        }

        List<GeometryCell> all = null;

        if (cells != null)
        {
            all = new ArrayList<>(count * 4);

            for (int group = 0; group < 4; group++)
            {
                all.addAll(cells);
            }
        }

        moveAll(new GeometryPoints(bone, points, all, deform), deform);

        float[] moved = new float[positions.length];
        Matrix3f near = new Matrix3f();
        Matrix3f planes = new Matrix3f();
        Vector3f away = new Vector3f();

        for (int i = 0; i < count; i++)
        {
            for (int axis = 0; axis < 3; axis++)
            {
                int side = (i + (axis + 1) * count) * 3;

                near.setColumn(axis, (points[side] - points[i * 3]) / NEAR, (points[side + 1] - points[i * 3 + 1]) / NEAR, (points[side + 2] - points[i * 3 + 2]) / NEAR);
            }

            shell.inside(inside.set(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]));
            away.set(positions[i * 3], positions[i * 3 + 1], positions[i * 3 + 2]).sub(inside);
            near.invert(planes);

            /* What a block across a plane measures now is one between the length of the row of that plane */
            if (planes.isFinite())
            {
                float most = away.length() * SPIKE;

                away.mul(planes.getRow(0, inside).length(), planes.getRow(1, inside).length(), planes.getRow(2, inside).length());
                near.transform(away);
                away.mul(Math.min(1F, most / Math.max(away.length(), Float.MIN_NORMAL)));
            }

            moved[i * 3] = points[i * 3] + away.x;
            moved[i * 3 + 1] = points[i * 3 + 1] + away.y;
            moved[i * 3 + 2] = points[i * 3 + 2] + away.z;
        }

        return moved;
    }

    /** Runs the chain over some points of a bone: they go to the root of the form, where the deforms work, and back. */
    private static void moveAll(GeometryPoints points, BoneDeform deform)
    {
        transform(points.positions(), deform.toRoot());
        run(points, deform.chain());
        transform(points.positions(), new Matrix4f(deform.toRoot()).invert());
    }

    /** Runs a chain over some points that are in the space it works in. */
    static void run(GeometryPoints points, GeometryChain chain)
    {
        for (GeometryDeform each : chain.deforms())
        {
            Matrix4f matrix = each.matrix();

            if (matrix != null)
            {
                transform(points.positions(), matrix);
            }
            else if (each instanceof MeshDeform mesh)
            {
                mesh.move(points);
            }
        }
    }

    static void transform(float[] positions, Matrix4f matrix)
    {
        Vector3f point = new Vector3f();

        for (int i = 0; i < positions.length; i += 3)
        {
            matrix.transformPosition(point.set(positions[i], positions[i + 1], positions[i + 2]));

            positions[i] = point.x;
            positions[i + 1] = point.y;
            positions[i + 2] = point.z;
        }
    }

    /** Finds the cells that are drawn: the ones of a block are, or are not, together. */
    private static CutKept kept(GeometryMesh mesh, CutRest rest, Chains chains, int[] parts, ShellSpace shell)
    {
        GeometryKey pattern = shell == null && rest.cut().cellCount() >= FEW_KEPT ? patternOf(chains) : null;

        return pattern == null ? new CutKept(rest.cut(), choose(mesh, rest, chains, parts, shell), false) : rest.kept(pattern, () -> choose(mesh, rest, chains, parts, null));
    }

    /** @return what the blocks that are left out depend on, or {@code null} when they are others in each pose */
    private static GeometryKey patternOf(Chains chains)
    {
        BoneDeform deform = chains.bones().size() == 1 ? chains.deforms().apply(chains.bones().get(0)) : null;

        return deform == null || deform.body().rest() != null ? null : deform.pattern();
    }

    private static boolean[] choose(GeometryMesh mesh, CutRest rest, Chains chains, int[] parts, ShellSpace shell)
    {
        CutBlocks blocks = shell == null ? rest.blocks(parts) : CutBlocks.of(mesh, rest.cut(), parts, shell);
        boolean[] chosen = new boolean[blocks.all().size()];
        boolean[] kept = new boolean[blocks.ofCell().length];

        for (int i = 0; i < chosen.length; i++)
        {
            chosen[i] = keeps(chains, blocks.all().get(i));
        }

        for (int cell = 0; cell < kept.length; cell++)
        {
            kept[cell] = chosen[blocks.ofCell()[cell]];
        }

        return kept;
    }

    private static boolean keeps(Chains chains, GeometryBlock block)
    {
        for (MeshDeform deform : chains.asked().get(block.bone()))
        {
            if (deform.choosesBlocks() && !deform.keeps(block, chains.deforms().apply(block.bone())))
            {
                return false;
            }
        }

        return true;
    }
}
