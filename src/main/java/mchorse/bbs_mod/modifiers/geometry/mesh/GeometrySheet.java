package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.List;
import java.util.function.ToIntBiFunction;
import java.util.function.ToIntFunction;

/**
 * Something that is flat, or was once (an image, a text, the surface of a fluid), as a grid of points: it says where each place of its plane is now. Whatever is
 * drawn on it (the image, its outline, the walls around it) is cut along the same grid, so nothing opens between them. It is read and never changed. Zero-UI.
 */
public final class GeometrySheet
{
    /** The plane as it is. */
    public static final GeometrySheet FLAT = new GeometrySheet(new float[0], new float[0], new float[0], new float[0]);

    /** The numbers {@link Sink} gets of each corner: its place, its normal, and where it is on the plane. */
    public static final int CORNER = 8;

    /** The most cells it is cut into, unless it came with more: a long text can have many along and few across. */
    private static final int MAX_CELLS = 16384;
    /** The most blocks of length each side of a cell of the plane is asked about by. */
    private static final int MAX_PIECES = 256;
    /** What is less than this part of a block, or of a side, is nothing. */
    private static final float TINY = 1.0E-4F;

    /** Where the lines of the grid are on the plane, from the lowest to the highest. */
    private final float[] xs;
    private final float[] ys;
    /** Three for each point, row by row. */
    private final float[] points;
    private final float[] normals;
    /** Where each point would go to get out of the grid through the sides in front of it, a unit long, on the surface. */
    private final float[] outX;
    private final float[] outY;
    /** Whether each cell is drawn, or {@code null} when all of them are. */
    private final boolean[] kept;
    private final float stretchX;
    private final float stretchY;
    /** The same grid before it was moved, or {@code null} when it was not. */
    private GeometrySheet before;
    /** What its cells are left out by, or {@code null}. */
    private SheetBlocks blocks;
    /** What who draws it has to leave out, or {@code null}. */
    private SheetPicture picture;

    /** Takes what a quad of the plane is now, one quad at a time. */
    @FunctionalInterface
    public interface Sink
    {
        /** @param quad {@link #CORNER} numbers for each of its four corners, in the order they were given. It is used again for the next one */
        void quad(float[] quad);
    }

    /**
     * @param xs      where the columns of points are on the plane, from the lowest to the highest
     * @param ys      where the rows are
     * @param points  three for each point, row by row
     * @param normals the same: where the surface looks there, on the side the plane has its z on
     */
    public GeometrySheet(float[] xs, float[] ys, float[] points, float[] normals)
    {
        this(xs, ys, points, normals, null, 1F, 1F);
    }

    private GeometrySheet(float[] xs, float[] ys, float[] points, float[] normals, boolean[] kept, float stretchX, float stretchY)
    {
        this.xs = xs;
        this.ys = ys;
        this.points = points;
        this.normals = normals;
        this.kept = kept;
        this.stretchX = stretchX;
        this.stretchY = stretchY;
        this.outX = new float[points.length];
        this.outY = new float[points.length];

        Vector3f alongX = new Vector3f();
        Vector3f alongY = new Vector3f();

        for (int i = 0; i < points.length / 3; i++)
        {
            this.along(points, i, true, alongX);
            this.along(points, i, false, alongY);
            set(this.outX, i, out(alongX, alongY, new Vector3f(1F, 0F, 0F)));
            set(this.outY, i, out(alongY, alongX, new Vector3f(0F, 1F, 0F)));
        }
    }

    private static Vector3f get(float[] values, int i, Vector3f out)
    {
        return out.set(values[i * 3], values[i * 3 + 1], values[i * 3 + 2]);
    }

    private static void set(float[] values, int i, Vector3f vector)
    {
        values[i * 3] = vector.x;
        values[i * 3 + 1] = vector.y;
        values[i * 3 + 2] = vector.z;
    }

    /** @return the part of a direction that is straight across a side, a unit long */
    private static Vector3f out(Vector3f direction, Vector3f side, Vector3f missing)
    {
        float length = side.lengthSquared();
        Vector3f out = new Vector3f(side).mul(length > 0F ? -direction.dot(side) / length : 0F).add(direction).normalize();

        return out.isFinite() ? out : missing;
    }

