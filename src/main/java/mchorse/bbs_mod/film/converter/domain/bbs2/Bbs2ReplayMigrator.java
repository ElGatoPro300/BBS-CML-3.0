package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.film.converter.domain.tracks.FsPlayerStateMigrator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One replay of a BBS 2 film: its own fields, its properties, its form with its tracks and layers, and its action clips. */
public final class Bbs2ReplayMigrator
{
    private static final String ANCHOR = "anchor";
    private static final String[] AXES = {"x", "y", "z"};

    private static final Set<String> ACTIONS = Set.of(
        "chat", "command", "place_block", "interact_block", "break_block", "use_item", "use_block_item", "drop_item", "attack",
        "damage", "swipe"
    );
    /** The riding of something alive and the turn of the vehicle, which 3.0 does not keep. */
    private static final Set<String> UNSUPPORTED_PROPS = Set.of("living_vehicle", "vehicle_body_yaw");
    private static final Set<String> ANGLE_PROPS = Set.of("pitch", "headYaw", "bodyYaw");
    private static final String SLOT = "selected_slot";
    private static final String ITEMS = "item_";

    /** How many ticks of elytra BBS 2 gives a replay that glides and says nothing about them. */
    private static final double GLIDING_ROLL = 100D;

    private final MapType replay;
    /** The form before the conversion. */
    private final MapType form;
    private final List<MapType> sections;
    private final MigrationContext context;
    private final String path;

    /**
     * @param replay   the replay to change
     * @param original the same replay before the conversion
     * @param camera   the camera clips of BBS 2
     */
    public static void migrate(MapType replay, MapType original, ListType camera, MigrationContext context)
    {
        new Bbs2ReplayMigrator(replay, original, context).migrate(camera);
    }

    private Bbs2ReplayMigrator(MapType replay, MapType original, MigrationContext context)
    {
        this.replay = replay;
        this.form = original.getMap("form");
        this.sections = Bbs2Sections.read(original.get("sections"));
        this.context = context;
        this.path = context.getPath();
    }

    private void migrate(ListType camera)
    {
        MapType keyframes = new MapType();
        MapType properties = new MapType();

        if (this.replay.has("uuid"))
        {
            this.replay.put("uid", this.replay.get("uuid"));
            this.replay.remove("uuid");
        }

        this.replay.remove("sections");
        FsFields.drop(this.replay, "render_late", false, this.context);

        this.nameTag();
        this.shadow(keyframes);
        this.props(keyframes);
        this.context.path(this.path);
        this.tracks(properties);
        this.context.path(this.path);
        Bbs2Visibility.apply(this.replay, properties, this.form, camera, this.context);

        this.replay.put("keyframes", keyframes);
        this.replay.put("properties", properties);

        if (this.replay.get("form") instanceof MapType converted)
        {
            this.context.path(this.path + ".form");
            Bbs2FormMigrator.migrate(converted, this.form, this.context);
        }

        this.actions();
        this.context.path(this.path);
        this.context.addReplay();
    }

    /** The tag cannot change in 3.0, so it stays as it starts. */
    private void nameTag()
    {
        BaseType data = this.replay.get("name_tag");

        if (Bbs2Values.isAnimated(data))
        {
            BaseType first = Bbs2Values.first(data);

            if (Bbs2Values.hasTrack(data))
            {
                this.context.issue("archived_field", "name_tag.animation");
            }

            this.replay.putString("name_tag", first != null && first.isString() ? first.asString() : "");
        }
    }

    private void shadow(MapType keyframes)
    {
        MapType size = this.channel(this.replay.get("shadow_size"), "float", "shadow_size");
        MapType visible = this.channel(this.replay.get("shadow"), "boolean", "shadow");
        MapType offset = this.replay.getMap("shadow_offset");

        if (size != null)
        {
            keyframes.put("shadow_size", size);
            keyframes.put("shadow_size_z", size.copy());
        }

        if (visible != null)
        {
            for (BaseType entry : visible.getList("keyframes"))
            {
                if (entry instanceof MapType key)
                {
                    key.put("value", new FloatType(key.getBool("value") ? 1F : 0F));
                }
            }

            visible.putString("type", "float");
            keyframes.put("shadow_opacity", visible);
            this.replay.putBool("shadow", true);
        }

        this.still("shadow_size");
        this.still("shadow");

        /* The offset only counted while the shadow followed the form */
        if (this.replay.getBool("shadow_follow"))
        {
            for (String axis : AXES)
            {
                MapType channel = this.channel(offset.get(axis), "float", axis);

                this.replay.putFloat("shadow_offset_" + axis, (float) Bbs2Values.number(Bbs2Values.first(offset.get(axis)), 0D));

                if (channel != null)
                {
                    keyframes.put("shadow_offset_" + axis, channel);
                }
            }
        }

        this.replay.remove("shadow_offset");
        FsFields.drop(this.replay, "shadow_follow", false, this.context);
    }

    /** The channel of an animated field with its repeats, or {@code null}. */
    private MapType channel(BaseType data, String type, String id)
    {
        if (!Bbs2Values.hasTrack(data))
        {
            return null;
        }

        MapType channel = Bbs2Values.toChannel(data, type, this.context);

        Bbs2Sections.expand(channel, this.sections, id, this.context);

        return channel;
    }

