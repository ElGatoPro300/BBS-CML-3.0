package mchorse.bbs_mod.api.film;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Vector3dc;

/**
 * What a light of a project of another program is at a moment. It points along the Z axis of its form.
 *
 * @param strength 1 for the usual light of the program: what it lights shows its own colors
 * @param range where it ends, in blocks
 * @param fade the part of the range, at its end, in which it fades (0 to 1)
 * @param angle the whole angle of the cone of a spotlight, in degrees
 * @param sharpness the part of the radius of the cone, from its middle, that has all of the light (0 to 1)
 * @param size how wide the lamp is, in blocks: it softens the shadows
 * @param volume how much it is seen in the air, 0 when it is not
 * @param mask the picture a spotlight projects, or {@code null}
 * @param maskScale how big that picture is: 1 when it fills the cone, and around a smaller one there is no light
 * @param direction where it points, in the axes of the world
 * @param up where the top of the lamp and of its picture is, in the axes of the world
 */
public record ImportedLight(
    Kind kind, Color color, double strength, double range, double fade, double angle, double sharpness,
    double size, boolean shadows, double volume, Link mask, double maskScale, Vector3dc direction, Vector3dc up
)
{
    public enum Kind
    {
        POINT,
        SPOT
    }
}
