package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.film.converter.domain.tracks.FsPlayerStateMigrator;

import java.util.Map;
import java.util.Set;

/** Migrates one replay of a BBS 2 film: {@code props}, shadow, {@code name_tag}, {@code anchor}, {@code animation} and {@code form}. */
public final class Bbs2ReplayMigrator
{
    private static final Set<String> UNSUPPORTED_PROPS = Set.of("living_vehicle", "vehicle_body_yaw");
    private static final Set<String> ANGLE_PROPS = Set.of("yaw", "pitch", "headYaw", "bodyYaw");

    private Bbs2ReplayMigrator()
    {}

    public static void migrate(MapType replay, MapType original, MigrationContext context)
    {
        String path = context.getPath();
        MapType originalForm = original.getMap("form");
        MapType keyframes = replay.get("keyframes") instanceof MapType existing ? existing : new MapType();
        MapType properties = replay.get("properties") instanceof MapType existing ? existing : new MapType();

        FsFields.drop(replay, "render_late", false, context);
        FsFields.drop(replay, "shadow_follow", false, context);

        /* Report B4 features so nothing is dropped silently in B1. */
        reportDeferred(replay, "enabled_start", 0, context);
        reportDeferred(replay, "enabled_end", 0, context);
        reportDeferred(replay, "camera_clips", "", context);
        reportDeferred(replay, "layers", "", context);
        reportDeferred(replay, "sections", "", context);

        migrateNameTag(replay, context);
        migrateShadow(replay, keyframes, context);
        migrateProps(replay, keyframes, replay.getList("actions"), context);

        if (!keyframes.isEmpty() || replay.has("keyframes"))
        {
            replay.put("keyframes", keyframes);
        }

        migrateAnchor(replay, properties, context);

        if (replay.get("animation") instanceof MapType animation)
        {
            context.path(path + ".animation");
            Bbs2TrackPaths.migrate(animation, originalForm, properties, context);
            replay.remove("animation");
        }

        if (!properties.isEmpty() || replay.has("properties"))
        {
            replay.put("properties", properties);
        }

        if (replay.get("form") instanceof MapType form)
        {
            context.path(path + ".form");
            Bbs2FormMigrator.migrate(form, originalForm, context);
        }

        if (replay.get("actions") instanceof ListType actions)
        {
            replay.put("actions", migrateActions(actions, path, context));
        }

        context.path(path);
        context.addReplay();
    }

    private static void reportDeferred(MapType replay, String key, Object neutral, MigrationContext context)
    {
        if (!replay.has(key))
        {
            return;
        }

        if (!FsFields.isNeutral(replay.get(key), neutral))
        {
            context.issue("unsupported_type", key);
        }

        replay.remove(key);
    }

    private static void migrateNameTag(MapType replay, MigrationContext context)
    {
        BaseType raw = replay.get("name_tag");

        if (!Bbs2Values.isAnimated(raw))
        {
            return;
        }

        boolean hasTrack = Bbs2Values.hasTrack(raw);
        BaseType first = Bbs2Values.value(raw);

        if (hasTrack)
        {
            MapType track = Bbs2Values.track(raw);
            ListType keys = track.getList("keyframes");

            if ((first == null || (first.isString() && first.asString().isEmpty())) && !keys.isEmpty())
            {
                first = keys.getMap(0).get("value");
            }

            context.issue("approximation", "name_tag.animation");
        }

        replay.putString("name_tag", first != null && first.isString() ? first.asString() : "");
    }

    private static void migrateShadow(MapType replay, MapType keyframes, MigrationContext context)
    {
        if (replay.has("shadow_size"))
        {
            BaseType raw = replay.get("shadow_size");

            if (Bbs2Values.hasTrack(raw))
            {
                MapType channel = Bbs2Values.toChannel(raw, "float", context);

                keyframes.put("shadow_size", channel);
                replay.putFloat("shadow_size", readFloat(Bbs2Values.value(raw), 0.5F));
            }
            else if (Bbs2Values.isAnimated(raw))
            {
                replay.putFloat("shadow_size", readFloat(Bbs2Values.value(raw), 0.5F));
            }
        }

        if (replay.has("shadow_offset"))
        {
            migrateShadowOffset(replay, keyframes, context);
        }

        if (replay.has("shadow"))
        {
            BaseType raw = replay.get("shadow");

            if (Bbs2Values.hasTrack(raw))
            {
                MapType source = Bbs2Values.toChannel(raw, "boolean", context);
                MapType opacity = FsChannels.create("float");

                for (BaseType entry : source.getList("keyframes"))
                {
                    if (entry instanceof MapType key)
                    {
                        MapType copy = key.copy().asMap();
                        boolean on = key.get("value") != null && key.get("value").isNumeric()
                            && key.get("value").asNumeric().doubleValue() != 0D;

                        copy.put("value", new FloatType(on ? 1F : 0F));
                        opacity.getList("keyframes").add(copy);
                    }
                }

                keyframes.put("shadow_opacity", opacity);
                replay.putBool("shadow", true);
            }
            else if (Bbs2Values.isAnimated(raw))
            {
                BaseType val = Bbs2Values.value(raw);

                replay.putBool("shadow", val != null && val.isNumeric() && val.asNumeric().doubleValue() != 0D);
            }
        }
    }

