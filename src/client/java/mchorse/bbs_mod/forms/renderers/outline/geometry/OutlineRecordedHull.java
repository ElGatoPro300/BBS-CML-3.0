package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.utils.AABB;

/**
 * The hull of a mesh that does not move (a block, an item, a structure): the geometry of the hull at any width, made from the triangles that were recorded once. It is the BOBJ hull without
 * the skinning: the same welding of the vertices ({@link OutlineWeld}), the same push along the miter directions of each corner ({@link OutlineBobjMiter}), the same copies of the sheets
 * and walls on their open edges ({@link OutlineHullLayout}). The pose is the rest pose, so the directions are made once and a width costs one pass over the vertices. Drawing it is up to
 * the form that owns it. No graphics context is needed.
 */
public final class OutlineRecordedHull
{
    private final OutlineHullLayout layout;
    private final float[] positions;
    private final boolean seeThrough;
    private final AABB box;

    private static AABB boxOf(float[] positions)
    {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

        for (int i = 0; i < positions.length; i++)
        {
            min[i % 3] = Math.min(min[i % 3], positions[i]);
            max[i % 3] = Math.max(max[i % 3], positions[i]);
        }

        return positions.length == 0 ? null : AABB.fromTwoPoints(min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    /** @param mesh the triangles, with the normals that say which side of each one is outside */
    public OutlineRecordedHull(OutlineRecordedMesh mesh)
    {
        this.positions = mesh.positions();
        this.seeThrough = mesh.isSeeThrough();
        this.layout = new OutlineHullLayout(this.positions, mesh.normals(), mesh.texCoords(), null, null);
        this.layout.pose(this.positions);
        this.layout.light(OutlineWeld.smooth(this.positions, mesh.normals()));
        this.box = boxOf(this.positions);
    }

    /** @return the box around the mesh, in the units it was recorded in, or {@code null} for one with no vertices */
    public AABB box()
    {
        return this.box;
    }

    /**
     * @param distance how far the hull is from the mesh, in the units of the positions it was recorded in
     * @return the positions of the vertices of the hull at that distance: the mesh, the copies of the sheets with an open edge, then the walls
     */
    public float[] extrude(float distance)
    {
        float[] out = new float[this.layout.total() * 3];

        this.layout.extrude(this.positions, distance, out);

        return out;
    }

    /** @return whether the form lets what is behind it be seen where it is drawn (see {@link OutlineRecordedMesh#seeThrough}) */
    public boolean isSeeThrough()
    {
        return this.seeThrough;
    }

    /** @return the number of vertices of the hull; the first {@link #meshVertices()} are the mesh itself */
    public int vertexCount()
    {
        return this.layout.total();
    }

    public int meshVertices()
    {
        return this.layout.count();
    }

    /** @return the first vertex of the walls: the vertices from there on are the walls, so a hull without them stops there */
    public int firstWall()
    {
        return this.layout.base();
    }

    /** @return the normals that point into the mesh, for the light, for every vertex of the hull */
    public float[] inward()
    {
        return this.layout.inward();
    }

    /** @return the normals of the vertices as they were recorded (the copies and the walls turned around) */
    public float[] normals()
    {
        return this.layout.restNormals();
    }

    /** @return the positions of the vertices of the hull before they are pushed out (the copies and the walls stand at the vertex of the mesh they come from) */
    public float[] restPositions()
    {
        return this.layout.restPositions();
    }

    public float[] texCoords()
    {
        return this.layout.restTexCoords();
    }
}
