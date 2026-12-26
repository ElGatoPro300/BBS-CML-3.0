package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.fs.FsOverlayClipMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsPlacement;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * The clips drawn over the picture: subtitles, images and videos. They are the ones of BBS FS with every field open to keyframes and
 * a rotation, so a subtitle goes through the same calculations, tick by tick when it changes.
 */
public final class Bbs2OverlayClipMigrator
{
    private static final int WHITE = 0xffffffff;
    private static final double SUBTITLE_SCALE = 20D;

    /** Size of the frame of 3.0. */
    private static final double FRAME_WIDTH = 960D;
    private static final double FRAME_HEIGHT = 540D;
    /** What an image that cannot be read is taken for. */
    private static final int[] FULL_HD = {1920, 1080};

    private static final List<String> LAYOUT = Arrays.asList("x", "y", "anchorX", "anchorY", "windowX", "windowY", "rotation");
    private static final List<String> FLAGS = Arrays.asList("text_shadow", "opaque", "image_right");
    private static final List<String> COLORS = Arrays.asList("color", "background");
    private static final List<String> TEXTS = Arrays.asList("text", "font");

    private final ImageSizes sizes;
    private final FsOverlayClipMigrator subtitles;

    /** Every field there can be, with a single scale when both go together. */
    private static MapType placement(MapType source, double scale)
    {
        MapType placement = source.copy().asMap();
        double old = placement.getDouble("scale", scale);

        placement.remove("scale");
        placement.putDouble("scaleX", placement.getDouble("scaleX", old));
        placement.putDouble("scaleY", placement.getDouble("scaleY", old));

        if (placement.getBool("uniformScale"))
        {
            placement.putDouble("scaleY", placement.getDouble("scaleX"));
        }

        return placement;
    }

    private static String type(String id)
    {
        return FLAGS.contains(id) ? "boolean" : COLORS.contains(id) ? "color" : TEXTS.contains(id) ? "string" : "double";
    }

    private static void sample(MapType tracks, String id, String type, float tick, BaseType value)
    {
        if (value == null)
        {
            return;
        }

        if (!tracks.has(id))
        {
            tracks.put(id, FsChannels.create(type));
        }

        if (type.equals("boolean") || type.equals("string"))
        {
            FsChannels.hold(tracks.getMap(id), tick, value);
        }
        else
        {
            FsChannels.sample(tracks.getMap(id), tick, type.equals("color") ? value : new DoubleType(value.asNumeric().doubleValue()));
        }
    }

    private static BaseType color(BaseType data)
    {
        BaseType first = Bbs2Values.first(data);

        return first == null ? new IntType(WHITE) : first.copy();
    }

    public Bbs2OverlayClipMigrator(ImageSizes sizes)
    {
        this.sizes = sizes == null ? ImageSizes.UNKNOWN : sizes;
        this.subtitles = new FsOverlayClipMigrator(this.sizes);
    }

    public MapType migrate(MapType clip, MigrationContext context)
    {
        return switch (Bbs2Clips.type(clip))
        {
            case "subtitle" -> this.subtitle(clip, context);
            case "image" -> this.image(clip, false, context);
            case "video" -> this.image(clip, true, context);
            default -> clip;
        };
    }

    private MapType subtitle(MapType clip, MigrationContext context)
    {
        MapType envelope = clip.getMap("envelope");

        clip.remove("envelope");

        Bbs2Timeline timeline = new Bbs2Timeline(clip, context);
        MapType result = this.subtitleAt(timeline.still(), context);

        if (Bbs2Values.hasTrack(clip.get("image")))
        {
            context.issue("archived_field", "image.animation");
        }

        if (timeline.isAnimated())
        {
            this.animate(result, timeline, Bbs2Clips.duration(clip), context);
        }

        if (!envelope.isEmpty())
        {
            result.put("envelope", envelope);
        }

        return result;
    }

    /** The subtitle of 3.0 for some plain values. */
    private MapType subtitleAt(MapType clip, MigrationContext context)
    {
        MapType placement = placement(clip.getMap("placement"), SUBTITLE_SCALE);

        clip.put("placement", placement);

        MapType result = this.subtitles.migrate(clip, context);

        result.getMap("layout").getMap("uniform").putDouble("rotation", placement.getDouble("rotation"));

        return result;
    }

    /** Writes what changes in a subtitle tick by tick. */
    private void animate(MapType result, Bbs2Timeline timeline, int duration, MigrationContext context)
    {
        MapType layout = new MapType();
        MapType content = new MapType();

        for (float tick : timeline.ticks(duration))
        {
            /* It is the same clip over and over, whose reports are already there */
            MapType step = this.subtitleAt(timeline.at(tick), new MigrationContext());
            MapType uniform = step.getMap("layout").getMap("uniform");

            for (String id : LAYOUT)
            {
                sample(layout, id, "double", tick, uniform.get(id));
            }

            for (Map.Entry<String, BaseType> entry : step.getMap("content"))
            {
                sample(content, entry.getKey(), type(entry.getKey()), tick, entry.getValue().asMap().get("value"));
            }
        }

        boolean moves = false;
        boolean changes = false;

        for (Map.Entry<String, BaseType> entry : layout)
        {
            if (this.isUsed(entry.getValue().asMap(), context))
            {
                result.getMap("layout").put(entry.getKey(), entry.getValue());
                moves = true;
            }
        }

        for (Map.Entry<String, BaseType> entry : content)
        {
            if (this.isUsed(entry.getValue().asMap(), context))
            {
                result.getMap("content").getMap(entry.getKey()).put(entry.getKey(), entry.getValue());
                changes = true;
            }
        }

        result.getMap("layout").putBool("use_keyframes", moves);
        result.putBool("animate_content", changes);
    }