    private void still(String field)
    {
        BaseType data = this.replay.get(field);

        if (Bbs2Values.isAnimated(data))
        {
            BaseType first = Bbs2Values.first(data);

            this.replay.remove(field);

            if (first != null)
            {
                this.replay.put(field, first.copy());
            }
        }
    }

    private void props(MapType keyframes)
    {
        MapType props = this.replay.getMap("props");
        BaseType roll = props.get("roll");

        this.replay.remove("props");

        for (Map.Entry<String, BaseType> entry : props)
        {
            String id = entry.getKey();

            this.context.path(this.path + ".props." + id);

            if (UNSUPPORTED_PROPS.contains(id))
            {
                if (Bbs2Values.hasTrack(entry.getValue()) || Bbs2Values.number(entry.getValue(), 0D) != 0D)
                {
                    this.context.issue("archived_field", id);
                }

                continue;
            }

            String type = id.startsWith(ITEMS) ? "item_stack" : id.equals(SLOT) ? "integer" : "double";
            MapType channel = Bbs2Values.toChannel(entry.getValue(), type, this.context);

            if (channel == null)
            {
                continue;
            }

            Bbs2Sections.expand(channel, this.sections, id, this.context);

            if (ANGLE_PROPS.contains(id))
            {
                Bbs2Values.reportRotationJumps(channel, id, false, this.context);
            }

            keyframes.put(id.equals("fall_flying") ? "gliding" : id, channel);
        }

        if (keyframes.has("headYaw"))
        {
            keyframes.put("yaw", keyframes.get("headYaw").copy());
        }

        if (keyframes.has("gliding") && !Bbs2Values.hasTrack(roll) && Bbs2Values.number(roll, 0D) <= 0D)
        {
            MapType ticks = FsChannels.create("double");

            for (BaseType entry : keyframes.getMap("gliding").getList("keyframes"))
            {
                if (entry instanceof MapType key)
                {
                    FsChannels.hold(ticks, key.getFloat("tick"), new DoubleType(key.getDouble("value") > 0D ? GLIDING_ROLL : 0D));
                }
            }

            keyframes.put("roll", ticks);
        }

        this.context.path(this.path + ".keyframes");
        FsPlayerStateMigrator.migrate(keyframes, this.shortSwipes(), this.context);
    }

    /** The action clips with the names the reader of the swings knows. */
    private ListType shortSwipes()
    {
        ListType swipes = new ListType();

        for (BaseType entry : this.replay.getList("actions"))
        {
            if (entry instanceof MapType clip && Bbs2Clips.type(clip).equals("swipe"))
            {
                MapType copy = clip.copy().asMap();

                copy.putString("type", "bbs:swipe");
                swipes.add(copy);
            }
        }

        return swipes;
    }

    /** The tracks of the form, with its layers over them, and the anchor of the replay. */
    private void tracks(MapType properties)
    {
        MapType animation = this.replay.getMap("animation");
        List<MapType> repeats = new ArrayList<>(Bbs2Sections.read(animation.get(Bbs2TrackPaths.SECTIONS)));
        BaseType anchor = this.replay.get(ANCHOR);

        repeats.addAll(this.sections);

        /* An anchor of the replay wins over the one its form had in older films */
        if (anchor != null)
        {
            animation = animation.copy().asMap();
            animation.remove(ANCHOR);
        }

        this.context.path(this.path + ".animation");

        Map<String, MapType> tracks = Bbs2TrackPaths.read(animation, repeats, this.context);

        this.context.path(this.path + ".layers");

        Map<String, MapType> overlays = Bbs2Layers.apply(this.replay.getList("layers"), tracks, this.form, this.context);

        this.context.path(this.path + ".animation");
        Bbs2TrackPaths.write(tracks, this.form, properties, this.context);
        Bbs2TrackPaths.writeOverlays(overlays, properties);

        this.context.path(this.path + "." + ANCHOR);

        if (anchor != null)
        {
            MapType channel = this.channel(anchor, ANCHOR, ANCHOR);

            if (channel != null)
            {
                properties.put(ANCHOR, channel);
            }

            if (Bbs2Values.first(anchor) instanceof MapType value && this.replay.get("form") instanceof MapType converted)
            {
                converted.put(ANCHOR, value.copy());
            }
        }

        this.context.path(this.path);
        AnchorMigrator.tracks(properties, this.context);
        this.replay.remove(ANCHOR);
        this.replay.remove("animation");
        this.replay.remove("layers");
    }

    private void actions()
    {
        ListType actions = this.replay.getList("actions");
        ListType result = new ListType();

        for (int i = 0; i < actions.size(); i++)
        {
            this.context.path(this.path + ".actions[" + i + "]");

            if (!(actions.get(i) instanceof MapType action))
            {
                this.context.issue("invalid_entry", "clip");
            }
            else if (!ACTIONS.contains(Bbs2Clips.type(action)))
            {
                this.context.issue("unsupported_type", action.getString("type"));
            }
            else
            {
                Bbs2Clips.normalize(action, this.context);
                Bbs2Values.flatten(action, this.context);
                result.add(action);
                this.context.addActionClip();
            }
        }

        this.replay.put("actions", result);
    }
}
