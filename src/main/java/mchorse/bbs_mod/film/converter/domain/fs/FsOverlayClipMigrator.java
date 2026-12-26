package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.clips.SubtitleClipMigrator;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsPlacement;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;
import mchorse.bbs_mod.utils.pose.Transform;

/** The clips drawn over the picture: subtitles, images and videos. */
public final class FsOverlayClipMigrator
{
    private static final int OPAQUE = 0xff000000;
    private static final int WHITE = 0xffffffff;

    /** The subtitle scale and the line height a clip starts with. */
    private static final double SUBTITLE_SCALE = 20D;
    private static final double LINE_HEIGHT = 12D;
    /** Room around the text, in units of the text: 3.0 widens it with the background. */
    private static final double MARGIN = 5D;

    /** Size of the frame of 3.0. */
    private static final double FRAME_WIDTH = 960D;
    private static final double FRAME_HEIGHT = 540D;
    /** What an image that cannot be read is taken for. */
    private static final int[] FULL_HD = {1920, 1080};

    private final ImageSizes sizes;

    public FsOverlayClipMigrator(ImageSizes sizes)
    {
        this.sizes = sizes;
    }

    public MapType migrate(MapType clip, MigrationContext context)
    {
        return switch (clip.getString("type"))
        {
            case "subtitle", "bbs:subtitle" -> this.subtitle(clip, context);
            case "image", "bbs:image" -> this.image(clip, clip.get("texture"), context);
            case "video", "bbs:video" -> this.image(clip, null, context);
            default -> clip;
        };
    }

    private MapType subtitle(MapType clip, MigrationContext context)
    {
        BaseType fontLink = clip.get("font");
        String font = FsFormTypes.fontName(fontLink, context);
        /* A font from a file is drawn at the size the clip says; the one of 3.0 has a fixed size */
        double fontScale = font.isEmpty() ? 1D : clip.getDouble("fontSize", 9D) / FsFormTypes.FONT_SIZE;

        /* Before the placement existed the clip had the fields 3.0 reads, in its same units */
        if (!clip.has("windowX") && !clip.has("x") && !clip.has("size"))
        {
            FsPlacement placement = FsPlacement.read(clip.getMap("placement"), SUBTITLE_SCALE);

            if (placement.scaleX() != placement.scaleY())
            {
                context.issue("approximation", "placement.scale");
            }

            placement.write(clip);
            clip.putDouble("size", placement.scaleY());
            clip.putDouble("shadow", clip.getDouble("shadow") * FsPlacement.RATIO);
            transition(clip);
        }

        double size = clip.getDouble("size", 10D);
        double offset = clip.getDouble("backgroundOffset", 2D);
        double line = clip.getDouble("lineHeight", LINE_HEIGHT);
        double margin = (Math.max(MARGIN, offset / fontScale + 1D) * fontScale - MARGIN) * size;

        clip.putDouble("x", Math.round(clip.getDouble("x") + margin * (2D * clip.getDouble("anchorX", 0.5D) - 1D)));
        clip.putDouble("y", Math.round(clip.getDouble("y") + margin * (2D * clip.getDouble("anchorY", 0.5D) - 1D)));
        clip.putDouble("size", size * fontScale);
        clip.putDouble("backgroundOffset", offset / fontScale);
        clip.putDouble("lineHeight", (line > 0D ? line : LINE_HEIGHT) / fontScale);
        clip.putDouble("maxWidth", clip.getDouble("maxWidth") / fontScale);
        opacity(clip, context);

        clip.remove("placement");
        clip.remove("font");
        clip.remove("fontSize");
        clip.putBool("use_keyframes", false);

        MapType result = SubtitleClipMigrator.migrate(clip, context);

        if (!font.isEmpty())
        {
            MapType property = new MapType();

            property.putString("value", font);
            result.getMap("content").put("font", property);
        }

        return result;
    }

    /** The alpha of the color fades the whole subtitle in BBS FS, and only the text in 3.0. */
    private static void opacity(MapType clip, MigrationContext context)
    {
        int background = clip.getInt("background");
        double alpha = (clip.getInt("color", WHITE) >>> 24) / 255D;

        if (alpha < 1D)
        {
            clip.putInt("background", background & ~OPAQUE | (int) Math.round((background >>> 24) * alpha * alpha) << 24);

            if (clip.get("image") != null && clip.get("image").isString())
            {
                context.issue("approximation", "image.opacity");
            }
        }
    }

    /** The transform a subtitle comes from while it fades. */
    private static void transition(MapType clip)
    {
        if (clip.get("transform") instanceof MapType data && !data.isEmpty())
        {
            Transform transform = new Transform();

            transform.fromData(data);
            transform.translate.mul((float) FsPlacement.RATIO);
            clip.put("transform", FsFormTypes.write(transform));
        }
    }

    private MapType image(MapType clip, BaseType texture, MigrationContext context)
    {
        FsPlacement placement = FsPlacement.read(clip.getMap("placement"), 1D);
        MapType uniform = new MapType();

        if (clip.getBool("fullscreen"))
        {
            uniform.putDouble("width", 100D);
            uniform.putDouble("height", 100D);
        }
        else
        {
            int[] size = texture != null && texture.isString() ? this.sizes.get(texture.asString()) : null;

            if (size == null)
            {
                context.issue("approximation", texture == null ? "video.size" : "image.size");
                size = FULL_HD;
            }

            placement.write(uniform);
            uniform.putDouble("width", size[0] * placement.scaleX() / FRAME_WIDTH * 100D);
            uniform.putDouble("height", size[1] * placement.scaleY() / FRAME_HEIGHT * 100D);
        }

        uniform.putBool("linear", clip.getBool("smooth", true));
        uniform.putInt("color", clip.getInt("color", WHITE));

        if (clip.get("transform") instanceof MapType data && !data.isEmpty())
        {
            context.issue("archived_field", "transform");
        }

        clip.remove("placement");
        clip.remove("fullscreen");
        clip.remove("smooth");
        clip.remove("color");
        clip.remove("transform");
        clip.put("uniform", uniform);
        clip.putBool("uniform_seeded", true);
        clip.putBool("uniform_size", placement.scaleX() == placement.scaleY());
        clip.putBool("use_keyframes", false);

        return clip;
    }
}