    /** @return the cell a place is in: the first or the last one for what is out of the grid */
    static int cell(float[] lines, float at)
    {
        int low = 0;
        int high = lines.length - 2;

        while (low < high)
        {
            int middle = (low + high + 1) >>> 1;

            if (lines[middle] <= at)
            {
                low = middle;
            }
            else
            {
                high = middle - 1;
            }
        }

        return low;
    }

    private static float[] join(float[] a, float[] b)
    {
        if (b == null)
        {
            return a;
        }

        float[] all = Arrays.copyOf(a, a.length + b.length);

        System.arraycopy(b, 0, all, a.length, b.length);
        Arrays.sort(all);

        float apart = (all[all.length - 1] - all[0]) * TINY;
        int count = 1;

        for (int i = 1; i < all.length; i++)
        {
            if (all[i] - all[count - 1] > apart)
            {
                all[count] = all[i];
                count += 1;
            }
        }

        return Arrays.copyOf(all, count);
    }

    public boolean isFlat()
    {
        return this.points.length == 0;
    }

    /** How many times wider it is than it was, on average, straight across its columns. */
    public float stretchX()
    {
        return this.stretchX;
    }

    /** The same across its rows. */
    public float stretchY()
    {
        return this.stretchY;
    }

    /** From the point before one to the point after it. */
    private void along(float[] points, int i, boolean x, Vector3f out)
    {
        int columns = this.xs.length;
        int at = x ? i % columns : i / columns;
        int count = x ? columns : this.ys.length;
        int step = x ? 1 : columns;
        int from = i - (at > 0 ? step : 0);
        int to = i + (at < count - 1 ? step : 0);

        out.set(points[to * 3] - points[from * 3], points[to * 3 + 1] - points[from * 3 + 1], points[to * 3 + 2] - points[from * 3 + 2]);
    }

    /**
     * @param deform what is done to it, with the points of the sheet as the faces of the bone
     * @param whole  whether it is one face, whose blocks get bigger with it as the ones of the faces of a limb, and not many small ones (a text)
     * @param behind whether it is the face that looks to the other side of the plane: the blocks that are gone there are others
     * @return the sheet as the deform leaves it, with as many points more as it needs
     */
    public GeometrySheet moved(BoneDeform deform, boolean whole, boolean behind)
    {
        return this.moved(deform, whole, behind, null);
    }

    /** @param known keeps the holes of the form from one draw to the next, or {@code null} */
    public GeometrySheet moved(BoneDeform deform, boolean whole, boolean behind, SheetHoles.Known known)
    {
        List<MeshDeform> asked = GeometryDriver.meshDeforms(deform);
        SheetHoles holes = asked.stream().anyMatch(MeshDeform::choosesBlocks) ? this.holes(deform, asked, whole, behind, known) : null;
        float[][] shape = this.lines(deform, asked, (each, edge) -> each.shapeCuts(edge, deform));
        float[] xs = join(shape[0], holes == null ? null : holes.xs());
        float[] ys = join(shape[1], holes == null ? null : holes.ys());
        float[] points = new float[xs.length * ys.length * 3];
        float[] normals = new float[points.length];
        Vector3f point = new Vector3f();
        Vector3f normal = new Vector3f();

        for (int i = 0; i < points.length / 3; i++)
        {
            this.at(xs[i % xs.length], ys[i / xs.length], point, normal);
            set(points, i, point);
            set(normals, i, normal);
        }

        GeometrySheet rest = new GeometrySheet(xs, ys, points, normals);
        boolean[] kept = holes == null ? null : kept(xs, ys, holes.xs(), holes.ys(), holes.kept());

        SheetBlocks blocks = holes == null ? null : this.blocks(deform, asked, whole, behind);

        if (!deform.moves())
        {
            return new GeometrySheet(xs, ys, points, normals, kept, 1F, 1F).after(rest, blocks);
        }

        float[] moved = GeometryDriver.move(deform.body().bone(), points, deform);

        return new GeometrySheet(xs, ys, moved, rest.turned(moved), kept, rest.stretched(moved, true), rest.stretched(moved, false)).after(rest, blocks);
    }

    /** @return the same with nothing left out, for who draws it with its {@link #picture}. It is this one when nothing else is done to it */
    public GeometrySheet shaped(BoneDeform deform)
    {
        BoneDeform shape = deform.shape();

        return shape == null || !shape.moves() ? this : this.moved(shape, true, false);
    }

