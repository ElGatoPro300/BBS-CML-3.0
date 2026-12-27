package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The clips of the camera. One that becomes several takes layers of its own, so the ones above keep going over it. */
public final class Bbs2CameraMigrator
{
    /** The clips that leave the camera where it is. */
    private static final Set<String> STILL = Set.of("audio", "subtitle", "image", "video", "curve", "filter");
    private static final String[] POINT = {"x", "y", "z"};
    private static final String CURVE_COLOR = "chroma_sky_color";

    private static final int ALL = 0b1111111;
    private static final int FOV = 0b1000000;
    private static final double DEFAULT_FOV = 70D;
    private static final int SHAKEN_ANGLE = 0b0011000;

    private final ListType clips;
    private final Bbs2OverlayClipMigrator overlays;
    private final MigrationContext context;

    public static ListType migrate(ListType clips, ImageSizes sizes, MigrationContext context)
    {
        return new Bbs2CameraMigrator(clips, sizes, context).migrate();
    }

    private static double tangent(double fov)
    {
        return Math.tan(Math.toRadians(Math.max(fov, 0.01D) / 2D));
    }

    private static double[] shake(int active, float tick, double shake, double amount)
    {
        double x = tick / (shake == 0D ? 1D : shake);
        double sin = Math.sin(x);
        double cos = Math.cos(x);

        if (active == SHAKEN_ANGLE)
        {
            return new double[] {0D, 0D, 0D, sin * sin * cos * Math.cos(x / 2D) * amount, cos * sin * sin * amount, 0D, 0D};
        }

        return new double[] {sin * amount, -sin * amount, cos * amount, sin * amount, cos * amount, sin * amount, cos * amount};
    }

    private Bbs2CameraMigrator(ListType clips, ImageSizes sizes, MigrationContext context)
    {
        this.clips = clips;
        this.overlays = new Bbs2OverlayClipMigrator(sizes);
        this.context = context;
    }

    private ListType migrate()
    {
        TreeMap<Integer, List<List<MapType>>> layers = new TreeMap<>();
        ListType result = new ListType();
        int shift = 0;

        for (int i = 0; i < this.clips.size(); i++)
        {
            this.context.path("$.camera[" + i + "]");

            if (!(this.clips.get(i) instanceof MapType source))
            {
                this.context.issue("invalid_entry", "clip");

                continue;
            }

            MapType clip = source.copy().asMap();

            Bbs2Clips.normalize(clip, this.context);
            layers.computeIfAbsent(source.getInt("layer"), (layer) -> new ArrayList<>()).add(this.migrate(clip));
        }

        for (Map.Entry<Integer, List<List<MapType>>> layer : layers.entrySet())
        {
            int extra = 0;

            for (List<MapType> group : layer.getValue())
            {
                for (int i = 0; i < group.size(); i++)
                {
                    MapType clip = group.get(i);

                    clip.putInt("layer", layer.getKey() + shift + i);

                    /* Only one of them keeps the identity */
                    if (i < group.size() - 1)
                    {
                        clip.remove("uid");
                    }

                    result.add(clip);
                    this.context.addCameraClip();
                }

                extra = Math.max(extra, group.size() - 1);
            }

            shift += extra;
        }

        return result;
    }

    private List<MapType> migrate(MapType clip)
    {
        String type = Bbs2Clips.type(clip);

        return switch (type)
        {
            case "movement" -> Bbs2MovementMigrator.migrate(clip, this.below(clip), this.context);
            case "orbit" -> this.orbit(clip);
            case "look" -> List.of(this.look(clip));
            case "forward" -> List.of(this.forward(clip));
            case "tracker" -> List.of(this.tracker(clip));
            case "dolly_zoom" -> this.dollyZoom(clip);
            case "shake" -> this.shake(clip);
            case "remapper" -> List.of(this.remapper(clip));
            case "curve" -> List.of(this.curve(clip));
            case "path" -> List.of(this.path(clip));
            case "audio", "drag", "math" -> List.of(this.flatten(clip));
            case "subtitle", "image", "video" -> List.of(this.overlays.migrate(clip, this.context));
            case "filter" -> List.of(Bbs2FilterMigrator.migrate(clip, this.context));
            default ->
            {
                this.context.issue("unsupported_type", type);

                yield List.of();
            }
        };
    }

