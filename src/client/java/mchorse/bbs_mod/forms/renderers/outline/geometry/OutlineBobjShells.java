package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.cubic.render.vao.ModelVAO;
import mchorse.bbs_mod.cubic.render.vao.ModelVAOData;
import mchorse.bbs_mod.cubic.render.vao.SkinnedHoleDraw;
import mchorse.bbs_mod.utils.pose.BoneTextureRanges;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The hull of a BOBJ model ({@link OutlineBobjHull}) for the faces it has: the ones of the file, or the ones there are once a geometry modifier cuts them. It has a
 * VAO for each width, of the same layout as the shells of the cubes. Render thread only.
 */
final class OutlineBobjShells
{
    /** The widths kept at once; a width that is animated replaces the oldest. */
    private static final int MAX_WIDTHS = 6;
    private static final float STEP = 64F;

    /** The vertices of the hull and how they are made (see {@link OutlineHullLayout}): the mesh, the copies of the sheets with an open edge and the walls. */
    private final OutlineHullLayout layout;
    private final List<Part> parts;
    /** The first part of the walls (they come last, so a layer without them stops there). */
    private final int firstWall;
    /** The positions of a width, made again for each width and pose: kept so a frame does not allocate them. */
    private final float[] extruded;
    /** The side each vertex is on (the order of the faces of a cube), from the dominant axis of its normal in the rest pose. */
    private final byte[] sides;
    private final LinkedHashMap<Integer, Shell> shells = new LinkedHashMap<>(8, 0.75F, true);
    /** Which vertices of the mesh are lit as one, by the place they are at, or {@code null} when their normals are already the same. */
    private final int[] places;
    /** Which triangles of the mesh the file has in a mirrored part, whose corners go the other way around once they are drawn, or {@code null} when none is. */
    private final boolean[] mirrored;
    private float[] positions;
    /** The triangles of the mesh that are drawn, or {@code null} when all of them are. */
    private boolean[] kept;
    /** What is left out of it when it is drawn, or {@code null}. */
    private OutlineHullHoles holes;
    private int pose;

    /**
     * Vertices of the hull that follow one another, of one bone and of one mesh.
     *
     * @param mesh the mesh of the model, by its order in it
     */
    record Part(int first, int count, int bone, int mesh)
    {}

    /** One width of the hull: its VAO, and the pose it was made for. */
    static final class Shell
    {
        final ModelVAO vao;
        /** The positions the hull has at this width and pose (the ones its VAO was given), for the colors and the coordinate of a gradient. */
        final float[] positions;
        private int pose = -1;

        private Shell(ModelVAO vao, int count)
        {
            this.vao = vao;
            this.positions = new float[count * 3];
        }
    }

    /** Swaps two corners of the mirrored triangles, so they face outwards again. */
    static void turn(float[] values, int size, boolean[] mirrored)
    {
        for (int triangle = 0; triangle < mirrored.length; triangle++)
        {
            for (int i = 0; mirrored[triangle] && i < size; i++)
            {
                int at = (triangle * 3 + 1) * size + i;
                float value = values[at];

                values[at] = values[at + size];
                values[at + size] = value;
            }
        }
    }

    /** @return the mesh a triangle is of, by the first triangle of each one */
    static int meshOf(int triangle, int[] firsts)
    {
        int mesh = firsts.length - 1;

        while (firsts[mesh] > triangle)
        {
            mesh -= 1;
        }

        return mesh;
    }

    /**
     * @param layout   made with the mirrored triangles already turned
     * @param mesh     the ranges of the triangles of the mesh, which are the ones the body is drawn with
     * @param firsts   the first triangle of each mesh of the model
     * @param places   which vertices are lit as one, or {@code null} when the normals of a pose already are
     * @param mirrored the triangles that have to be turned in each pose, or {@code null} for none
     */
    OutlineBobjShells(OutlineHullLayout layout, List<BoneTextureRanges.Range> mesh, int[] firsts, int[] places, boolean[] mirrored)
    {
        this.layout = layout;
        this.places = places;
        this.mirrored = mirrored;
        this.extruded = new float[layout.total() * 3];
        this.sides = OutlineFaceSelection.sidesOf(layout.restNormals());

        List<Part> all = new ArrayList<>();

        this.addParts(mesh, 0, firsts, all);
        this.addParts(BoneTextureRanges.compile(layout.backBones(), layout.backWeights()), layout.count(), firsts, all);
        this.firstWall = all.size();
        this.addParts(BoneTextureRanges.compile(layout.wallBones(), layout.wallWeights()), layout.base(), firsts, all);
        this.parts = List.copyOf(all);
    }