    /**
     * @param known keeps the ones of the form
     * @return what {@link #moved} would leave out, told apart, or {@code null} when that is nothing or cannot be told
     */
    public SheetPicture picture(BoneDeform deform, boolean whole, boolean behind, HolePictures known)
    {
        HoleOrder order = this.isFlat() ? null : HoleOrder.of(deform);

        if (order == null)
        {
            return null;
        }

        boolean stuck = order.isStuck();
        int most = stuck ? CarriedDeform.FINE : GeometryMesh.MAX_PARTS;
        int[] blocks = fewer(this.blocks(deform, order::blocks, whole && !stuck, true, most), this.blocks(deform, order::blocks, whole && !stuck, false, most));

        if (blocks[0] == 0 || blocks[1] == 0)
        {
            return null;
        }

        GeometryKey key = new GeometryKey().add(order.key()).add(blocks[0]).add(blocks[1]).add(behind);

        for (float[] values : new float[][] {this.xs, this.ys, this.points})
        {
            key.add(Arrays.hashCode(values));
        }

        SheetBlocks grid = new SheetBlocks(this, deform.body().bone(), ends(this.xs, blocks[0]), ends(this.ys, blocks[1]), behind);
        HolePicture picture = known.get(key, () -> HolePicture.ofGrid(blocks[0], blocks[1], grid::get, order));

        return picture == null ? null : new SheetPicture(picture, order, this.xs[0], this.ys[0], this.xs[this.xs.length - 1] - this.xs[0], this.ys[this.ys.length - 1] - this.ys[0]);
    }

    /** They grow until there are not too many. */
    private static int[] fewer(int across, int down)
    {
        int cells = GeometryDetail.cells(MAX_CELLS);

        while ((long) across * down > cells)
        {
            across = (across + 1) / 2;
            down = (down + 1) / 2;
        }

        return new int[] {across, down};
    }

    /** @return where the lines of the grid have to be along both sides, for some number of cuts of each edge */
    private float[][] lines(BoneDeform deform, List<MeshDeform> asked, ToIntBiFunction<MeshDeform, GeometryEdge> cuts)
    {
        int cells = GeometryDetail.cells(MAX_CELLS);
        int most = asked.stream().mapToInt(MeshDeform::mostParts).max().orElse(GeometryMesh.MAX_PARTS);
        float[] xs = this.parts(deform, asked, cuts, most, true);
        float[] ys = this.parts(deform, asked, cuts, most, false);

        while (most > 1 && (long) xs.length * ys.length > cells)
        {
            most /= 2;
            xs = this.parts(deform, asked, cuts, most, true);
            ys = this.parts(deform, asked, cuts, most, false);
        }

        return new float[][] {xs, ys};
    }

    private SheetHoles holes(BoneDeform deform, List<MeshDeform> asked, boolean whole, boolean behind, SheetHoles.Known known)
    {
        GeometryKey pattern = known == null || deform.body().rest() != null ? null : deform.pattern();

        if (pattern == null)
        {
            return this.holes(deform, asked, whole, behind);
        }

        for (float[] values : new float[][] {this.xs, this.ys, this.points})
        {
            pattern.add(Arrays.hashCode(values));
        }

        return known.get(pattern.add(whole).add(behind), () -> this.holes(deform, asked, whole, behind));
    }

    private SheetHoles holes(BoneDeform deform, List<MeshDeform> asked, boolean whole, boolean behind)
    {
        SheetBlocks blocks = this.blocks(deform, asked, whole, behind);

        return SheetHoles.of(blocks.xs(), blocks.ys(), chosen(deform, asked, blocks));
    }

    private SheetBlocks blocks(BoneDeform deform, List<MeshDeform> asked, boolean whole, boolean behind)
    {
        ToIntFunction<GeometryEdge> along = (edge) -> asked.stream().filter(MeshDeform::choosesBlocks).mapToInt((each) -> each.blocks(edge)).max().orElse(0);
        int[] blocks = fewer(this.blocks(deform, along, whole, true, GeometryMesh.MAX_PARTS), this.blocks(deform, along, whole, false, GeometryMesh.MAX_PARTS));
        int across = blocks[0];
        int down = blocks[1];
        float[][] parts = across > 0 && down > 0 ? null : this.lines(deform, asked, (each, edge) -> each.cuts(edge, deform));
        float[] xs = across > 0 ? ends(this.xs, across) : parts[0];
        float[] ys = down > 0 ? ends(this.ys, down) : parts[1];

        return new SheetBlocks(this, deform.body().bone(), xs, ys, behind);
    }

