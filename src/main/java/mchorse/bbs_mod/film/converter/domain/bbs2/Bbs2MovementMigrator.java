package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts a BBS 2 {@code bbs:movement} clip into 3.0 camera clips ({@code idle}, {@code dolly}, {@code keyframe}, or a
 * stack of {@code translate} + {@code angle} + negated additive {@code keyframe} when components are inactive).
 */
public final class Bbs2MovementMigrator
{
    private static final int ALL_ACTIVE = 0b1111111;
    private static final String[] COMPONENTS = {"x", "y", "z", "yaw", "pitch", "roll", "fov"};
    private static final double[] DEFAULTS = {0D, 0D, 0D, 0D, 0D, 0D, 70D};

    private Bbs2MovementMigrator()
    {}

    /** Converts {@code clip} into one or more 3.0 clips ordered bottom-to-top. */
    public static List<MapType> migrate(MapType clip, MigrationContext context)
    {
        int active = clip.getInt("active", ALL_ACTIVE);

        if ((active & ALL_ACTIVE) != ALL_ACTIVE)
        {
            return migrateAdditive(clip, active, context);
        }

        boolean hasDistance = hasNonZero(clip.get("distance"));
        boolean hasDolly = hasNonZero(clip.get("dolly"));
        boolean anyAnimated = isAnyAnimated(clip);

        if (!anyAnimated && !hasDistance && !hasDolly)
        {
            return List.of(toIdle(clip));
        }

        if (!anyAnimated && !hasDistance && hasDolly && !Bbs2Values.hasTrack(clip.get("dolly")))
        {
            return List.of(toDolly(clip));
        }

        MapType keyframe = toKeyframe(clip, hasDistance, context);

        if (hasDolly)
        {
            bakeDolly(clip, keyframe, context);
        }

        return List.of(keyframe);
    }

    private static MapType toIdle(MapType clip)
    {
        MapType out = baseClip(clip, "bbs:idle");

        out.put("position", staticPosition(clip));

        return out;
    }

    private static MapType toDolly(MapType clip)
    {
        MapType out = baseClip(clip, "bbs:dolly");
        float yaw = (float) staticDouble(clip.get("dolly_yaw"), staticDouble(clip.get("yaw"), 0D));
        float pitch = (float) staticDouble(clip.get("dolly_pitch"), staticDouble(clip.get("pitch"), 0D));

        out.put("position", staticPosition(clip));
        out.putFloat("distance", (float) staticDouble(clip.get("dolly"), 0D));
        out.putFloat("yaw", yaw);
        out.putFloat("pitch", pitch);

        if (clip.has("interp"))
        {
            out.put("interp", clip.get("interp").copy());
        }

        return out;
    }

    private static MapType toKeyframe(MapType clip, boolean hasDistance, MigrationContext context)
    {
        MapType out = baseClip(clip, "bbs:keyframe");

        for (int i = 0; i < COMPONENTS.length; i++)
        {
            String name = COMPONENTS[i];
            BaseType raw = clip.get(name);
            MapType channel = raw != null
                ? Bbs2Values.toChannel(raw, "double", context)
                : Bbs2Values.singleKeyframe("double", new DoubleType(DEFAULTS[i]));

            if (i >= 3 && i <= 5)
            {
                Bbs2Values.reportRotationJumps(channel, name, false, context);
            }

            out.put(name, channel);
        }

        if (hasDistance)
        {
            out.put("distance", Bbs2Values.toChannel(clip.get("distance"), "double", context));
        }

        return out;
    }

    /** Bakes {@code dolly} motion per tick into {@code keyframe}'s x/y/z channels when other components are also animated. */
    private static void bakeDolly(MapType clip, MapType keyframe, MigrationContext context)
    {
        int duration = Math.max(1, clip.getInt("duration", 1));
        KeyframeChannel<Double> xCh = FsChannels.numbers(keyframe.getMap("x"));
        KeyframeChannel<Double> yCh = FsChannels.numbers(keyframe.getMap("y"));
        KeyframeChannel<Double> zCh = FsChannels.numbers(keyframe.getMap("z"));
        KeyframeChannel<Double> yawCh = FsChannels.numbers(keyframe.getMap("yaw"));
        KeyframeChannel<Double> pitchCh = FsChannels.numbers(keyframe.getMap("pitch"));
        KeyframeChannel<Double> dollyCh = FsChannels.numbers(Bbs2Values.toChannel(clip.get("dolly"), "double", context));

        MapType outX = FsChannels.create("double");
        MapType outY = FsChannels.create("double");
        MapType outZ = FsChannels.create("double");

        context.baked(duration + 1);
        context.issue("approximation", "movement.dolly_baked");

        for (int tick = 0; tick <= duration; tick++)
        {
            float progress = (float) tick / duration;
            float dist = dollyCh.interpolate(tick, 0D).floatValue() * progress;
            float yaw = yawCh.interpolate(tick, 0D).floatValue();
            float pitch = pitchCh.interpolate(tick, 0D).floatValue();
            Vector3f look = Matrices.rotation(MathUtils.toRad(pitch), MathUtils.toRad(180F - yaw)).normalize().mul(dist);

            FsChannels.sample(outX, tick, new DoubleType(xCh.interpolate(tick, 0D) + look.x));
            FsChannels.sample(outY, tick, new DoubleType(yCh.interpolate(tick, 0D) + look.y));
            FsChannels.sample(outZ, tick, new DoubleType(zCh.interpolate(tick, 0D) + look.z));
        }

        keyframe.put("x", outX);
        keyframe.put("y", outY);
        keyframe.put("z", outZ);
    }

