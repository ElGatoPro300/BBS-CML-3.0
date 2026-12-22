package mchorse.bbs_mod.forms.forms.particlegroup;

import java.util.Map;

/**
 * The categories that the tracks of an emitter of a Particle group are gathered in, in the order they are listed in the timeline, and the name
 * of each track (ET0). A track is named by the id of its value in {@link ParticleEmitterEntry}; the ones that are not in the table (a value added
 * to the emitter and forgotten here) go to {@link #OTHER} with their id as the name, so they still show up. Pure Java: the keys are the ids of
 * the localization, resolved by whoever shows them.
 */
public enum ParticleEmitterTrackCategory
{
    EMISSION("emission"),
    PARTICLE("particle"),
    AREA("area"),
    OFFSET("offset"),
    MOTION("motion"),
    OTHER("other");

    private static final String CATEGORY_KEY = "bbs.ui.forms.editors.particle_group.category.";
    private static final String TRACK_KEY = "bbs.ui.forms.editors.particle_group.track.";

    private static final Map<String, Track> TRACKS = Map.ofEntries(
        Map.entry("enabled", named(EMISSION, "enabled")),
        Map.entry("burst", named(EMISSION, "burst")),
        Map.entry("count", named(EMISSION, "count")),
        Map.entry("frequency", named(EMISSION, "frequency")),
        Map.entry("chance", named(EMISSION, "chance")),
        Map.entry("seed", named(EMISSION, "seed")),
        Map.entry("particle", named(PARTICLE, "particle")),
        Map.entry("arguments", named(PARTICLE, "arguments")),
        Map.entry("shape", named(AREA, "shape")),
        Map.entry("radius", named(AREA, "radius")),
        Map.entry("area_x", axis(AREA, "X")),
        Map.entry("area_y", axis(AREA, "Y")),
        Map.entry("area_z", axis(AREA, "Z")),
        Map.entry("offset_x", axis(OFFSET, "X")),
        Map.entry("offset_y", axis(OFFSET, "Y")),
        Map.entry("offset_z", axis(OFFSET, "Z")),
        Map.entry("velocity_x", axis(MOTION, "X")),
        Map.entry("velocity_y", axis(MOTION, "Y")),
        Map.entry("velocity_z", axis(MOTION, "Z")),
        Map.entry("scatter", named(MOTION, "scatter"))
    );

    private final String id;

    /**
     * How a track is named: by a localized key, or by a text that is not translated (an axis).
     *
     * @param category the category the track is listed in
     * @param key the id of the localized name, or an empty text when the name is {@code constant}
     * @param constant the name as it is, or an empty text when the name is the localized {@code key}
     */
    public record Track(ParticleEmitterTrackCategory category, String key, String constant)
    {}

    ParticleEmitterTrackCategory(String id)
    {
        this.id = id;
    }

    private static Track named(ParticleEmitterTrackCategory category, String id)
    {
        return new Track(category, TRACK_KEY + id, "");
    }

    private static Track axis(ParticleEmitterTrackCategory category, String axis)
    {
        return new Track(category, "", axis);
    }

    /** @return the category and the name of the track of a value, by the id of the value; a value that is not known is in {@link #OTHER} named by its id */
    public static Track of(String valueId)
    {
        Track track = TRACKS.get(valueId);

        return track != null ? track : new Track(OTHER, "", valueId);
    }

    /** @return whether the table has the value, so a value that is not in it can be told from the ones that are */
    public static boolean knows(String valueId)
    {
        return TRACKS.containsKey(valueId);
    }

    /** @return the id of the category, to tell it apart in the ids of the groups of the timeline */
    public String id()
    {
        return this.id;
    }

    /** @return the id of the localized name of the category */
    public String key()
    {
        return CATEGORY_KEY + this.id;
    }
}