    private GeometrySheet after(GeometrySheet before, SheetBlocks blocks)
    {
        this.before = before;
        this.blocks = blocks;

        return this;
    }

    /** The cells of an image, which are cut from their lowest corner to the highest one. */
    public DeformedMesh faces()
    {
        return this.faces(false);
    }

    /**
     * @param across whether each cell is drawn as two triangles cut from the end of its first row to the start of the next one, and not from its lowest corner to the highest
     * @return where its cells were and are, with nothing left out, for what is stuck to them, or {@code null} when nothing was done to it
     */
    public DeformedMesh faces(boolean across)
    {
        if (this.before == null)
        {
            return null;
        }

        int columns = this.xs.length - 1;
        int cells = columns * (this.ys.length - 1);
        float[] moved = new float[cells * 18];
        float[] rest = new float[moved.length];
        int[] sources = new int[cells * 2];
        boolean[] drawn = new boolean[sources.length];
        GeometryBlock[] blocks = this.blocks == null ? null : new GeometryBlock[sources.length];

        for (int cell = 0; cell < cells; cell++)
        {
            GeometryBlock block = blocks == null ? null : this.blocks.at(mix(this.xs[cell % columns], this.xs[cell % columns + 1], 0.5F), mix(this.ys[cell / columns], this.ys[cell / columns + 1], 0.5F));
            int first = cell / columns * this.xs.length + cell % columns;
            int next = first + this.xs.length;
            int[] corners = across ? new int[] {first, first + 1, next, first + 1, next + 1, next} : new int[] {first, first + 1, next + 1, first, next + 1, next};

            for (int i = 0; i < corners.length; i++)
            {
                System.arraycopy(this.points, corners[i] * 3, moved, cell * 18 + i * 3, 3);
                System.arraycopy(this.before.points, corners[i] * 3, rest, cell * 18 + i * 3, 3);
            }

            for (int i = cell * 2; i < cell * 2 + 2; i++)
            {
                /* Each triangle by itself, as the surface can be curved */
                sources[i] = i;
                drawn[i] = this.kept == null || this.kept[cell];

                if (blocks != null)
                {
                    blocks[i] = block;
                }
            }
        }

        return DeformedMesh.surface(moved, rest, sources, this.kept == null ? null : drawn, blocks);
    }

    /** @return the normals once the points are somewhere else: each one turns as the surface does around it */
    private float[] turned(float[] moved)
    {
        float[] turned = new float[this.normals.length];
        Vector3f alongX = new Vector3f();
        Vector3f alongY = new Vector3f();
        Vector3f normal = new Vector3f();
        Quaternionf turn = new Quaternionf();

        for (int i = 0; i < turned.length / 3; i++)
        {
            this.along(this.points, i, true, alongX);
            this.along(this.points, i, false, alongY);

            Vector3f before = alongX.cross(alongY, new Vector3f()).normalize();

            this.along(moved, i, true, alongX);
            this.along(moved, i, false, alongY);

            Vector3f after = alongX.cross(alongY, new Vector3f()).normalize();

            get(this.normals, i, normal);

            if (before.isFinite() && after.isFinite())
            {
                turn.rotationTo(before, after).transform(normal);
            }

            set(turned, i, normal);
        }

        return turned;
    }

    /** How many times further apart the sides of its cells are, on average, once the points are somewhere else. */
    private float stretched(float[] moved, boolean x)
    {
        int columns = this.xs.length;
        float before = 0F;
        float after = 0F;

        for (int row = 0; row < this.ys.length - 1; row++)
        {
            for (int column = 0; column < columns - 1; column++)
            {
                int i = row * columns + column;

                before += apart(this.points, i, x ? 1 : columns, x ? columns : 1);
                after += apart(moved, i, x ? 1 : columns, x ? columns : 1);
            }
        }

        float stretch = after / before;

        return Float.isFinite(stretch) && stretch > 0F ? stretch : 1F;
    }

    /** From a side of a cell to the one in front of it, straight across. */
    private static float apart(float[] points, int i, int across, int along)
    {
        Vector3f from = get(points, i, new Vector3f());
        Vector3f side = get(points, i + along, new Vector3f()).sub(from);
        Vector3f way = get(points, i + across, new Vector3f()).sub(from);
        float length = side.length();

        return length > 0F ? way.cross(side).length() / length : 0F;
    }

