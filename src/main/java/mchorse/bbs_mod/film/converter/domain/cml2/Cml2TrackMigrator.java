package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.BlockRepeatMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.FormMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.LightingMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.PoseTransformMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.SurfaceEffectsMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.SurfaceTrackMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.VideoTrackMigrator;
import mchorse.bbs_mod.film.converter.domain.fs.FsMaterials;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;
import mchorse.bbs_mod.film.converter.domain.replays.PoseToLimbsMigrator;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** The tracks of the forms, of a replay or of an animation state. What 3.0 cannot play is reported instead of disappearing. */
public final class Cml2TrackMigrator
{
    private static final String MATERIAL = "texture.materials.";
    private static final String RENDER = "render";
    private static final String VISIBLE = "visible";

    /** Where the tracks are, what they animate and where what they turn into goes. */
    private record Tracks(MapType properties, MapType form, String place, FsModifiers modifiers, MapType keyed)
    {}

    /**
     * Converts every track of a replay or of an animation state and gives them back to it.
     *
     * @param form  the form the tracks belong to, as CML 2 saved it
     * @param place where that form is in the replay, by the positions of the body parts
     */
    public static void holder(MapType holder, MapType source, MapType form, String place, FsModifiers modifiers, MigrationContext context)
    {
        MapType properties = PoseToLimbsMigrator.migrateFormProperties(source, context);

        LightingMigrator.tracks(properties, context);
        SurfaceTrackMigrator.migrate(properties, form, context);
        VideoTrackMigrator.migrate(properties, form, context);
        BlockRepeatMigrator.tracks(properties, context);
        AnchorMigrator.tracks(properties, context);

        for (String key : properties.keys())
        {
            if (properties.get(key) instanceof MapType channel)
            {
                PoseTransformMigrator.track(channel, context);
            }
        }

        MapType keyed = migrate(properties, form, place, modifiers, context);

        holder.put("properties", properties);

        if (!keyed.isEmpty())
        {
            holder.put("modifier_keyframes", keyed);
        }
    }

    /**
     * Converts the tracks only CML 2 has, in place.
     *
     * @param form      the form the tracks belong to, null when it is not known
     * @param modifiers null when there is no form to give them to
     * @return the tracks of the modifiers
     */
    public static MapType migrate(MapType properties, MapType form, String place, FsModifiers modifiers, MigrationContext context)
    {
        Tracks tracks = new Tracks(properties, form, place, modifiers, new MapType());
        String path = context.getPath();
        Set<String> prefixes = new TreeSet<>();

        for (String key : properties.keys())
        {
            prefixes.add(prefix(key));
        }

        for (String prefix : prefixes)
        {
            context.path(path + ".properties" + (prefix.isEmpty() ? "" : "." + prefix.substring(0, prefix.length() - 1)));
            visibility(tracks, prefix);
            Cml2Shake.tracks(properties, prefix, place(place, prefix), modifiers, tracks.keyed(), context);
        }

        for (String key : List.copyOf(properties.keys()))
        {
            context.path(path + ".properties." + key);

            if (properties.get(key) instanceof MapType channel)
            {
                track(tracks, key, channel, context);
            }
        }

        context.path(path);

        return tracks.keyed();
    }

    private static void track(Tracks tracks, String key, MapType channel, MigrationContext context)
    {
        MapType properties = tracks.properties();
        String prefix = prefix(key);
        String field = key.substring(prefix.length());
        MapType owner = tracks.form() == null ? new MapType() : FormMigrator.owner(tracks.form(), prefix);
        String type = Cml2FieldRules.type(owner);
        List<Cml2FieldRules.Rule> rules = Cml2FieldRules.of(type).get(field);
        String place = place(tracks.place(), prefix);

        Cml2Colors.track(key, place, channel, tracks.modifiers(), tracks.keyed(), context);

        if (rules != null)
        {
            properties.remove(key);

            for (Cml2FieldRules.Rule rule : rules)
            {
                put(properties, prefix + rule.target(), converted(channel, rule, context), context);
            }
        }
        else if (Cml2Illusion.isField(field))
        {
            properties.remove(key);
            Cml2Illusion.track(field, channel, owner, place, tracks.modifiers(), tracks.keyed(), context);
        }
        else if (field.startsWith(MATERIAL))
        {
            properties.remove(key);
            put(properties, prefix + FsMaterials.texture(field.substring(MATERIAL.length())), channel, context);
        }
        else if (type.equals("structure") && field.equals("transform"))
        {
            scale(channel, Cml2FormMigrator.scale(owner));
        }
        else if (type.equals("vanilla_particles") && field.equals(Cml2Colors.FIELD) && tracks.modifiers() != null)
        {
            colored(properties, prefix + "colored", channel);
        }
        else if (type.equals("item") && field.equals("using_item"))
        {
            properties.remove(key);
            put(properties, prefix + "using", switched(channel), context);
        }
        else if (type.equals("item") && field.equals("item_use_time"))
        {
            properties.remove(key);
            put(properties, prefix + "use_progress", KeyframeChannelMigrator.channel(channel, "float", 1D / Cml2ItemUse.ticks(owner, context)), context);
        }
        else if (isLost(type, field) || !KeyframeFactories.FACTORIES.containsKey(channel.getString("type")))
        {
            properties.remove(key);

            /* The surface tracks have their own report */
            if (!SurfaceEffectsMigrator.FIELDS.contains(field) && !channel.getList("keyframes").isEmpty())
            {
                context.issue("unsupported_type", "track." + key);
            }
        }
    }

