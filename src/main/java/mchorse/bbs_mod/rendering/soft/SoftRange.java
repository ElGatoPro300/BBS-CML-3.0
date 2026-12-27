package mchorse.bbs_mod.rendering.soft;

/**
 * What of a form is drawn, by how far from the camera it is.
 *
 * @param nearSq the squared distance it starts at
 * @param farSq  the one it ends before
 */
public record SoftRange(double nearSq, double farSq)
{
    public static final SoftRange ALL = new SoftRange(0D, Double.POSITIVE_INFINITY);

    public boolean contains(double distanceSq)
    {
        return distanceSq >= this.nearSq && distanceSq < this.farSq;
    }
}
