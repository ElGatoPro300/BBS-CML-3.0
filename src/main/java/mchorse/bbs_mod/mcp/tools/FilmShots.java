package mchorse.bbs_mod.mcp.tools;

import mchorse.bbs_mod.api.film.FilmEdits;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.data.Angle;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import org.joml.Vector3d;

import com.google.gson.JsonObject;

import java.util.List;

/** Common camera shots as a clip of keyframes, which the user can go on editing by hand. */
public final class FilmShots
{
    public static final List<String> KINDS = List.of("static", "dolly", "orbit", "follow");

    /** The keyframes of a shot: close enough to keep the target in the middle between two of them, and never too far */
    private static final int KEYFRAMES = 40;
    private static final int MAX_STEP = 5;

    private static final int MAX_DURATION = 20000;
    private static final double DEFAULT_HEIGHT = 1.4D;

    public static JsonSchemaBuilder createSchema()
    {
        return new JsonSchemaBuilder()
            .choice("kind", "static stays at from; dolly goes from from to to; orbit turns around the target; follow goes with a replay", KINDS)
            .integer("tick", "When it starts", 0L, 10000000L)
            .integer("duration", "How many ticks it lasts", 1L, MAX_DURATION)
            .optional()
            .integer("target_replay", "Replay to look at, where it is at each moment. follow needs it", 0L, 100000L)
            .number("target_height", "Height above the feet of the replay to look at, 1.4 blocks by default")
            .data("target", "[x, y, z] of a fixed point to look at instead of a replay")
            .data("from", "[x, y, z] of the camera, for static and dolly")
            .data("to", "[x, y, z] of the camera at the end, for dolly")
            .data("offset", "[x, y, z] from the feet of the replay to the camera, for follow")
            .number("radius", "Distance to the target, for orbit, 4 blocks by default")
            .number("height", "Height of the camera above the target, for orbit")
            .number("start_angle", "Degrees where an orbit starts: 0 is east of the target and 90 is south")
            .number("degrees", "How much an orbit turns, 360 by default; negative turns the other way")
            .string("easing", "Interpolation of bbs_catalog for the whole movement of dolly and orbit, linear by default")
            .number("fov", "Field of view in degrees, 70 by default")
            .integer("layer", "Layer of the clip; when left out, one above the clips of that moment, so that the shot is what is seen", 0L, 1000L);
    }

    /** @return the index of the new clip of the camera */
    public static int add(Film film, JsonObject arguments)
    {
        int tick = McpArguments.getInt(arguments, "tick", 0);
        int duration = McpArguments.getInt(arguments, "duration", 1);
        String kind = arguments.get("kind").getAsString();
        IInterp easing = Interpolations.MAP.get(McpArguments.getString(arguments, "easing", "linear"));

        if (easing == null)
        {
            throw new McpToolException("Unknown interpolation " + arguments.get("easing").getAsString());
        }

        KeyframeClip clip = (KeyframeClip) FilmEdits.addClip(film.camera, "bbs:keyframe", tick, duration, McpArguments.getInt(arguments, "layer", getTopLayer(film, tick, duration)), null);
        double lastYaw = Double.NaN;

        int step = Math.max(1, Math.min(MAX_STEP, duration / KEYFRAMES));

        for (int i = 0; i < duration + step; i += step)
        {
            int time = Math.min(i, duration);
            Vector3d target = getTarget(film, arguments, tick + time);
            Vector3d camera = getCamera(film, arguments, kind, tick + time, easing.interpolate(0D, 1D, time / (double) duration), target);
            Vector3d direction = new Vector3d(target).sub(camera);

            if (direction.lengthSquared() < 0.000001D)
            {
                throw new McpToolException("The camera would be at the point that it looks at");
            }

            Angle angle = Angle.angle(direction.x, direction.y, direction.z);
            double yaw = Double.isNaN(lastYaw) ? angle.yaw : lastYaw + Math.IEEEremainder(angle.yaw - lastYaw, 360D);

            insert(clip.x, time, camera.x);
            insert(clip.y, time, camera.y);
            insert(clip.z, time, camera.z);
            insert(clip.yaw, time, yaw);
            insert(clip.pitch, time, angle.pitch);
            lastYaw = yaw;
        }

        insert(clip.fov, 0, McpArguments.getFloat(arguments, "fov", 70F));

        return film.camera.getIndex(clip);
    }

    /** Upper clips are the ones that are seen, and a new film already has one that is not at the bottom */
    private static int getTopLayer(Film film, int tick, int duration)
    {
        int layer = 0;

        for (Clip clip : film.camera.get())
        {
            if (clip.tick.get() < tick + duration && clip.tick.get() + clip.duration.get() > tick)
            {
                layer = Math.max(layer, clip.layer.get() + 1);
            }
        }

        return layer;
    }

    private static Vector3d getCamera(Film film, JsonObject arguments, String kind, int tick, double progress, Vector3d target)
    {
        return switch (kind)
        {
            case "static" -> getVector(arguments, "from");
            case "dolly" -> getVector(arguments, "from").lerp(getVector(arguments, "to"), progress);
            case "follow" -> getFeet(film, arguments, tick).add(getVector(arguments, "offset"));
            default ->
            {
                double angle = Math.toRadians(McpArguments.getFloat(arguments, "start_angle", 0F) + McpArguments.getFloat(arguments, "degrees", 360F) * progress);
                double radius = McpArguments.getFloat(arguments, "radius", 4F);

                yield new Vector3d(target).add(Math.cos(angle) * radius, McpArguments.getFloat(arguments, "height", 0F), Math.sin(angle) * radius);
            }
        };
    }

    private static Vector3d getTarget(Film film, JsonObject arguments, int tick)
    {
        if (arguments.has("target_replay"))
        {
            double height = arguments.has("target_height") ? arguments.get("target_height").getAsDouble() : DEFAULT_HEIGHT;

            return getFeet(film, arguments, tick).add(0D, height, 0D);
        }

        return getVector(arguments, "target");
    }

    private static Vector3d getFeet(Film film, JsonObject arguments, int tick)
    {
        if (!arguments.has("target_replay"))
        {
            throw new McpToolException("target_replay is required");
        }

        Replay replay = FilmOperations.getReplay(film, McpArguments.getInt(arguments, "target_replay", 0));

        return new Vector3d(replay.keyframes.x.interpolate(tick, 0D), replay.keyframes.y.interpolate(tick, 0D), replay.keyframes.z.interpolate(tick, 0D));
    }

    private static Vector3d getVector(JsonObject arguments, String name)
    {
        double[] numbers = McpArguments.getNumbers(arguments, name, 3);

        return new Vector3d(numbers[0], numbers[1], numbers[2]);
    }

    private static void insert(KeyframeChannel<Double> channel, int tick, double value)
    {
        Keyframe<Double> keyframe = channel.get(channel.insert(tick, value));

        keyframe.getInterpolation().setInterp(Interpolations.HERMITE);
    }

    private FilmShots()
    {}
}