    /**
     * @param most the most parts each block of length is cut into, a power of 2
     * @return where the lines of the grid have to be along a side for the deforms to bend it well: the ones there are, and more between them
     */
    private float[] parts(BoneDeform deform, List<MeshDeform> asked, ToIntBiFunction<MeshDeform, GeometryEdge> number, int most, boolean x)
    {
        float[] lines = x ? this.xs : this.ys;
        int[] pieces = new int[lines.length - 1];
        int all = 0;

        for (int i = 0; i < pieces.length; i++)
        {
            /* An edge is asked about by blocks, as the faces of a limb are not much longer than one */
            pieces[i] = Math.max(1, Math.min(MAX_PIECES, (int) Math.ceil(this.length(deform, lines[i], lines[i + 1], x) - TINY)));
            all += pieces[i];
        }

        float[] parts = new float[all * most + 1];
        int count = 0;

        for (int i = 0; i < pieces.length; i++)
        {
            for (int piece = 0; piece < pieces[i]; piece++)
            {
                float from = mix(lines[i], lines[i + 1], (float) piece / pieces[i]);
                float to = mix(lines[i], lines[i + 1], (piece + 1F) / pieces[i]);
                int cuts = this.cuts(deform, asked, number, from, to, x, most);

                for (int cut = 0; cut < cuts; cut++)
                {
                    parts[count] = mix(from, to, (float) cut / cuts);
                    count += 1;
                }
            }
        }

        parts[count] = lines[lines.length - 1];

        return Arrays.copyOf(parts, count + 1);
    }

    static float mix(float a, float b, float part)
    {
        return a * (1F - part) + b * part;
    }

    /** The most parts some of the edges that go from one line to another need. */
    private int cuts(BoneDeform deform, List<MeshDeform> asked, ToIntBiFunction<MeshDeform, GeometryEdge> number, float from, float to, boolean x, int most)
    {
        int cuts = 1;

        for (float line : this.across(x))
        {
            GeometryEdge edge = this.edge(deform, from, to, line, x);

            for (MeshDeform each : asked)
            {
                cuts = edge.length() > 0F ? Math.max(cuts, number.applyAsInt(each, edge)) : cuts;
            }
        }

        return Math.min(cuts <= 1 ? 1 : Integer.highestOneBit(cuts - 1) * 2, most);
    }

    /**
     * @param along how many there are along an edge
     * @param most  the most of them in one block of length
     * @return how many blocks there are along a side, or 0 when each cell is one
     */
    private int blocks(BoneDeform deform, ToIntFunction<GeometryEdge> along, boolean whole, boolean x, int most)
    {
        float[] lines = x ? this.xs : this.ys;
        float length = 0F;

        for (int i = 0; i < lines.length - 1; i++)
        {
            length += this.length(deform, lines[i], lines[i + 1], x);
        }

        /* Many small faces have the blocks they would have in one block of length, one after another */
        float times = whole ? 1F : Math.max(1F, length);
        GeometryEdge edge = this.edge(deform, lines[0], mix(lines[0], lines[lines.length - 1], 1F / times), this.across(x)[1], x);
        GeometryEdge asks = new GeometryEdge(edge.boneA(), edge.boneB(), edge.a(), edge.b(), edge.length(), length / times * GeometryEdge.TEXELS);

        return Math.min(GeometryDetail.cells(MAX_CELLS), Math.round(Math.min(along.applyAsInt(asks), most) * times));
    }

    /** @return where each one of some equal parts of a side starts, and where the last one ends */
    private static float[] ends(float[] lines, int count)
    {
        float[] ends = new float[count + 1];

        for (int i = 0; i < ends.length; i++)
        {
            ends[i] = mix(lines[0], lines[lines.length - 1], (float) i / count);
        }

        return ends;
    }

    /** @return whether each block is drawn */
    private static boolean[] chosen(BoneDeform deform, List<MeshDeform> asked, SheetBlocks blocks)
    {
        boolean[] chosen = new boolean[blocks.count()];

        for (int i = 0; i < chosen.length; i++)
        {
            GeometryBlock block = blocks.get(i);

            chosen[i] = asked.stream().allMatch((each) -> !each.choosesBlocks() || each.keeps(block, deform));
        }

        return chosen;
    }

