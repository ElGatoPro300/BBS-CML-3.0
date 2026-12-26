package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.clips.SubtitleClipMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.FsPlacement;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;

/**
 * Migrates BBS 2 overlay clips ({@code subtitle}, {@code image}, {@code video}) to 3.0, reusing {@link FsPlacement} and
 * {@link ImageSizes} while preserving BBS 2 {@code $anim} tracks on placement, color and texture.
 */
public final class Bbs2OverlayClipMigrator
{
    private static final int WHITE = 0xffffffff;
    private static final double SUBTITLE_SCALE = 20D;
    private static final double FRAME_WIDTH = 960D;
    private static final double FRAME_HEIGHT = 540D;
    private static final int[] FULL_HD = {1920, 1080};

    private final ImageSizes sizes;

    public Bbs2OverlayClipMigrator(ImageSizes sizes)
    {
        this.sizes = sizes == null ? ImageSizes.UNKNOWN : sizes;
    }

    public MapType migrate(MapType clip, MigrationContext context)
    {
        return switch (shortType(clip.getString("type")))
        {
            case "subtitle" -> this.subtitle(clip, context);
            case "image" -> this.media(clip, false, context);
            case "video" -> this.media(clip, true, context);
            default -> clip;
        };
    }

    private MapType subtitle(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:subtitle");

        boolean animated = false;
        BaseType rawPlacement = clip.get("placement");
        MapType staticPlacement = Bbs2Values.value(rawPlacement) instanceof MapType map ? map : new MapType();

        if (!clip.has("windowX") && !clip.has("x") && !clip.has("size"))
        {
            FsPlacement placement = FsPlacement.read(staticPlacement, SUBTITLE_SCALE);

            if (placement.scaleX() != placement.scaleY())
            {
                context.issue("approximation", "placement.scale");
            }

            placement.write(clip);
            clip.putDouble("size", placement.scaleY());
        }

        if (Bbs2Values.isAnimated(clip.get("title")))
        {
            BaseType val = Bbs2Values.value(clip.get("title"));

            if (val != null)
            {
                clip.put("title", val.copy());
            }
        }

        BaseType rawColor = clip.get("color");
        BaseType rawBackground = clip.get("background");

        if (Bbs2Values.isAnimated(rawColor) && Bbs2Values.value(rawColor) != null)
        {
            clip.put("color", Bbs2Values.value(rawColor).copy());
        }

        if (Bbs2Values.isAnimated(rawBackground) && Bbs2Values.value(rawBackground) != null)
        {
            clip.put("background", Bbs2Values.value(rawBackground).copy());
        }

        clip.remove("placement");
        clip.putBool("use_keyframes", false);

        MapType result = SubtitleClipMigrator.migrate(clip, context);

        if (Bbs2Values.hasTrack(rawPlacement))
        {
            animated = true;
            migratePlacementTracks(rawPlacement, result, SUBTITLE_SCALE, context);
        }

        if (Bbs2Values.hasTrack(rawColor))
        {
            animated = true;
            result.put("kf_color", Bbs2Values.toChannel(rawColor, "color", context));
        }

        if (Bbs2Values.hasTrack(rawBackground))
        {
            animated = true;
            result.put("kf_background", Bbs2Values.toChannel(rawBackground, "color", context));
        }

        result.putBool("use_keyframes", animated);

        return result;
    }

