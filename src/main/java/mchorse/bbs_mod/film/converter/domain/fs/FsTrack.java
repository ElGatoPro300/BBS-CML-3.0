package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.MapType;

/**
 * One keyframe track of BBS FS, wherever its address was written (a track list or the older map of keys).
 *
 * @param form     path of ids of the form it animates, from the form the tracks belong to; empty for that form
 * @param subject  the property, bone, material or chain
 * @param property the property of the material, for the tracks of a material
 */
public record FsTrack(String kind, String form, String subject, String property, MapType channel)
{
    public static final String PROPERTY = "property";
    public static final String BONE = "bone";
    public static final String BONE_CONSTRAINT = "bone_constraint";
    public static final String MATERIAL_TEXTURE = "material_texture";
    public static final String MATERIAL_PROPERTY = "material_prop";
    public static final String IK_TARGET = "ik_target";
    public static final String POLE_TARGET = "pole_target";
    public static final String PHYSICS_TARGET = "physics_target";
    public static final String IK_CONTROLS = "ik_controls";
    public static final String PHYSICS_CONTROLS = "physics_controls";
    public static final String WIND_CONTROLS = "wind_controls";

    /** The track named for a report. */
    public String describe()
    {
        StringBuilder builder = new StringBuilder("track.").append(this.kind);

        for (String part : new String[] {this.form, this.subject, this.property})
        {
            if (!part.isEmpty())
            {
                builder.append(':').append(part);
            }
        }

        return builder.toString();
    }
}
