package mchorse.bbs_mod.modifiers.geometry.mesh;

/** Takes the corners of some quads, four by four. Zero-UI. */
@FunctionalInterface
public interface QuadSink
{
    /** @param weights how much of each corner of the quad it was cut from the point is, so whatever else they have can be mixed. It is read and never changed */
    void corner(float x, float y, float z, float normalX, float normalY, float normalZ, float[] weights);
}