    /**
     * When components are inactive in BBS 2 they add onto the camera underneath. 3.0 splits this into:
     * {@code translate} (initial xyz) + {@code angle} (initial yaw/pitch/roll/fov) + additive {@code keyframe} (negated delta).
     */
    private static List<MapType> migrateAdditive(MapType clip, int active, MigrationContext context)
    {
        List<MapType> clips = new ArrayList<>();
        double[] initial = new double[COMPONENTS.length];
        MapType[] animated = new MapType[COMPONENTS.length];
        boolean hasTranslate = false;
        boolean hasAngle = false;
        boolean hasDelta = false;

        for (int i = 0; i < COMPONENTS.length; i++)
        {
            if ((active & (1 << i)) != 0)
            {
                continue;
            }

            BaseType raw = clip.get(COMPONENTS[i]);

            if (raw == null)
            {
                continue;
            }

            MapType channel = Bbs2Values.toChannel(raw, "double", context);
            double first = FsChannels.numbers(channel).interpolate(0F, 0D);

            initial[i] = first;

            if (i < 3)
            {
                hasTranslate |= first != 0D;
            }
            else
            {
                hasAngle |= first != 0D;
            }

            if (Bbs2Values.hasTrack(raw) && channel.getList("keyframes").size() > 1)
            {
                animated[i] = negateChannel(channel);
                hasDelta = true;
            }
        }

        if (hasTranslate)
        {
            MapType translate = baseClip(clip, "bbs:translate");
            MapType point = new MapType();

            point.putDouble("x", initial[0]);
            point.putDouble("y", initial[1]);
            point.putDouble("z", initial[2]);
            translate.put("translate", point);
            translate.putInt("active", 0);
            clips.add(translate);
        }

        if (hasAngle)
        {
            MapType angleClip = baseClip(clip, "bbs:angle");
            MapType angle = new MapType();

            angle.putFloat("yaw", (float) initial[3]);
            angle.putFloat("pitch", (float) initial[4]);
            angle.putFloat("roll", (float) initial[5]);
            angle.putFloat("fov", (float) initial[6]);
            angleClip.put("angle", angle);
            angleClip.putInt("active", 0);
            clips.add(angleClip);
        }

        if (hasDelta)
        {
            MapType additive = baseClip(clip, "bbs:keyframe");

            additive.putBool("additive", true);

            for (int i = 0; i < COMPONENTS.length; i++)
            {
                if (animated[i] != null)
                {
                    additive.put(COMPONENTS[i], animated[i]);
                }
            }

            clips.add(additive);
        }

        if (clips.isEmpty())
        {
            clips.add(toIdle(clip));
        }

        return clips;
    }

    /** Negates every keyframe value in {@code channel} so 3.0's additive keyframe ({@code v(0) - v(t)}) adds the delta. */
    public static MapType negateChannel(MapType channel)
    {
        MapType copy = channel.copy().asMap();

        for (BaseType entry : copy.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.get("value") != null && key.get("value").isNumeric())
            {
                key.putDouble("value", -key.getDouble("value"));
            }
        }

        return copy;
    }

    /** Copies common clip metadata (timing, layer, enabled, title, uid, envelope) into a new clip of {@code type}. */
    public static MapType baseClip(MapType source, String type)
    {
        MapType out = new MapType();

        out.putString("type", type);

        for (String field : new String[] {"tick", "duration", "layer", "enabled", "title", "uid", "envelope"})
        {
            if (source.has(field))
            {
                out.put(field, source.get(field).copy());
            }
        }

        return out;
    }

    private static MapType staticPosition(MapType clip)
    {
        MapType pos = new MapType();
        MapType point = new MapType();
        MapType angle = new MapType();

        point.putDouble("x", staticDouble(clip.get("x"), 0D));
        point.putDouble("y", staticDouble(clip.get("y"), 0D));
        point.putDouble("z", staticDouble(clip.get("z"), 0D));
        angle.putFloat("yaw", (float) staticDouble(clip.get("yaw"), 0D));
        angle.putFloat("pitch", (float) staticDouble(clip.get("pitch"), 0D));
        angle.putFloat("roll", (float) staticDouble(clip.get("roll"), 0D));
        angle.putFloat("fov", (float) staticDouble(clip.get("fov"), 70D));
        pos.put("point", point);
        pos.put("angle", angle);

        return pos;
    }

    private static boolean isAnyAnimated(MapType clip)
    {
        for (String name : COMPONENTS)
        {
            if (Bbs2Values.hasTrack(clip.get(name)))
            {
                return true;
            }
        }

        return Bbs2Values.hasTrack(clip.get("distance"));
    }

    private static boolean hasNonZero(BaseType raw)
    {
        if (raw == null)
        {
            return false;
        }

        return Bbs2Values.hasTrack(raw) || staticDouble(raw, 0D) != 0D;
    }

    private static double staticDouble(BaseType raw, double fallback)
    {
        BaseType val = Bbs2Values.value(raw);

        return val != null && val.isNumeric() ? val.asNumeric().doubleValue() : fallback;
    }
}