    /** For how many ticks from its start there are other clips under this one, or less than 0 when there are none at any moment. */
    private int below(MapType clip)
    {
        int start = clip.getInt("tick");
        int end = start + Bbs2Clips.duration(clip);
        int covered = start;
        boolean any = false;
        boolean more = true;

        while (more && covered < end)
        {
            more = false;

            for (BaseType entry : this.clips)
            {
                if (entry instanceof MapType other && this.isBelow(other, clip))
                {
                    int from = other.getInt("tick");
                    int to = from + Bbs2Clips.duration(other);

                    any = true;

                    if (from <= covered && to > covered)
                    {
                        covered = to;
                        more = true;
                    }
                }
            }
        }

        return any ? Math.min(covered, end) - start : -1;
    }

    /** The field of view the clips below give while a clip lasts, or {@code null} when that is not known. */
    private MapType fovBelow(MapType clip)
    {
        MapType top = null;
        int start = clip.getInt("tick");

        for (BaseType entry : this.clips)
        {
            if (entry instanceof MapType other && this.isBelow(other, clip) && !STILL.contains(Bbs2Clips.type(other))
                && other.getInt("tick") <= start && other.getInt("tick") + Bbs2Clips.duration(other) > start)
            {
                if (top != null)
                {
                    return null;
                }

                top = other;
            }
        }

        if (top == null || !Bbs2Clips.type(top).equals("movement") || Bbs2Clips.hasEnvelope(top) || (top.getInt("active", ALL) & FOV) == 0)
        {
            return null;
        }

        MapType fov = Bbs2Values.numbers(top.get("fov"), DEFAULT_FOV, new MigrationContext());

        for (BaseType key : fov.getList("keyframes"))
        {
            key.asMap().putFloat("tick", key.asMap().getFloat("tick") + top.getInt("tick") - start);
        }

        return fov;
    }

    private boolean isBelow(MapType other, MapType clip)
    {
        return other.getInt("layer") < clip.getInt("layer") && other.getBool("enabled", true) && Bbs2Clips.overlap(clip, other);
    }

    /** Whether a clip that moves the camera is seen under this one. */
    private boolean hasBelow(MapType clip)
    {
        for (BaseType entry : this.clips)
        {
            if (entry instanceof MapType other && this.isBelow(other, clip) && !STILL.contains(Bbs2Clips.type(other)))
            {
                return true;
            }
        }

        return false;
    }

    private MapType flatten(MapType clip)
    {
        Bbs2Values.flatten(clip, this.context);

        return clip;
    }

    private MapType point(MapType clip, String name)
    {
        MapType point = new MapType();

        for (String axis : POINT)
        {
            if (Bbs2Values.hasTrack(clip.get(axis)))
            {
                this.context.issue("archived_field", name + "." + axis + ".animation");
            }

            point.putDouble(axis, Bbs2Values.number(Bbs2Values.first(clip.get(axis)), 0D));
            clip.remove(axis);
        }

        return point;
    }