    /** @return the same for the cells of a grid that has all the lines of another one, and more */
    private static boolean[] kept(float[] xs, float[] ys, float[] holeXs, float[] holeYs, boolean[] chosen)
    {
        boolean[] kept = new boolean[(xs.length - 1) * (ys.length - 1)];

        for (int i = 0; i < kept.length; i++)
        {
            int row = i / (xs.length - 1);
            int column = i % (xs.length - 1);

            kept[i] = chosen[cell(holeYs, mix(ys[row], ys[row + 1], 0.5F)) * (holeXs.length - 1) + cell(holeXs, mix(xs[column], xs[column + 1], 0.5F))];
        }

        return kept;
    }

    /** The lines a side is measured along: both ends of it can be a point, as the poles of a sphere are. */
    private float[] across(boolean x)
    {
        float[] lines = x ? this.ys : this.xs;

        return new float[] {lines[0], lines[lines.length / 2], lines[lines.length - 1]};
    }

    private GeometryEdge edge(BoneDeform deform, float from, float to, float line, boolean x)
    {
        Vector3f a = this.at(x ? from : line, x ? line : from, new Vector3f(), new Vector3f());
        Vector3f b = this.at(x ? to : line, x ? line : to, new Vector3f(), new Vector3f());

        return new GeometryEdge(deform.body().bone(), deform.body().bone(), a, b, a.distance(b), deform.length(a, b) * GeometryEdge.TEXELS);
    }

    /** From one line to another in blocks, where they are the furthest apart. */
    private float length(BoneDeform deform, float from, float to, boolean x)
    {
        float length = 0F;

        for (float line : this.across(x))
        {
            length = Math.max(length, this.edge(deform, from, to, line, x).texels() / GeometryEdge.TEXELS);
        }

        return length;
    }

    /** @return the same sheet further from its plane, everywhere as much, on the side the surface looks to */
    public GeometrySheet away(float distance)
    {
        float[] away = this.points.clone();

        for (int i = 0; i < away.length; i++)
        {
            away[i] += this.normals[i] * distance;
        }

        return new GeometrySheet(this.xs, this.ys, away, this.normals, this.kept, this.stretchX, this.stretchY).with(this.picture);
    }

    private GeometrySheet with(SheetPicture picture)
    {
        this.picture = picture;

        return this;
    }

    /** @return the same with something that has to be left out by who draws it */
    public GeometrySheet holed(SheetPicture picture)
    {
        return new GeometrySheet(this.xs, this.ys, this.points, this.normals, this.kept, this.stretchX, this.stretchY).with(picture);
    }

    /** What who draws it has to leave out, or {@code null}. */
    public SheetPicture picture()
    {
        return this.picture;
    }

    /**
     * @param other for one with nothing to leave out
     * @return where a place of the plane is on the picture of the holes. What is out of the plane is where its edge is
     */
    public int spot(float x, float y, int other)
    {
        return this.picture == null ? other : this.picture.spot(x, y);
    }

    /** Where a place of the plane is, and where the surface looks there. */
    public Vector3f at(float x, float y, Vector3f point, Vector3f normal)
    {
        float[] corner = new float[CORNER];

        this.place(cell(this.xs, x), cell(this.ys, y), x, y, 0F, 0F, 0F, 1F, corner, 0);
        normal.set(corner[3], corner[4], corner[5]);

        return point.set(corner[0], corner[1], corner[2]);
    }

    /**
     * Gives what a flat quad is now. It has to go along the plane or stand on it, with its sides along the ones of the plane.
     *
     * @param corners three for each of its four corners: the place on the plane and how far from it
     */
    public void write(float[] corners, float normalX, float normalY, float normalZ, Sink sink)
    {
        float[] quad = new float[CORNER * 4];

        if (this.isFlat())
        {
            for (int i = 0; i < 4; i++)
            {
                System.arraycopy(corners, i * 3, quad, i * CORNER, 3);
                quad[i * CORNER + 3] = normalX;
                quad[i * CORNER + 4] = normalY;
                quad[i * CORNER + 5] = normalZ;
                quad[i * CORNER + 6] = corners[i * 3];
                quad[i * CORNER + 7] = corners[i * 3 + 1];
            }

            sink.quad(quad);

            return;
        }

        float[] along = this.stops(corners, 1);
        float[] down = this.stops(corners, 3);
        /* One that stands right on a line is of the cell it is the end of */
        float insideX = normalX * (this.xs[this.xs.length - 1] - this.xs[0]) * TINY;
        float insideY = normalY * (this.ys[this.ys.length - 1] - this.ys[0]) * TINY;

        for (int i = 0; i < down.length - 1; i++)
        {
            for (int j = 0; j < along.length - 1; j++)
            {
                float s = (along[j] + along[j + 1]) / 2F;
                float t = (down[i] + down[i + 1]) / 2F;
                int column = cell(this.xs, part(corners, 0, s, t) - insideX);
                int row = cell(this.ys, part(corners, 1, s, t) - insideY);

                if (this.kept != null && !this.kept[row * (this.xs.length - 1) + column])
                {
                    continue;
                }

                for (int k = 0; k < 4; k++)
                {
                    s = along[k == 1 || k == 2 ? j + 1 : j];
                    t = down[k >= 2 ? i + 1 : i];

                    this.place(column, row, part(corners, 0, s, t), part(corners, 1, s, t), part(corners, 2, s, t), normalX, normalY, normalZ, quad, k * CORNER);
                }

                sink.quad(quad);
            }
        }
    }

