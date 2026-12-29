package mchorse.bbs_mod.modifiers.geometry.mesh;

/** Which block of a dissolve each place of some faces is on, for what is stuck to them: it is there or not as the block under it. It is read and never changed. Zero-UI. */
interface FaceBlocks
{
    /**
     * @param triangle one of the triangles of the faces
     * @param weights  how much of each of its corners a place is
     * @return the block that is there, where the faces are at rest, or {@code null} for one that is never gone
     */
    GeometryBlock at(int triangle, float[] weights);

    /** What the blocks are, wherever the faces are taken to. */
    GeometryKey key();
}