    private static void migrateShadowOffset(MapType replay, MapType keyframes, MigrationContext context)
    {
        BaseType raw = replay.get("shadow_offset");

        replay.remove("shadow_offset");

        if (Bbs2Values.hasTrack(raw))
        {
            MapType track = Bbs2Values.toChannel(raw, "double", context);
            MapType x = FsChannels.create("float");
            MapType y = FsChannels.create("float");
            MapType z = FsChannels.create("float");

            for (BaseType entry : track.getList("keyframes"))
            {
                if (entry instanceof MapType key)
                {
                    float[] vec = readVec3(key.get("value"));

                    addAxisKey(x, key, vec[0]);
                    addAxisKey(y, key, vec[1]);
                    addAxisKey(z, key, vec[2]);
                }
            }

            keyframes.put("shadow_offset_x", x);
            keyframes.put("shadow_offset_y", y);
            keyframes.put("shadow_offset_z", z);
        }

        float[] staticOffset = readVec3(Bbs2Values.value(raw));

        replay.putFloat("shadow_offset_x", staticOffset[0]);
        replay.putFloat("shadow_offset_y", staticOffset[1]);
        replay.putFloat("shadow_offset_z", staticOffset[2]);
    }

    private static void migrateProps(MapType replay, MapType keyframes, ListType actions, MigrationContext context)
    {
        String path = context.getPath();

        if (replay.get("props") instanceof MapType props)
        {
            context.path(path + ".props");

            for (Map.Entry<String, BaseType> entry : props)
            {
                String name = entry.getKey();

                if (UNSUPPORTED_PROPS.contains(name))
                {
                    if (!FsFields.isNeutral(Bbs2Values.value(entry.getValue()), 0D) || Bbs2Values.hasTrack(entry.getValue()))
                    {
                        context.issue("archived_field", name);
                    }

                    continue;
                }

                String targetName = name.equals("fall_flying") ? "gliding" : name;
                MapType channel = Bbs2Values.toChannel(entry.getValue(), "double", context);

                if (channel != null)
                {
                    if (ANGLE_PROPS.contains(targetName))
                    {
                        Bbs2Values.reportRotationJumps(channel, targetName, false, context);
                    }

                    keyframes.put(targetName, channel);
                }
            }

            replay.remove("props");
        }
        else
        {
            for (Map.Entry<String, BaseType> entry : keyframes)
            {
                if (entry.getValue() instanceof MapType channel)
                {
                    Bbs2Values.normalizeChannel(channel, context);

                    if (ANGLE_PROPS.contains(entry.getKey()))
                    {
                        Bbs2Values.reportRotationJumps(channel, entry.getKey(), false, context);
                    }
                }
            }
        }

        if (!keyframes.has("yaw") && keyframes.has("headYaw"))
        {
            keyframes.put("yaw", keyframes.get("headYaw").copy());
        }

        context.path(path + ".keyframes");
        FsPlayerStateMigrator.migrate(keyframes, actions, context);
        context.path(path);
    }

    private static void migrateAnchor(MapType replay, MapType properties, MigrationContext context)
    {
        if (!replay.has("anchor"))
        {
            return;
        }

        String path = context.getPath();
        BaseType raw = replay.get("anchor");

        replay.remove("anchor");
        context.path(path + ".anchor");

        BaseType staticVal = Bbs2Values.value(raw);

        if (staticVal instanceof MapType anchor && replay.get("form") instanceof MapType form)
        {
            MapType copy = anchor.copy().asMap();

            AnchorMigrator.migrate(copy, context);
            form.put("anchor", copy);
        }

        if (Bbs2Values.hasTrack(raw))
        {
            MapType channel = Bbs2Values.track(raw).copy().asMap();
            ListType keys = channel.getList("keyframes");
            boolean legacy = false;

            if (!channel.has("type"))
            {
                channel.putString("type", "anchor");
            }

            for (int i = 0; i < keys.size(); i++)
            {
                if (keys.get(i) instanceof MapType key && key.get("value") instanceof MapType anchor)
                {
                    context.path(path + ".anchor.keyframes[" + i + "].value");
                    legacy |= anchor.has("transform");
                    AnchorMigrator.migrate(anchor, context);
                }
            }

            context.path(path + ".anchor");

            if (legacy && keys.size() > 1)
            {
                context.issue("approximation", "anchor.interpolation");
            }

            Bbs2Values.normalizeChannel(channel, context);
            properties.put("anchor", channel);
        }

        context.path(path);
    }

    private static ListType migrateActions(ListType actions, String path, MigrationContext context)
    {
        ListType result = new ListType();

        for (int i = 0; i < actions.size(); i++)
        {
            context.path(path + ".actions[" + i + "]");

            if (actions.get(i) instanceof MapType action)
            {
                result.add(action);
                context.addActionClip();
            }
            else
            {
                context.issue("invalid_entry", "clip");
            }
        }

        return result;
    }

    private static void addAxisKey(MapType channel, MapType sourceKey, float value)
    {
        MapType key = sourceKey.copy().asMap();

        key.put("value", new FloatType(value));
        channel.getList("keyframes").add(key);
    }

    private static float readFloat(BaseType value, float fallback)
    {
        return value != null && value.isNumeric() ? value.asNumeric().floatValue() : fallback;
    }

    private static float[] readVec3(BaseType value)
    {
        if (value instanceof MapType map)
        {
            return new float[] {map.getFloat("x"), map.getFloat("y"), map.getFloat("z")};
        }

        if (value instanceof ListType list && list.size() >= 3)
        {
            return new float[] {list.getFloat(0), list.getFloat(1), list.getFloat(2)};
        }

        return new float[] {0F, 0F, 0F};
    }
}