    /** Whether a track sampled tick by tick has more than one value. */
    private boolean isUsed(MapType track, MigrationContext context)
    {
        BaseType first = track.getList("keyframes").getMap(0).get("value");

        for (BaseType key : track.getList("keyframes"))
        {
            if (!key.asMap().get("value").equals(first))
            {
                context.baked(track.getList("keyframes").size());

                return true;
            }
        }

        return false;
    }

    private MapType image(MapType clip, boolean video, MigrationContext context)
    {
        MapType placement = clip.getMap("placement");
        int duration = Bbs2Clips.duration(clip);
        boolean uniform = placement.has("uniformScale") ? Bbs2Values.number(Bbs2Values.first(placement.get("uniformScale")), 1D) != 0D
            : placement.get("scaleY") == null || placement.get("scaleY").equals(placement.get("scaleX"));
        MapType tracks = new MapType();
        MapType still = new MapType();

        if (Bbs2Values.number(Bbs2Values.first(clip.get("fullscreen")), 0D) != 0D)
        {
            still.putDouble("width", 100D);
            still.putDouble("height", 100D);
        }
        else
        {
            BaseType texture = Bbs2Values.first(clip.get("texture"));
            int[] size = !video && texture != null && texture.isString() ? this.sizes.get(texture.asString()) : null;

            if (size == null)
            {
                context.issue("approximation", video ? "video.size" : "image.size");
                size = FULL_HD;
            }

            BaseType old = placement.get("scale");
            BaseType scaleX = placement.has("scaleX") ? placement.get("scaleX") : old;
            BaseType scaleY = uniform ? scaleX : placement.has("scaleY") ? placement.get("scaleY") : old;

            this.number(tracks, "width", scaleX, 1D, size[0] * FsPlacement.RATIO / FRAME_WIDTH * 100D, duration, context);
            this.number(tracks, "height", scaleY, 1D, size[1] * FsPlacement.RATIO / FRAME_HEIGHT * 100D, duration, context);
            this.number(tracks, "x", placement.get("offsetX"), 0D, FsPlacement.RATIO, duration, context);
            this.number(tracks, "y", placement.get("offsetY"), 0D, FsPlacement.RATIO, duration, context);
            this.number(tracks, "rotation", placement.get("rotation"), 0D, 1D, duration, context);

            for (String id : LAYOUT.subList(2, 6))
            {
                this.number(tracks, id, placement.get(id), 0.5D, 1D, duration, context);
            }
        }

        this.track(tracks, "linear", clip.get("smooth"), "boolean", context);
        this.track(tracks, "color", clip.get("color"), "color", context);
        still.putBool("linear", Bbs2Values.number(Bbs2Values.first(clip.get("smooth")), 1D) != 0D);
        still.put("color", color(clip.get("color")));

        for (Map.Entry<String, BaseType> entry : tracks.copy().asMap())
        {
            MapType track = entry.getValue().asMap();

            if (track.getString("type").equals("double"))
            {
                double first = Bbs2Values.sample(track, 0F);

                still.putDouble(entry.getKey(), first);

                if (Bbs2Numbers.isConstant(track, first))
                {
                    tracks.remove(entry.getKey());
                }
            }
        }

        /* The link of a video cannot change in BBS 2 without the sound, which 3.0 keeps in the same field */
        if (!video)
        {
            this.track(tracks, "texture_track", clip.get("texture"), "link", context);
        }

        clip.remove("placement");
        clip.remove("fullscreen");
        clip.remove("smooth");
        clip.remove("color");

        if (tracks.has("texture_track"))
        {
            clip.put("texture", Bbs2Values.first(clip.get("texture")).copy());
        }

        Bbs2Values.flatten(clip, context);

        for (Map.Entry<String, BaseType> entry : tracks)
        {
            clip.put(entry.getKey(), entry.getValue());
        }

        clip.put("uniform", still);
        clip.putBool("uniform_seeded", true);
        clip.putBool("uniform_size", uniform);
        clip.putBool("use_keyframes", !tracks.isEmpty());

        return clip;
    }

    private void number(MapType tracks, String id, BaseType data, double fallback, double factor, int duration, MigrationContext context)
    {
        tracks.put(id, Bbs2Numbers.combine(new BaseType[] {data}, new double[] {fallback}, duration, (values) -> values[0] * factor, context));
    }

    private void track(MapType tracks, String id, BaseType data, String type, MigrationContext context)
    {
        if (Bbs2Values.hasTrack(data))
        {
            tracks.put(id, Bbs2Values.toChannel(data, type, context));
        }
    }
}