    private static float part(float[] corners, int axis, float s, float t)
    {
        return mix(mix(corners[axis], corners[3 + axis], s), mix(corners[9 + axis], corners[6 + axis], s), t);
    }

    /** @return where a side of a quad meets the lines of the grid, from 0 at its start to 1 at its end, both included */
    private float[] stops(float[] corners, int to)
    {
        float alongX = corners[to * 3] - corners[0];
        float alongY = corners[to * 3 + 1] - corners[1];
        boolean x = Math.abs(alongX) >= Math.abs(alongY);
        float way = x ? alongX : alongY;
        float from = corners[x ? 0 : 1];
        float[] lines = x ? this.xs : this.ys;

        if (way == 0F)
        {
            return new float[] {0F, 1F};
        }

        float[] stops = new float[lines.length + 2];
        int count = 1;

        for (int i = 0; i < lines.length; i++)
        {
            float stop = (lines[way > 0F ? i : lines.length - 1 - i] - from) / way;

            if (stop > stops[count - 1] + TINY && stop < 1F - TINY)
            {
                stops[count] = stop;
                count += 1;
            }
        }

        stops[count] = 1F;

        return Arrays.copyOf(stops, count + 1);
    }

    /** Writes a corner of a cell, or of what is past the edge of the grid next to it. */
    private void place(int column, int row, float x, float y, float z, float normalX, float normalY, float normalZ, float[] out, int at)
    {
        int columns = this.xs.length;
        int i = row * columns + column;
        float onX = Math.max(this.xs[0], Math.min(this.xs[columns - 1], x));
        float onY = Math.max(this.ys[0], Math.min(this.ys[this.ys.length - 1], y));
        float right = (onX - this.xs[column]) / (this.xs[column + 1] - this.xs[column]);
        float down = (onY - this.ys[row]) / (this.ys[row + 1] - this.ys[row]);
        float overX = (x - onX) * this.stretchX;
        float overY = (y - onY) * this.stretchY;
        /* Between two points the mix of their directions is shorter than each of them */
        float unitX = this.unit(this.outX, i, right, down);
        float unitY = this.unit(this.outY, i, right, down);
        float unit = this.unit(this.normals, i, right, down);
        float length = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float away = this.value(this.normals, i, axis, right, down) * unit;
            float outX = this.value(this.outX, i, axis, right, down) * unitX;
            float outY = this.value(this.outY, i, axis, right, down) * unitY;
            float normal = away * normalZ + outX * normalX + outY * normalY;

            out[at + axis] = this.value(this.points, i, axis, right, down) + outX * overX + outY * overY + away * z;
            out[at + 3 + axis] = normal;
            length += normal * normal;
        }

        length = (float) Math.sqrt(length);

        for (int axis = 3; axis < 6 && length > 0F; axis++)
        {
            out[at + axis] /= length;
        }

        out[at + 6] = x;
        out[at + 7] = y;
    }

    /** @return what makes a direction at a place of a cell a unit long */
    private float unit(float[] values, int i, float right, float down)
    {
        float length = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float value = this.value(values, i, axis, right, down);

            length += value * value;
        }

        return length > 0F ? 1F / (float) Math.sqrt(length) : 0F;
    }

    private float value(float[] values, int i, int axis, float right, float down)
    {
        int below = i + this.xs.length;

        return mix(mix(values[i * 3 + axis], values[i * 3 + 3 + axis], right), mix(values[below * 3 + axis], values[below * 3 + 3 + axis], right), down);
    }
}
