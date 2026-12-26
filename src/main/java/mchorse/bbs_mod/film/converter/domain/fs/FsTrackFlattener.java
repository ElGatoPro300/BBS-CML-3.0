package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.film.converter.domain.tracks.FsConstraintMerger;
import mchorse.bbs_mod.film.converter.domain.tracks.FsKeyframeBaker;
import mchorse.bbs_mod.film.converter.domain.tracks.FsLoops;
import mchorse.bbs_mod.film.converter.domain.tracks.FsMotion;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** The tracks of BBS FS as the map of keys of 3.0, with the body parts by position. */
public final class FsTrackFlattener
{
    private static final String BONES = "pose.bones.";

    /** Properties a form has in BBS FS and not in 3.0. */
    private static final Set<String> UNSUPPORTED = Set.of(
        "cem_sitting", "cem_tamed", "cem_aggressive", "cem_on_shoulder", "cem_burning", "cem_in_lava",
        "cem_climbing", "cem_crawling", "cem_health"
    );

    /** Types that hold their value in BBS FS, which writes it as a keyframe without an interpolation. */
    private static final Set<String> STEPPED = Set.of("boolean", "integer", "string", "block_state", "item_stack");

    private static final Set<String> SUPPORTED = new HashSet<>(Interpolations.MAP.keySet());

    static
    {
        SUPPORTED.add(FsMotion.STEP_TICK);
    }

    private FsTrackFlattener()
    {}

    /**
     * Gives the tracks to their holder, a replay or an animation state.
     *
     * @param root  the form the tracks belong to, as it was before the conversion
     * @param place where that form is in the replay, by the positions of the body parts
     */
    public static void migrate(MapType holder, MapType properties, MapType root, String place, FsReferences references, FsModifiers modifiers, MigrationContext context)
    {
        MapType result = new MapType();
        MapType keyed = new MapType();
        Map<String, Map<String, MapType>> constraints = new LinkedHashMap<>();
        String path = context.getPath();

        for (FsTrack track : FsTrackReader.read(properties, context))
        {
            context.path(path + "." + track.describe());

            String form = FsReferences.formPath(root, track.form());
            String key = key(track, FsReferences.form(root, track.form()));

            if (form == null)
            {
                context.issue("missing_target", track.form());
            }
            else if (track.kind().equals(FsTrack.MATERIAL_PROPERTY))
            {
                FsMaterials.track(track, FsModifiers.join(place, form), modifiers, keyed, context);
            }
            else if (key == null)
            {
                context.issue("unsupported_type", track.describe());
            }
            else if (track.kind().equals(FsTrack.BONE_CONSTRAINT))
            {
                MapType channel = track.channel().copy().asMap();

                if (!channel.getList("keyframes").isEmpty())
                {
                    convert(channel, context);
                    constraints.computeIfAbsent(prefixed(form, key), (id) -> new LinkedHashMap<>()).put(track.subject(), channel);
                }
            }
            else
            {
                MapType channel = track.channel().copy().asMap();

                interpolations(channel, context);

                if (track.kind().equals(FsTrack.PROPERTY))
                {
                    FsFormTypes.track(FsReferences.form(root, track.form()), track.subject(), channel, context);
                }

                if (!overlay(track, channel, FsModifiers.join(place, form), modifiers, keyed, context))
                {
                    put(result, prefixed(form, key), channel, references, context);
                }
            }
        }

        context.path(path);

        for (Map.Entry<String, Map<String, MapType>> entry : constraints.entrySet())
        {
            result.put(entry.getKey(), FsConstraintMerger.merge(entry.getValue(), context));
        }

        holder.put("properties", result);

        if (!keyed.isEmpty())
        {
            holder.put("modifier_keyframes", keyed);
        }
    }

    /**
     * Takes the overlay colors of a track to the modifiers.
     *
     * @return whether the track had nothing else
     */
    private static boolean overlay(FsTrack track, MapType channel, String place, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        if (channel.getList("keyframes").isEmpty())
        {
            return track.subject().equals(FsOverlayColors.FIELD);
        }

        if (track.kind().equals(FsTrack.BONE))
        {
            FsOverlayColors.bone(channel, track.subject(), place, modifiers, keyed, context);
        }
        else if (track.subject().equals(FsOverlayColors.FIELD))
        {
            FsOverlayColors.track(channel, place, modifiers, keyed, context);

            return true;
        }
        else if (channel.getString("type").equals("pose"))
        {
            FsOverlayColors.pose(track.subject(), channel, place, modifiers, keyed, context);
        }

        return false;
    }

    private static String prefixed(String form, String key)
    {
        return form.isEmpty() ? key : form + "/" + key;
    }

    /** The key of a track in 3.0 within its form, null when 3.0 has no such track. */
    private static String key(FsTrack track, MapType form)
    {
        return switch (track.kind())
        {
            case FsTrack.PROPERTY -> UNSUPPORTED.contains(track.subject()) ? null : FsFormTypes.property(form, track.subject());
            case FsTrack.BONE -> BONES + track.subject();
            case FsTrack.BONE_CONSTRAINT -> "constraints";
            case FsTrack.MATERIAL_TEXTURE -> track.subject().isEmpty() ? null : FsMaterials.texture(track.subject());
            case FsTrack.IK_CONTROLS -> "ik";
            case FsTrack.PHYSICS_CONTROLS -> "physics";
            case FsTrack.WIND_CONTROLS -> "wind";
            default -> null;
        };
    }

    private static void put(MapType result, String key, MapType channel, FsReferences references, MigrationContext context)
    {
        if (result.has(key))
        {
            context.issue("channel_collision", key);

            return;
        }

        if (channel.getString("type").equals(FsAnchorMigrator.CHANNEL_TYPE))
        {
            FsAnchorMigrator.channel(channel, references, context);
        }

        FsKeyframeBaker.bake(channel, context);
        result.put(key, channel);
    }

    /** Makes a channel whose values are already the ones of 3.0 one it can play. */
    public static void convert(MapType channel, MigrationContext context)
    {
        interpolations(channel, context);
        FsKeyframeBaker.bake(channel, context);
    }

    /**
     * Gives a channel the keyframes of its loops, leaves in it only the interpolations {@link FsKeyframeBaker} knows, and says in
     * writing the ones BBS FS takes for granted.
     */
    public static void interpolations(MapType channel, MigrationContext context)
    {
        FsLoops.expand(channel, context);

        boolean stepped = STEPPED.contains(channel.getString("type"));

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (!(entry instanceof MapType key))
            {
                continue;
            }

            key.remove("filled");

            if (!key.has("interp"))
            {
                if (stepped)
                {
                    key.putString("interp", Interpolations.CONST.getKey());
                }
            }
            else if (!SUPPORTED.contains(InterpolationMigration.id(key.get("interp"))))
            {
                key.put("interp", InterpolationMigration.normalize(key.get("interp"), context));
            }
        }
    }
}