    private static boolean isLost(String type, String field)
    {
        return Cml2FieldRules.unsupported(type).containsKey(field) || Cml2FieldRules.unused(type).contains(field)
            || type.equals("structure") && field.startsWith("scale_") || field.equals("opacity");
    }

    private static MapType converted(MapType channel, Cml2FieldRules.Rule rule, MigrationContext context)
    {
        MapType result = channel.copy().asMap();

        result.putString("type", rule.type());

        for (BaseType data : result.getList("keyframes"))
        {
            if (data instanceof MapType key)
            {
                key.put("value", rule.value().apply(key.get("value"), context));
            }
        }

        return result;
    }

    private static void put(MapType properties, String key, MapType channel, MigrationContext context)
    {
        if (properties.has(key))
        {
            context.issue("channel_collision", key);
        }
        else
        {
            properties.put(key, channel);
        }
    }

    private static void scale(MapType channel, float[] scale)
    {
        for (BaseType data : channel.getList("keyframes"))
        {
            if (scale != null && data instanceof MapType key)
            {
                MapType transform = key.getMap("value");

                Cml2FormMigrator.scale(transform, scale);
                key.put("value", transform);
            }
        }
    }

    /** The color of the particles only counts in 3.0 while it is on, and in CML 2 while it was not white. */
    private static void colored(MapType properties, String key, MapType color)
    {
        boolean white = true;

        for (BaseType data : color.getList("keyframes"))
        {
            white &= !(data instanceof MapType frame) || Cml2Colors.isWhite(frame.get("value"));
        }

        if (!white)
        {
            MapType channel = FsChannels.create("boolean");

            FsChannels.hold(channel, 0F, new ByteType(true));
            properties.put(key, channel);
        }
    }

    /** A number that was on above 0 as a channel that is on or off. */
    static MapType switched(MapType channel)
    {
        KeyframeChannel<Double> numbers = FsChannels.numbers(KeyframeChannelMigrator.channel(channel, "double", 1D));
        MapType result = FsChannels.create("boolean");
        int last = (int) Math.ceil(FsChannels.lastTick(channel));

        for (float tick : FsChannels.ticks(0, last, List.of(numbers)))
        {
            FsChannels.hold(result, tick, new ByteType(numbers.interpolate(tick, 0D) > 0D));
        }

        return result;
    }

    /** A form showed only while its two switches were on. */
    private static void visibility(Tracks tracks, String prefix)
    {
        MapType properties = tracks.properties();
        MapType owner = tracks.form() == null ? new MapType() : FormMigrator.owner(tracks.form(), prefix);
        MapType render = properties.getMap(prefix + RENDER);
        MapType visible = properties.getMap(prefix + VISIBLE);
        boolean rendered = owner.getBool(RENDER, true);

        properties.remove(prefix + RENDER);

        if (render.getList("keyframes").isEmpty() && rendered || render.getList("keyframes").isEmpty() && visible.getList("keyframes").isEmpty())
        {
            return;
        }

        KeyframeChannel<Boolean> first = FsChannels.read(render, KeyframeFactories.BOOLEAN);
        KeyframeChannel<Boolean> second = FsChannels.read(visible, KeyframeFactories.BOOLEAN);
        MapType result = FsChannels.create("boolean");
        Set<Float> ticks = new TreeSet<>();

        ticks.add(0F);
        first.getKeyframes().forEach((key) -> ticks.add(key.getTick()));
        second.getKeyframes().forEach((key) -> ticks.add(key.getTick()));

        for (float tick : ticks)
        {
            boolean shown = first.interpolate(tick, rendered) && second.interpolate(tick, owner.getBool(VISIBLE, true));

            FsChannels.hold(result, tick, new ByteType(shown));
        }

        properties.put(prefix + VISIBLE, result);
    }

    private static String place(String place, String prefix)
    {
        return FsModifiers.join(place, prefix.isEmpty() ? "" : prefix.substring(0, prefix.length() - 1));
    }

    /** The body part a track belongs to, by the positions in front of its name, with the slash at the end. */
    private static String prefix(String key)
    {
        int end = 0;
        int slash = key.indexOf('/');

        while (slash > end && key.substring(end, slash).chars().allMatch(Character::isDigit))
        {
            end = slash + 1;
            slash = key.indexOf('/', end);
        }

        return key.substring(0, end);
    }

    private Cml2TrackMigrator()
    {}
}