    private MapType media(MapType clip, boolean video, MigrationContext context)
    {
        clip.putString("type", video ? "bbs:video" : "bbs:image");

        if (video && Bbs2Values.hasTrack(clip.get("volume")))
        {
            context.issue("approximation", "video.volume");
        }

        if (Bbs2Values.isAnimated(clip.get("volume")))
        {
            BaseType val = Bbs2Values.value(clip.get("volume"));

            if (val != null)
            {
                clip.put("volume", val.copy());
            }
        }

        BaseType rawTexture = clip.get("texture");
        BaseType staticTexture = Bbs2Values.value(rawTexture);
        BaseType rawPlacement = clip.get("placement");
        MapType staticPlacement = Bbs2Values.value(rawPlacement) instanceof MapType map ? map : new MapType();
        FsPlacement placement = FsPlacement.read(staticPlacement, 1D);
        MapType uniform = new MapType();

        if (clip.getBool("fullscreen"))
        {
            uniform.putDouble("width", 100D);
            uniform.putDouble("height", 100D);
        }
        else
        {
            int[] size = !video && staticTexture != null && staticTexture.isString() ? this.sizes.get(staticTexture.asString()) : null;

            if (size == null)
            {
                context.issue("approximation", video ? "video.size" : "image.size");
                size = FULL_HD;
            }

            placement.write(uniform);
            uniform.putDouble("width", size[0] * placement.scaleX() / FRAME_WIDTH * 100D);
            uniform.putDouble("height", size[1] * placement.scaleY() / FRAME_HEIGHT * 100D);
        }

        BaseType staticColor = Bbs2Values.value(clip.get("color"));

        uniform.putBool("linear", clip.getBool("smooth", true));
        uniform.putInt("color", staticColor != null && staticColor.isNumeric() ? staticColor.asNumeric().intValue() : WHITE);

        boolean animated = false;

        if (Bbs2Values.hasTrack(rawPlacement))
        {
            animated = true;
            migratePlacementTracks(rawPlacement, clip, 1D, context);
        }

        if (Bbs2Values.hasTrack(clip.get("color")))
        {
            animated = true;
            clip.put("kf_color", Bbs2Values.toChannel(clip.get("color"), "color", context));
        }

        if (Bbs2Values.hasTrack(rawTexture))
        {
            animated = true;
            clip.put("kf_texture", Bbs2Values.toChannel(rawTexture, "link", context));
        }

        if (staticTexture != null)
        {
            clip.put("texture", staticTexture.copy());
        }

        clip.remove("placement");
        clip.remove("fullscreen");
        clip.remove("smooth");
        clip.remove("color");
        clip.put("uniform", uniform);
        clip.putBool("uniform_seeded", true);
        clip.putBool("uniform_size", placement.scaleX() == placement.scaleY());
        clip.putBool("use_keyframes", animated);

        return clip;
    }

    private static void migratePlacementTracks(BaseType rawPlacement, MapType clip, double defaultScale, MigrationContext context)
    {
        MapType source = Bbs2Values.toChannel(rawPlacement, "double", context);
        MapType x = FsChannels.create("double");
        MapType y = FsChannels.create("double");
        MapType scale = FsChannels.create("double");

        for (BaseType entry : source.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.get("value") instanceof MapType placementMap)
            {
                FsPlacement p = FsPlacement.read(placementMap, defaultScale);

                addDoubleKey(x, key, p.x());
                addDoubleKey(y, key, p.y());
                addDoubleKey(scale, key, p.scaleY());
            }
        }

        clip.put("kf_x", x);
        clip.put("kf_y", y);
        clip.put("kf_scale", scale);
    }

    private static boolean migrateScalarTrack(MapType clip, String sourceKey, String targetKey, String type, MigrationContext context)
    {
        BaseType raw = clip.get(sourceKey);

        if (!Bbs2Values.isAnimated(raw))
        {
            return false;
        }

        BaseType staticVal = Bbs2Values.value(raw);

        if (staticVal != null)
        {
            clip.put(sourceKey, staticVal.copy());
        }

        if (Bbs2Values.hasTrack(raw))
        {
            clip.put("kf_" + targetKey, Bbs2Values.toChannel(raw, type, context));

            return true;
        }

        return false;
    }

    private static void addDoubleKey(MapType channel, MapType sourceKey, double value)
    {
        MapType key = sourceKey.copy().asMap();

        key.put("value", new DoubleType(value));
        channel.getList("keyframes").add(key);
    }

    private static String shortType(String type)
    {
        return type.startsWith("bbs:") ? type.substring(4) : type;
    }
}
