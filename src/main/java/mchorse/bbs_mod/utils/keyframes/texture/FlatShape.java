package mchorse.bbs_mod.utils.keyframes.texture;

/**
 * How a flat form shows its image, in shares of the image so that any resolution of it fits: the quad is centred, one block on
 * its long side, in the XY plane of the form.
 *
 * @param halfWidth  the width of the quad that the whole shown range would take
 * @param halfHeight the same for the height
 * @param resize     whether the cropped part is stretched over the whole quad
 * @param left       the left edge of the part that is left after the crop
 * @param top        its top edge
 * @param right      its right edge
 * @param bottom     its bottom edge
 * @param offsetU    how far the image is slid under the quad, across
 * @param offsetV    the same, down
 * @param rotation   how much the image is turned under the quad, in degrees
 */
public record FlatShape(
    float halfWidth, float halfHeight, boolean resize, float left, float top, float right, float bottom,
    float offsetU, float offsetV, float rotation
)
{
}
