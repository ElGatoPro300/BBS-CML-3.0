package mchorse.bbs_mod.models.blockbench;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import com.google.gson.JsonObject;

import java.nio.ByteBuffer;
import java.util.StringJoiner;

/**
 * The animation of a texture, whose frames are one under the other. A project does not say how many there are: it comes from
 * comparing the shape of the image with the one of the area the UV covers. BBS takes it as the content of a {@code .mcmeta}.
 *
 * @param width of the area the UV covers
 * @param height of the area the UV covers
 * @param time the ticks each frame lasts
 * @param type the order of the frames: loop, backwards, back_and_forth or custom
 * @param order the frames of a custom order, like {@code 0 1 2:10}, where the last one lasts 10 ticks
 */
public record BlockbenchFrames(int width, int height, int time, String type, String order, boolean interpolate)
{
    private static final int PNG_SIZE = 16;
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;

    static BlockbenchFrames read(JsonObject texture, int width, int height)
    {
        return new BlockbenchFrames(
            width,
            height,
            Math.max(1, (int) BlockbenchDocument.number(texture, "frame_time", 1F)),
            BlockbenchDocument.text(texture, "frame_order_type"),
            BlockbenchDocument.text(texture, "frame_order"),
            BlockbenchDocument.text(texture, "frame_interpolate").equals("true")
        );
    }

    /** How many frames Blockbench sees in an image, with its own rules. */
    static int count(int imageWidth, int imageHeight, int width, int height)
    {
        long strip = (long) width * imageHeight;
        long frame = (long) height * imageWidth;

        return imageHeight <= imageWidth || imageHeight % imageWidth != 0 || strip % frame != 0 ? 1 : (int) (strip / frame);
    }

    /** The height of the frames that a {@code .mcmeta} makes of an image. */
    static int frameHeight(MapType meta, int imageWidth, int imageHeight)
    {
        return Math.max(1, meta.getMap("animation").getInt("height", Math.min(imageWidth, imageHeight)));
    }

    /** Puts the animation of a {@code .mcmeta} in the texture of a project. */
    static void write(MapType meta, JsonObject texture)
    {
        MapType animation = meta.getMap("animation");
        StringJoiner order = new StringJoiner(" ");

        for (BaseType frame : animation.getList("frames"))
        {
            if (frame.isMap())
            {
                MapType map = frame.asMap();
                String index = String.valueOf(map.getInt("index", 0));

                order.add(map.has("time") ? index + ":" + map.getInt("time") : index);
            }
            else if (frame.isNumeric())
            {
                order.add(String.valueOf(frame.asNumeric().intValue()));
            }
        }

        texture.addProperty("frame_time", animation.getInt("frametime", 1));
        texture.addProperty("frame_order_type", order.length() == 0 ? "loop" : "custom");
        texture.addProperty("frame_order", order.toString());
        texture.addProperty("frame_interpolate", animation.getBool("interpolate"));
    }

    /** @return the {@code .mcmeta} for an image, or null when it has no more than one frame */
    public MapType createMeta(byte[] png)
    {
        if (png.length < PNG_SIZE + 8 || ByteBuffer.wrap(png).getLong() != PNG_SIGNATURE)
        {
            return null;
        }

        int imageWidth = ByteBuffer.wrap(png).getInt(PNG_SIZE);
        int imageHeight = ByteBuffer.wrap(png).getInt(PNG_SIZE + 4);
        int count = imageWidth <= 0 || imageHeight <= 0 ? 1 : count(imageWidth, imageHeight, this.width, this.height);

        if (count <= 1 || imageHeight % count != 0)
        {
            return null;
        }

        MapType meta = new MapType();
        MapType animation = new MapType();
        ListType frames = this.createOrder(count);

        animation.putInt("frametime", this.time);
        animation.putInt("width", imageWidth);
        animation.putInt("height", imageHeight / count);

        if (this.interpolate)
        {
            animation.putBool("interpolate", true);
        }

        if (!frames.isEmpty())
        {
            animation.put("frames", frames);
        }

        meta.put("animation", animation);

        return meta;
    }

    private ListType createOrder(int count)
    {
        ListType frames = new ListType();

        if (this.type.equals("backwards") || this.type.equals("back_and_forth"))
        {
            boolean backwards = this.type.equals("backwards");

            for (int i = 0, c = backwards ? count : count * 2 - 2; i < c; i++)
            {
                frames.addInt(backwards ? count - 1 - i : Math.min(i, c - i));
            }
        }
        else if (this.type.equals("custom"))
        {
            for (String frame : this.order.trim().split("\\s+"))
            {
                addFrame(frames, frame.split(":"), count);
            }
        }

        return frames;
    }

    private static void addFrame(ListType frames, String[] frame, int count)
    {
        try
        {
            int index = Integer.parseInt(frame[0]);

            if (index < 0 || index >= count)
            {
                return;
            }

            if (frame.length == 1)
            {
                frames.addInt(index);

                return;
            }

            MapType timed = new MapType();

            timed.putInt("index", index);
            timed.putInt("time", Math.max(1, Integer.parseInt(frame[1])));
            frames.add(timed);
        }
        catch (NumberFormatException | ArrayIndexOutOfBoundsException exception)
        {
            /* It was typed by hand, and Blockbench does not check it either */
        }
    }
}