    /**
     * The orbit of BBS 2 does not look at the camera below. The one of 3.0 either adds how much that one turned or, in absolute mode,
     * takes its whole angle and its Z as the distance: a clip with keyframes under it says both.
     */
    private List<MapType> orbit(MapType clip)
    {
        MapType offset = this.point(clip, "orbit");
        boolean animated = Bbs2Values.hasTrack(clip.get("yaw")) || Bbs2Values.hasTrack(clip.get("pitch")) || Bbs2Values.hasTrack(clip.get("distance"));
        boolean below = this.hasBelow(clip);
        boolean envelope = Bbs2Clips.hasEnvelope(clip);

        clip.put("offset", offset);

        if (!animated && (!below || envelope))
        {
            if (below)
            {
                this.context.issue("approximation", "orbit.below");
            }

            return List.of(this.flatten(clip));
        }

        MapType driver = Bbs2Clips.create(clip, "bbs:keyframe");

        driver.remove("envelope");
        driver.put("yaw", Bbs2Values.numbers(clip.get("yaw"), 0D, this.context));
        driver.put("pitch", Bbs2Values.numbers(clip.get("pitch"), 0D, this.context));
        driver.put("z", Bbs2Values.numbers(clip.get("distance"), 0D, this.context));

        clip.remove("yaw");
        clip.remove("pitch");
        clip.remove("distance");
        clip.putBool("absolute", true);

        if (envelope)
        {
            this.context.issue("approximation", "orbit.envelope");
        }

        return List.of(driver, this.flatten(clip));
    }

    private MapType look(MapType clip)
    {
        clip.put("block", this.point(clip, "look"));
        clip.putBool("atBlock", true);

        return this.flatten(clip);
    }

    private MapType forward(MapType clip)
    {
        clip.putString("type", "bbs:look");
        clip.putBool("forward", true);

        return this.flatten(clip);
    }

    private MapType tracker(MapType clip)
    {
        String[] fields = {"x", "y", "z", "pitch", "yaw", "roll", "fov"};
        MapType offset = new MapType();
        MapType angle = new MapType();
        boolean animated = false;

        for (String field : fields)
        {
            BaseType data = clip.get(field);
            double fallback = field.equals("fov") ? 70D : 0D;
            double value = Bbs2Values.number(Bbs2Values.first(data), fallback);

            clip.remove(field);

            switch (field)
            {
                case "x", "y", "z" -> offset.putDouble(field, value);
                case "pitch" -> angle.putDouble("x", value);
                case "yaw" -> angle.putDouble("y", value);
                case "roll" -> angle.putDouble("z", value);
                default -> clip.putFloat(field, (float) value);
            }

            if (Bbs2Values.hasTrack(data))
            {
                clip.put(field.equals("fov") ? "kf_fov" : field, Bbs2Values.toChannel(data, "double", this.context));
                animated = true;
            }
        }

        clip.put("offset", offset);
        clip.put("angle", angle);
        clip.putBool("use_keyframes", animated);

        return this.flatten(clip);
    }

    /**
     * In BBS 2 the clip changes the field of view and moves the camera to make up for it. The one of 3.0 moves it for how much the
     * field of view below changed since its start, so a clip under it changes it.
     */
    private List<MapType> dollyZoom(MapType clip)
    {
        MapType fov = Bbs2Values.numbers(clip.get("fov"), 0D, this.context);

        clip.remove("fov");

        if (Bbs2Numbers.isConstant(fov, 0D))
        {
            return List.of(this.flatten(clip));
        }

        double focus = clip.getDouble("focus");
        double start = Bbs2Values.sample(fov, 0F);
        MapType below = this.fovBelow(clip);

        if (!Bbs2Clips.hasEnvelope(clip) && (start == 0D || below != null))
        {
            MapType[] channels = new MapType[Bbs2Additions.COMPONENTS.length];

            channels[channels.length - 1] = fov;

            List<MapType> clips = new ArrayList<>(Bbs2Additions.create(clip, channels));

            clips.add(this.flatten(clip));

            if (start != 0D)
            {
                /* The clip of 3.0 starts with the camera in its place: a shorter focus and a camera already moved are the same */
                double from = Bbs2Values.sample(below, 0F);
                double shorter = focus * tangent(from) / tangent(from + start);
                MapType moved = Bbs2Clips.create(clip, "bbs:keyframe");

                clip.putFloat("focus", (float) shorter);
                moved.put("distance", Bbs2Values.singleKeyframe("double", new DoubleType(focus - shorter)));
                clips.add(moved);
            }

            if (below == null || !Bbs2Numbers.isConstant(below, Bbs2Values.sample(below, 0F)) || this.below(clip) < Bbs2Clips.duration(clip))
            {
                this.context.issue("approximation", "dolly_zoom");
            }

            return clips;
        }

        MapType driver = Bbs2Clips.create(clip, "bbs:keyframe");

        driver.put("fov", Bbs2Numbers.fromNothing(Bbs2Numbers.scale(fov, -1D, 0D), Bbs2Clips.duration(clip)));
        driver.putBool("additive", true);
        clip.remove("envelope");
        this.context.issue("approximation", "dolly_zoom");

        return List.of(driver, this.flatten(clip));
    }