    /** Adds the parts of some ranges, which also end where a mesh of the model does. */
    private void addParts(List<BoneTextureRanges.Range> ranges, int offset, int[] firsts, List<Part> out)
    {
        for (BoneTextureRanges.Range range : ranges)
        {
            int start = offset + range.first();
            int end = start + range.count();
            int mesh = meshOf(this.layout.triangleOf(start / 3), firsts);

            for (int vertex = start + 3; vertex <= end; vertex += 3)
            {
                int next = vertex == end ? -1 : meshOf(this.layout.triangleOf(vertex / 3), firsts);

                if (next != mesh)
                {
                    out.add(new Part(start, vertex - start, range.bone(), mesh));
                    start = vertex;
                    mesh = next;
                }
            }
        }
    }

    OutlineHullLayout layout()
    {
        return this.layout;
    }

    List<Part> parts()
    {
        return this.parts;
    }

    /** @return what is left out of it when it is drawn, or {@code null} */
    OutlineHullHoles holes()
    {
        return this.holes;
    }

    int firstWall()
    {
        return this.firstWall;
    }

    /**
     * @param positions the vertices of the mesh as they are posed. They are read when a width is made, until the next pose, and changed in place in a mirrored part
     * @param normals   the ones of the light. They are changed in place, also when the vertices of one place do not have the same
     * @param kept      whether each triangle of the mesh is drawn, or {@code null} when all of them are
     * @param holes     what each mesh loses when it is drawn, or {@code null}
     * @param counts    how many vertices each mesh has
     */
    void pose(float[] positions, float[] normals, boolean[] kept, List<SkinnedHoleDraw> holes, int[] counts)
    {
        this.positions = positions;
        this.kept = kept;
        this.holes = holes == null ? null : new OutlineHullHoles(this.layout, holes, counts, this.mirrored);
        this.pose++;

        if (this.mirrored != null)
        {
            turn(positions, 3, this.mirrored);
            turn(normals, 3, this.mirrored);
        }

        this.layout.pose(positions);

        if (this.places != null)
        {
            OutlineWeld.average(this.places, normals);
        }

        this.layout.light(normals);
    }

    /** The hull at a width in model pixels, made again when the pose changed since it was made. */
    Shell shell(float width)
    {
        int key = Math.round(width * STEP);
        Shell shell = this.shells.get(key);

        if (shell == null)
        {
            shell = new Shell(this.create(), this.layout.total());
            this.shells.put(key, shell);
            this.trim(shell);
        }

        if (shell.pose != this.pose)
        {
            this.fill(shell, key / STEP / 16F);
            shell.pose = this.pose;
        }

        return shell;
    }

    private ModelVAO create()
    {
        ModelVAO vao = new ModelVAO(new ModelVAOData(this.layout.restPositions().clone(), this.layout.restNormals().clone(), new float[this.layout.total() * 4], this.layout.restTexCoords().clone()));
        int[] first = new int[this.parts.size()];
        int[] size = new int[this.parts.size()];

        for (int i = 0; i < first.length; i++)
        {
            first[i] = this.parts.get(i).first();
            size[i] = this.parts.get(i).count();
        }

        vao.setPieces(first, size, new float[first.length * 3]);
        vao.setSides(this.sides);

        return vao;
    }

    /** Pushes every vertex out by a distance in blocks (see {@link OutlineHullLayout#extrude}) and gives the VAO the result. */
    private void fill(Shell shell, float distance)
    {
        this.layout.extrude(this.positions, distance, this.extruded);

        if (this.kept != null)
        {
            this.layout.leaveOut(this.kept, this.extruded);
        }

        System.arraycopy(this.extruded, 0, shell.positions, 0, this.extruded.length);
        shell.vao.updateGeometry(this.extruded, this.layout.inward());
    }

    /** Deletes the widths that are not the newest ones. */
    private void trim(Shell keep)
    {
        Iterator<Shell> iterator = this.shells.values().iterator();

        while (this.shells.size() > MAX_WIDTHS && iterator.hasNext())
        {
            Shell eldest = iterator.next();

            if (eldest == keep)
            {
                break;
            }

            iterator.remove();
            eldest.vao.delete();
        }
    }

    void delete()
    {
        for (Shell shell : this.shells.values())
        {
            shell.vao.delete();
        }

        this.shells.clear();
    }
}