    /** The shake of 3.0 is always the same, so one that changes becomes the keyframes of what it adds to the camera. */
    private List<MapType> shake(MapType clip)
    {
        if (!Bbs2Values.hasTrack(clip.get("shake")) && !Bbs2Values.hasTrack(clip.get("shakeAmount")))
        {
            return List.of(this.flatten(clip));
        }

        int active = clip.getInt("active", SHAKEN_ANGLE);
        int start = clip.getInt("tick");
        int duration = Bbs2Clips.duration(clip);
        KeyframeChannel<Double> shakes = FsChannels.numbers(Bbs2Values.numbers(clip.get("shake"), 0D, this.context));
        KeyframeChannel<Double> amounts = FsChannels.numbers(Bbs2Values.numbers(clip.get("shakeAmount"), 0D, this.context));
        MapType[] channels = new MapType[Bbs2Additions.COMPONENTS.length];

        for (int i = 0; i < channels.length; i++)
        {
            channels[i] = (active & 1 << i) == 0 ? null : FsChannels.create("double");
        }

        for (float tick : FsChannels.ticks(0, duration, List.of(shakes, amounts)))
        {
            double[] offsets = shake(active, start + tick, shakes.interpolate(tick, 0D), amounts.interpolate(tick, 0D));

            for (int i = 0; i < channels.length; i++)
            {
                if (channels[i] != null)
                {
                    FsChannels.sample(channels[i], tick, new DoubleType(offsets[i]));
                }
            }
        }

        for (MapType channel : channels)
        {
            this.context.baked(channel == null ? 0 : channel.getList("keyframes").size());
        }

        this.context.issue("approximation", "shake.animation");

        return Bbs2Additions.create(clip, channels);
    }

    /** Every point is a wrapped value of its own, and without one the interpolation of 3.0 comes from the settings. */
    private MapType path(MapType clip)
    {
        ListType points = new ListType();

        for (BaseType point : clip.getList("points"))
        {
            BaseType value = Bbs2Values.first(point);

            if (Bbs2Values.hasTrack(point))
            {
                this.context.issue("archived_field", "points.animation");
            }

            if (value != null)
            {
                points.add(value.copy());
            }
        }

        clip.put("points", points);

        for (String key : new String[] {"interpPoint", "interpAngle"})
        {
            if (!clip.has(key))
            {
                clip.putString(key, "hermite");
            }
        }

        return this.flatten(clip);
    }

    private MapType remapper(MapType clip)
    {
        BaseType factor = clip.get("factor");

        clip.remove("factor");

        if (factor != null)
        {
            clip.put("channel", Bbs2Values.numbers(factor, 0D, this.context));
        }

        return this.flatten(clip);
    }

    private MapType curve(MapType clip)
    {
        MapType channels = new MapType();

        for (Map.Entry<String, BaseType> entry : clip.getMap("curves"))
        {
            MapType channel = Bbs2Values.toChannel(entry.getValue(), entry.getKey().equals(CURVE_COLOR) ? "color" : "double", this.context);

            if (channel != null)
            {
                channels.put(entry.getKey(), channel);
            }
        }

        clip.remove("curves");
        clip.put("channels", channels);

        return this.flatten(clip);
    }
}
